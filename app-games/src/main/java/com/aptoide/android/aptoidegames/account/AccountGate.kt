package com.aptoide.android.aptoidegames.account

import cm.aptoide.pt.feature_account.domain.Account
import cm.aptoide.pt.feature_account.domain.AccountState
import cm.aptoide.pt.feature_account.domain.DisplayNames
import com.aptoide.android.aptoidegames.newservices.Surface
import com.aptoide.android.aptoidegames.newservices.SurfaceBackend
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import java.util.Optional
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.jvm.optionals.getOrNull

/** What a screen is told of the Aptoide account. */
sealed interface AccountUiState {
  /** There is no account here: the screen draws what it drew before there was one. */
  data object Unavailable : AccountUiState

  data object SignedOut : AccountUiState

  /** It prints without the address, which no log line may hold. */
  data class SignedIn(val email: String) : AccountUiState {
    override fun toString() = "SignedIn(redacted)"
  }
}

/**
 * The Aptoide account as the screens see it: there when this build binds one and the remote
 * config has it on, and not there otherwise. A build that binds none does not ask the config.
 */
@Singleton
internal class AccountGate @Inject constructor(
  private val account: Optional<Account>,
  private val names: Optional<DisplayNames>,
  private val surfaces: SurfaceBackend,
) {

  val state: Flow<AccountUiState> = flow {
    val account = account()
    if (account == null) {
      emit(AccountUiState.Unavailable)
    } else {
      emitAll(
        account.state.map {
          when (it) {
            AccountState.SignedOut -> AccountUiState.SignedOut
            is AccountState.SignedIn -> AccountUiState.SignedIn(it.email)
          }
        }
      )
    }
  }

  suspend fun account(): Account? = account.getOrNull()?.takeIf { isOn() }

  suspend fun names(): DisplayNames? = names.getOrNull()?.takeIf { isOn() }

  // The account that is bound answers "signed out" when it is switched off. A screen has to
  // tell that from someone who could sign in, so the switch is asked here too
  private suspend fun isOn(): Boolean = surfaces.readsV1(Surface.ACCOUNT)
}
