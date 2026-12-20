package com.aptoide.android.aptoidegames.play_and_earn.presentation.sign_in

import android.app.Activity
import android.content.Context
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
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
import com.aptoide.android.aptoidegames.play_and_earn.presentation.analytics.PaEAnalytics
import com.aptoide.android.aptoidegames.play_and_earn.presentation.analytics.PaESignInReason
import com.aptoide.android.aptoidegames.play_and_earn.presentation.analytics.PaESignInResult
import com.aptoide.android.aptoidegames.play_and_earn.presentation.analytics.PaESignInSource
import com.aptoide.android.aptoidegames.play_and_earn.presentation.rewards.SignInRewardRepository
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.common.Scopes
import com.google.android.gms.common.api.Scope
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import timber.log.Timber
import java.security.SecureRandom
import java.util.Base64
import javax.inject.Inject

/**
 * @param pickCredential shows Google's account picker and gives the chosen account. A parameter
 * so tests can stand in for the picker (AND-1003): neither its request nor a Google credential
 * can be built on the JVM.
 * @param signInResult tells how each attempt ended, once (AND-1003); a parameter as in
 * ExchangeByEmailViewModel, so tests can keep the results.
 */
@HiltViewModel
class GoogleSignInViewModel internal constructor(
  private val credentialManager: CredentialManager,
  private val pickCredential: suspend (activityContext: Context) -> PickedGoogleAccount,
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
  private val signInResult: (PaESignInResult, PaESignInReason?, PaESignInSource) -> Unit,
) : ViewModel() {

  @Inject
  constructor(
    credentialManager: CredentialManager,
    userAuthRepository: WalletAuthRepository,
    userAccountPreferencesRepository: UserAccountPreferencesRepository,
    exceptionHandler: ExceptionHandler,
    paESessionRefusals: PaESessionRefusals,
    pendingRedeems: PaEPendingRedeems,
    pendingInstalls: PaEPendingInstalls,
    installFacts: PaEInstallFacts,
    signInRewardRepository: SignInRewardRepository,
    accountRestriction: PaEAccountRestriction,
    integrityDays: PaEIntegrityDays,
    paeAnalytics: PaEAnalytics,
  ) : this(
    credentialManager = credentialManager,
    pickCredential = { context ->
      credentialManager.getCredential(context = context, request = googleSignInRequest())
        .credential
        .toPickedGoogleAccount()
    },
    userAuthRepository = userAuthRepository,
    userAccountPreferencesRepository = userAccountPreferencesRepository,
    exceptionHandler = exceptionHandler,
    paESessionRefusals = paESessionRefusals,
    pendingRedeems = pendingRedeems,
    pendingInstalls = pendingInstalls,
    installFacts = installFacts,
    signInRewardRepository = signInRewardRepository,
    accountRestriction = accountRestriction,
    integrityDays = integrityDays,
    signInResult = paeAnalytics::sendPaESignInResult,
  )

  private var pickedAccount: PickedGoogleAccount? = null

  // AND-1003: each attempt tells exactly one `pae_signin_result`, with where it started.
  private val attempts = PaESignInAttempts(signInResult)

  private val viewModelState = MutableStateFlow<GoogleSignInUiState>(GoogleSignInUiState.Idle)

  val uiState = viewModelState
    .stateIn(
      viewModelScope,
      SharingStarted.Eagerly,
      viewModelState.value
    )

  // True while Google's account picker is opening or shown: a second tap starts nothing.
  private var picking = false

  fun signIn(activityContext: Context, source: PaESignInSource) {
    if (picking) return
    picking = true
    attempts.start(source)
    launchAuthentication(activityContext)
  }

  private fun launchAuthentication(activityContext: Context) {
    viewModelScope.launch {
      try {
        pickedAccount = pickCredential(activityContext)
        handleAuthorization()
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Timber.e("Couldn't retrieve user's credentials: ${e.message}")
        val outcome = credentialFailure(e)
        tellEnded(outcome)
        // AND-1009: closing the picker or having no Google account is the user's choice or
        // phone, not a fault of the app: only the unexpected failures are recorded.
        if (outcome.reason == PaESignInReason.CREDENTIAL) exceptionHandler.recordException(e)
        // A closed picker leaves the screen as it was (P8): no error, the user may tap again.
        viewModelState.emit(
          if (outcome.result == PaESignInResult.CANCELLED) {
            GoogleSignInUiState.Idle
          } else {
            GoogleSignInUiState.Error(outcome.reason)
          }
        )
      } finally {
        picking = false
      }
    }
  }

  private fun handleAuthorization() {
    viewModelScope.launch {
      viewModelState.emit(GoogleSignInUiState.HandleAuthorization)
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
          // AND-953: so does its sign-in bonus, refused or collected (AND-1009); the new
          // account's is loaded.
          signInRewardRepository.accountChanged()
          pickedAccount?.let {
            userAccountPreferencesRepository.setUserInfo(
              UserInfo(
                name = it.displayName,
                email = result.getOrNull()?.email,
                profilePicture = it.profilePictureUri,
              )
            )
          }
          // Kept no longer than needed: the next sign-in picks its own.
          pickedAccount = null
          // AND-951: and the restriction, once the new wallet is in place: the next screen asks
          // about the new account, not the last one.
          accountRestriction.forget()

          tellEnded(outcome = null)
          viewModelState.emit(GoogleSignInUiState.Success)
        } else {
          val outcome = backendFailure(result.exceptionOrNull())
          tellEnded(outcome)
          viewModelState.emit(GoogleSignInUiState.Error(outcome.reason))
        }
      } ?: run {
        tellEnded(failed(PaESignInReason.AUTHORIZATION))
        viewModelState.emit(GoogleSignInUiState.Error(PaESignInReason.AUTHORIZATION))
      }
    }
  }

  fun handleAuthError() {
    tellEnded(failed(PaESignInReason.AUTHORIZATION))
    viewModelScope.launch {
      viewModelState.emit(GoogleSignInUiState.Error(PaESignInReason.AUTHORIZATION))
    }
  }

  /**
   * Google's consent screen answered (AND-1009). Only [Activity.RESULT_CANCELED] is the user
   * closing it; any other code, or a result that cannot be read, is an error shown as one. Before,
   * a closed consent left the screen waiting for ever.
   */
  fun handleConsentResult(resultCode: Int, readResult: () -> AuthorizationResult) {
    when (resultCode) {
      Activity.RESULT_OK -> {
        val authResult = try {
          readResult()
        } catch (e: Exception) {
          Timber.w(e, "Couldn't read the authorization result")
          handleAuthError()
          return
        }
        handleAuthorizationResult(authResult)
      }

      Activity.RESULT_CANCELED -> onAuthorizationCancelled()
      else -> handleAuthError()
    }
  }

  /** The user closed Google's consent screen: back to the sign-in screen, no error (P8). */
  fun onAuthorizationCancelled() {
    tellEnded(cancelled(PaESignInReason.CONSENT))
    viewModelScope.launch {
      viewModelState.emit(GoogleSignInUiState.Idle)
    }
  }

  /** Tells how the attempt in progress ended, once; [outcome] null for a success. */
  private fun tellEnded(outcome: PaESignInOutcome?) = attempts.end(outcome)

  /** Back to the start, for a screen whose Try again offers its choices again. */
  fun reset() {
    viewModelScope.launch {
      viewModelState.emit(GoogleSignInUiState.Idle)
    }
  }

  fun signOut() {
    pickedAccount = null
    // AND-950: refusals belong to the account signing out.
    paESessionRefusals.clear()
    viewModelScope.launch {
      // AND-952: so does its pending redeem.
      forgetPendingRedeem()
      // AND-954: and the clicks of its pending installs.
      forgetPendingInstalls()
      // AND-961: and its day's integrity token.
      integrityDays.clear()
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
      // AND-953: and its sign-in bonus, refused or collected (AND-1009); reloaded once the
      // wallet is cleared, so it is not fetched for the account signing out.
      signInRewardRepository.accountChanged()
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

}

/**
 * Google's authorization of the e-mail scope, with offline access for our backend. Built where it
 * is used (AND-1009): it cannot be built on the JVM, so the state does not carry it.
 */
internal fun googleAuthorizationRequest(): AuthorizationRequest = AuthorizationRequest.builder()
  .setRequestedScopes(listOf(Scope(Scopes.EMAIL)))
  .requestOfflineAccess(BuildConfig.GOOGLE_AUTH_CLIENT_ID)
  .build()

/** The "Sign in with Google" request, with a new nonce each time. */
private fun googleSignInRequest(): GetCredentialRequest {
  val googleIdOption = GetSignInWithGoogleOption.Builder(BuildConfig.GOOGLE_AUTH_CLIENT_ID)
    .setNonce(generateSecureRandomNonce())
    .build()
  return GetCredentialRequest.Builder()
    .addCredentialOption(googleIdOption)
    .build()
}

private fun generateSecureRandomNonce(byteLength: Int = 32): String {
  val randomBytes = ByteArray(byteLength)
  SecureRandom.getInstanceStrong().nextBytes(randomBytes)
  return Base64.getUrlEncoder().withoutPadding().encodeToString(randomBytes)
}

sealed interface GoogleSignInUiState {

  object Idle : GoogleSignInUiState
  /** Waiting for Google's consent, then for our backend. */
  object HandleAuthorization : GoogleSignInUiState

  object Success : GoogleSignInUiState
  data class Error(val reason: PaESignInReason) : GoogleSignInUiState
}
