package com.aptoide.android.aptoidegames.account

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import cm.aptoide.pt.feature_account.domain.AccountFailure
import cm.aptoide.pt.feature_account.domain.CodeChallenge
import com.aptoide.android.aptoidegames.analytics.GenericAnalytics
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Why a step of signing in did not go through. The screen has a text for each. */
internal enum class AccountSignInFailure {
  INVALID_EMAIL,
  TOO_MANY_REQUESTS,
  DELIVERY_FAILED,
  WRONG_OR_EXPIRED_CODE,
  NO_CONNECTION,
  UNEXPECTED,
}

internal sealed interface AccountSignInUiState {
  /** The address is asked for. */
  data class Email(
    val busy: Boolean = false,
    val failure: AccountSignInFailure? = null,
  ) : AccountSignInUiState

  /**
   * A code was sent to [email] and is asked for. [resendIn] is how many seconds are left
   * before another can be asked for. It prints without the address.
   */
  data class Code(
    val email: String,
    val busy: Boolean = false,
    val failure: AccountSignInFailure? = null,
    val resendIn: Int = 0,
  ) : AccountSignInUiState {
    override fun toString() = "Code(busy=$busy, failure=$failure, resendIn=$resendIn)"
  }

  /** Signed in: the screen leaves. */
  data object Done : AccountSignInUiState
}

/**
 * Signing in to the Aptoide account by a code sent to an address. One screen, two steps: the
 * address, then the code. A failure keeps the step it happened on.
 */
@HiltViewModel
internal class AccountSignInViewModel @Inject constructor(
  private val gate: AccountGate,
  private val analytics: GenericAnalytics,
) : ViewModel() {

  private val state = MutableStateFlow<AccountSignInUiState>(AccountSignInUiState.Email())
  val uiState: StateFlow<AccountSignInUiState> = state.asStateFlow()

  // The handle of the last code the service sent: the one a code goes back with
  private var challenge: CodeChallenge? = null
  private var countdown: Job? = null

  init {
    // Only someone signed out has anything to do here. Reached any other way (the account
    // off, or someone signed in already), the screen leaves
    viewModelScope.launch {
      if (gate.state.first() != AccountUiState.SignedOut) state.value = AccountSignInUiState.Done
    }
  }

  fun requestCode(email: String) {
    val step = state.value as? AccountSignInUiState.Email ?: return
    if (step.busy) return
    state.value = AccountSignInUiState.Email(busy = true)
    viewModelScope.launch {
      try {
        val sent = account().requestCode(email)
        challenge = sent
        state.value = AccountSignInUiState.Code(email = sent.email)
        startCountdown()
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        state.value = AccountSignInUiState.Email(failure = e.toSignInFailure())
      }
    }
  }

  fun submitCode(code: String) {
    val step = state.value as? AccountSignInUiState.Code ?: return
    val challenge = challenge ?: return
    if (step.busy) return
    update { it.copy(busy = true, failure = null) }
    viewModelScope.launch {
      try {
        account().signIn(challenge, code)
        countdown?.cancel()
        // That it happened, and nothing of who: no address, no code
        analytics.logEvent(name = SIGNED_IN_EVENT, params = emptyMap())
        state.value = AccountSignInUiState.Done
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        update { it.copy(busy = false, failure = e.toSignInFailure()) }
      }
    }
  }

  /** Asks for another code, once the wait is over. The code sent before stays good. */
  fun resendCode() {
    val step = state.value as? AccountSignInUiState.Code ?: return
    if (step.busy || step.resendIn > 0) return
    update { it.copy(busy = true, failure = null) }
    viewModelScope.launch {
      try {
        challenge = account().requestCode(step.email)
        update { it.copy(busy = false) }
        startCountdown()
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        update { it.copy(busy = false, failure = e.toSignInFailure()) }
        // Asked too often: another try at once would only be refused again
        if (e is AccountFailure.TooManyRequests) startCountdown()
      }
    }
  }

  /**
   * Back to the address, to give another. Not while a request is on its way: its answer
   * would land on a step that never asked for it.
   */
  fun changeEmail() {
    val step = state.value as? AccountSignInUiState.Code ?: return
    if (step.busy) return
    countdown?.cancel()
    challenge = null
    state.value = AccountSignInUiState.Email()
  }

  private suspend fun account() = gate.account() ?: throw AccountFailure.Unavailable()

  private fun startCountdown() {
    countdown?.cancel()
    update { it.copy(resendIn = RESEND_AFTER_SECONDS) }
    countdown = viewModelScope.launch {
      repeat(RESEND_AFTER_SECONDS) {
        delay(1_000)
        update { it.copy(resendIn = it.resendIn - 1) }
      }
    }
  }

  private fun update(change: (AccountSignInUiState.Code) -> AccountSignInUiState.Code) =
    state.update { if (it is AccountSignInUiState.Code) change(it) else it }

  // An account answers with its own failures; anything else is one nobody foresaw
  private fun Exception.toSignInFailure() = when (this) {
    is AccountFailure.InvalidEmail -> AccountSignInFailure.INVALID_EMAIL
    is AccountFailure.TooManyRequests -> AccountSignInFailure.TOO_MANY_REQUESTS
    is AccountFailure.DeliveryFailed -> AccountSignInFailure.DELIVERY_FAILED
    is AccountFailure.WrongOrExpiredCode -> AccountSignInFailure.WRONG_OR_EXPIRED_CODE
    is AccountFailure.NoConnection -> AccountSignInFailure.NO_CONNECTION
    else -> AccountSignInFailure.UNEXPECTED
  }

  private companion object {
    const val RESEND_AFTER_SECONDS = 30
    const val SIGNED_IN_EVENT = "account_signed_in"
  }
}
