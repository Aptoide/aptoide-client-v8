package com.aptoide.android.aptoidegames.account

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import cm.aptoide.pt.feature_account.domain.DisplayName
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Who is signed in to the Aptoide account, the name their writes are signed with, and the
 * way out. Until the account is known to be there, it reads as unavailable: a screen then
 * draws what it drew before there was one.
 */
@HiltViewModel
internal class AccountViewModel @Inject constructor(
  private val gate: AccountGate,
) : ViewModel() {

  val uiState: StateFlow<AccountUiState> = gate.state
    .stateIn(viewModelScope, SharingStarted.Eagerly, AccountUiState.Unavailable)

  /** The display name, or null where there is no account. */
  val displayName: StateFlow<DisplayName?> = flow {
    val names = gate.names()
    if (names == null) emit(null) else emitAll(names.name)
  }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

  /** Ends the session on this device. A clear that fails leaves it as it was. */
  fun signOut() {
    viewModelScope.launch {
      try {
        gate.account()?.signOut()
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        // Still signed in, as the screen goes on saying
      }
    }
  }

  /** Keeps [name] as the one writes are signed with; null or blank for none. */
  fun chooseName(name: String?) {
    viewModelScope.launch {
      try {
        gate.names()?.choose(name)
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        // Not kept: the name stays what it was, as the screen goes on showing
      }
    }
  }
}
