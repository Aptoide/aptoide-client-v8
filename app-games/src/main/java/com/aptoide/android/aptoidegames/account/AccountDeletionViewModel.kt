package com.aptoide.android.aptoidegames.account

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import cm.aptoide.pt.feature_account.domain.AccountFailure
import cm.aptoide.pt.feature_account.domain.DeletionChallenge
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Why a step of deleting the account did not go through. The screen has a text for each. */
internal enum class AccountDeletionFailure {
  TOO_MANY_REQUESTS,
  DELIVERY_FAILED,
  WRONG_OR_EXPIRED_CODE,
  NO_CONNECTION,
  UNEXPECTED,
}

internal sealed interface AccountDeletionUiState {
  /** What deleting means is explained, and a code can be asked for. */
  data class Explain(
    val busy: Boolean = false,
    val failure: AccountDeletionFailure? = null,
  ) : AccountDeletionUiState

  /** A code was sent to the address of the account and is asked for. */
  data class Code(
    val busy: Boolean = false,
    val failure: AccountDeletionFailure? = null,
  ) : AccountDeletionUiState

  /** The account is gone: the screen says so and leaves. */
  data object Done : AccountDeletionUiState

  /** The session ended on the way: the screen says so and leaves. There is no one to delete. */
  data object SignedOut : AccountDeletionUiState

  /** Nobody was signed in when the screen opened: it leaves without a word. */
  data object Closed : AccountDeletionUiState
}

/**
 * Deleting the Aptoide account: the person is told what it means, a code goes to the address
 * of the account, and the code confirms. Nothing is deleted before the code.
 */
@HiltViewModel
internal class AccountDeletionViewModel @Inject constructor(
  private val gate: AccountGate,
) : ViewModel() {

  private val state = MutableStateFlow<AccountDeletionUiState>(AccountDeletionUiState.Explain())
  val uiState: StateFlow<AccountDeletionUiState> = state.asStateFlow()

  private var challenge: DeletionChallenge? = null

  init {
    // Only someone signed in has an account to delete. Reached any other way, the screen
    // leaves
    viewModelScope.launch {
      if (gate.state.first() !is AccountUiState.SignedIn) {
        state.value = AccountDeletionUiState.Closed
      }
    }
  }

  fun requestCode() {
    val step = state.value as? AccountDeletionUiState.Explain ?: return
    if (step.busy) return
    state.value = AccountDeletionUiState.Explain(busy = true)
    viewModelScope.launch {
      try {
        challenge = account().requestDeletion()
        state.value = AccountDeletionUiState.Code()
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        state.value = e.toDeletionFailure()
          ?.let { AccountDeletionUiState.Explain(failure = it) }
          ?: AccountDeletionUiState.SignedOut
      }
    }
  }

  fun confirm(code: String) {
    val step = state.value as? AccountDeletionUiState.Code ?: return
    val challenge = challenge ?: return
    if (step.busy) return
    state.value = AccountDeletionUiState.Code(busy = true)
    viewModelScope.launch {
      try {
        account().confirmDeletion(challenge, code)
        state.value = AccountDeletionUiState.Done
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        state.value = e.toDeletionFailure()
          ?.let { AccountDeletionUiState.Code(failure = it) }
          ?: AccountDeletionUiState.SignedOut
      }
    }
  }

  private suspend fun account() = gate.account() ?: throw AccountFailure.Unavailable()

  // What the step can be tried again after. Null when the session is gone: no try will do.
  // An account answers with its own failures; anything else is one nobody foresaw
  private fun Exception.toDeletionFailure(): AccountDeletionFailure? = when (this) {
    is AccountFailure.SignedOut -> null
    is AccountFailure.TooManyRequests -> AccountDeletionFailure.TOO_MANY_REQUESTS
    is AccountFailure.DeliveryFailed -> AccountDeletionFailure.DELIVERY_FAILED
    is AccountFailure.WrongOrExpiredCode -> AccountDeletionFailure.WRONG_OR_EXPIRED_CODE
    is AccountFailure.NoConnection -> AccountDeletionFailure.NO_CONNECTION
    else -> AccountDeletionFailure.UNEXPECTED
  }
}
