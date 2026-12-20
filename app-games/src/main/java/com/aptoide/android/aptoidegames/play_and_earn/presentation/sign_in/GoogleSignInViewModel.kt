package com.aptoide.android.aptoidegames.play_and_earn.presentation.sign_in

import android.content.Context
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.Credential
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import cm.aptoide.pt.exception_handler.ExceptionHandler
import cm.aptoide.pt.exception_handler.runCatchingAndRecord
import cm.aptoide.pt.wallet.authorization.data.WalletAuthRepository
import com.aptoide.android.aptoidegames.BuildConfig
import com.aptoide.android.aptoidegames.play_and_earn.data.PaEInstallFacts
import com.aptoide.android.aptoidegames.play_and_earn.data.PaEIntegrityDays
import com.aptoide.android.aptoidegames.play_and_earn.data.PaEPendingInstalls
import com.aptoide.android.aptoidegames.play_and_earn.data.PaEPendingRedeems
import com.aptoide.android.aptoidegames.play_and_earn.data.UserAccountPreferencesRepository
import com.aptoide.android.aptoidegames.play_and_earn.domain.PaEAccountRestriction
import com.aptoide.android.aptoidegames.play_and_earn.domain.UserInfo
import com.aptoide.android.aptoidegames.play_and_earn.domain.sessions.PaESessionRefusals
import com.aptoide.android.aptoidegames.play_and_earn.presentation.rewards.SignInRewardRepository
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.common.Scopes
import com.google.android.gms.common.api.Scope
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import timber.log.Timber
import java.security.SecureRandom
import java.util.Base64
import javax.inject.Inject

@HiltViewModel
class GoogleSignInViewModel @Inject constructor(
  private val credentialManager: CredentialManager,
  private val userAuthRepository: WalletAuthRepository,
  private val userAccountPreferencesRepository: UserAccountPreferencesRepository,
  private val exceptionHandler: ExceptionHandler,
  private val paESessionRefusals: PaESessionRefusals,
  private val pendingRedeems: PaEPendingRedeems,
  private val pendingInstalls: PaEPendingInstalls,
  private val installFacts: PaEInstallFacts,
  private val signInRewardRepository: SignInRewardRepository,
  private val accountRestriction: PaEAccountRestriction,
  private val integrityDays: PaEIntegrityDays,
) : ViewModel() {
  private var googleIdTokenCredential: GoogleIdTokenCredential? = null

  private val viewModelState = MutableStateFlow<GoogleSignInUiState>(GoogleSignInUiState.Idle)

  val uiState = viewModelState
    .stateIn(
      viewModelScope,
      SharingStarted.Eagerly,
      viewModelState.value
    )

  fun signIn(activityContext: Context) {
    launchAuthentication(activityContext)
  }

  private fun launchAuthentication(activityContext: Context) {
    val googleIdOption = GetSignInWithGoogleOption.Builder(BuildConfig.GOOGLE_AUTH_CLIENT_ID)
      .setNonce(generateSecureRandomNonce())
      .build()

    val request = GetCredentialRequest.Builder()
      .addCredentialOption(googleIdOption)
      .build()


    viewModelScope.launch {
      runCatchingAndRecord(exceptionHandler) {
        val result = credentialManager.getCredential(
          context = activityContext,
          request = request
        )

        handleAuthentication(result.credential)
      }.onFailure { e ->
        Timber.e("Couldn't retrieve user's credentials: ${e.message}")
        viewModelState.emit(GoogleSignInUiState.Error())
      }
    }
  }

  private fun handleAuthentication(credential: Credential) {
    if (credential is CustomCredential && credential.type == GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
      googleIdTokenCredential = GoogleIdTokenCredential.Companion.createFrom(credential.data)

      handleAuthorization()
    } else {
      Timber.w("Credential is not of type Google ID!")
    }
  }

  private fun handleAuthorization() {
    val requestedScopes: List<Scope> = listOf(Scope(Scopes.EMAIL))

    val authorizationRequest = AuthorizationRequest.builder()
      .setRequestedScopes(requestedScopes)
      .requestOfflineAccess(BuildConfig.GOOGLE_AUTH_CLIENT_ID)
      .build()

    viewModelScope.launch {
      viewModelState.emit(GoogleSignInUiState.HandleAuthorization(authorizationRequest))
    }
  }

  fun handleAuthorizationResult(authResult: AuthorizationResult) {
    viewModelScope.launch {
      authResult.serverAuthCode?.let {
        val result = userAuthRepository.authorizeGoogleUser(it)
        if (result.isSuccess) {
          // AND-950: another account may have signed in; the last one's refusals don't hold.
          paESessionRefusals.clear()
          // AND-952: a pending redeem belongs to the last account's wallet.
          forgetPendingRedeem()
          // AND-954: so do the clicks of its pending installs.
          forgetPendingInstalls()
          // AND-961: and its day's integrity token: the new account asks for its own.
          integrityDays.clear()
          // AND-953: so does a refused sign-in bonus; the new account is offered it again.
          signInRewardRepository.forgetRefusal()
          googleIdTokenCredential?.let {
            userAccountPreferencesRepository.setUserInfo(
              UserInfo(
                name = it.displayName,
                email = result.getOrNull()?.email,
                profilePicture = it.profilePictureUri?.toString()
              )
            )
          }
          // AND-951: and the restriction, once the new wallet is in place: the next screen asks
          // about the new account, not the last one.
          accountRestriction.forget()

          viewModelState.emit(GoogleSignInUiState.Success)
        } else {
          viewModelState.emit(GoogleSignInUiState.Error(result.exceptionOrNull()))
        }
      } ?: viewModelState.emit(GoogleSignInUiState.Error())
    }
  }

  fun handleAuthError() {
    viewModelScope.launch {
      viewModelState.emit(GoogleSignInUiState.Error())
    }
  }

  fun reset() {
    viewModelScope.launch {
      viewModelState.emit(GoogleSignInUiState.Idle)
    }
  }

  fun signOut() {
    // AND-950: refusals belong to the account signing out.
    paESessionRefusals.clear()
    viewModelScope.launch {
      // AND-952: so does its pending redeem.
      forgetPendingRedeem()
      // AND-954: and the clicks of its pending installs.
      forgetPendingInstalls()
      // AND-961: and its day's integrity token.
      integrityDays.clear()
      // AND-953: and its refused sign-in bonus.
      signInRewardRepository.forgetRefusal()
      runCatchingAndRecord(exceptionHandler) {
        val clearRequest = ClearCredentialStateRequest()
        credentialManager.clearCredentialState(clearRequest)
        userAccountPreferencesRepository.clearUserInfo()
        userAuthRepository.clearAuthorizationData()
      }.onFailure { e ->
        Timber.e("Couldn't clear user credentials: ${e.localizedMessage}")
      }
      // AND-951: so does its restriction; forgotten only once the wallet is cleared, so a screen
      // asking meanwhile cannot get the last account's answer counted for nobody.
      accountRestriction.forget()
    }
  }

  private suspend fun forgetPendingRedeem() {
    runCatchingAndRecord(exceptionHandler) { pendingRedeems.clearAll() }
  }

  private suspend fun forgetPendingInstalls() {
    runCatchingAndRecord(exceptionHandler) { pendingInstalls.clearAll() }
    // AND-1000: nor does what the analytics kept of them, the wallet address included.
    runCatchingAndRecord(exceptionHandler) { installFacts.clearAll() }
  }

  private fun generateSecureRandomNonce(byteLength: Int = 32): String {
    val randomBytes = ByteArray(byteLength)
    SecureRandom.getInstanceStrong().nextBytes(randomBytes)
    return Base64.getUrlEncoder().withoutPadding().encodeToString(randomBytes)
  }
}

sealed interface GoogleSignInUiState {

  object Idle : GoogleSignInUiState
  data class HandleAuthorization(val authorizationRequest: AuthorizationRequest) :
    GoogleSignInUiState

  object Success : GoogleSignInUiState
  data class Error(val e: Throwable? = null) : GoogleSignInUiState
}
