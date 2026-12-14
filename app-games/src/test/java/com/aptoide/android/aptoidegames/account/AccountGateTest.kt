package com.aptoide.android.aptoidegames.account

import cm.aptoide.pt.feature_account.domain.Account
import cm.aptoide.pt.feature_account.domain.AccountState
import cm.aptoide.pt.feature_account.domain.DisplayNames
import cm.aptoide.pt.feature_flags.domain.FeatureFlags
import cm.aptoide.pt.test.fakes.notFaked
import cm.aptoide.pt.test.gherkin.coScenario
import com.aptoide.android.aptoidegames.newservices.SurfaceBackend
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Test
import java.util.Optional

/** What the screens are told of the account: whether there is one here, and who is in. */
@ExperimentalCoroutinesApi
internal class AccountGateTest {

  private class Flags(private val account: Boolean?) : FeatureFlags {
    val reads = mutableListOf<String>()

    override suspend fun getFlag(key: String, default: Boolean): Boolean {
      reads += key
      return account.takeIf { key == "v1_account" } ?: default
    }
  }

  private class Bound : Account by notFaked() {
    val held = MutableStateFlow<AccountState>(AccountState.SignedOut)
    override val state: Flow<AccountState> = held
  }

  private val names: DisplayNames = notFaked()

  private fun gate(flags: Flags, account: Account?) = AccountGate(
    account = Optional.ofNullable(account),
    names = Optional.ofNullable(names.takeIf { account != null }),
    surfaces = SurfaceBackend(flags, forced = null),
  )

  @Test
  fun `A build that binds no account has none, and does not ask the config`() = coScenario {
    m Given "the Play build, which binds nothing of the account"
    val flags = Flags(account = true)
    val gate = gate(flags, account = null)

    m When "the screens ask for the account, the names and the state"
    val account = gate.account()
    val names = gate.names()
    val state = gate.state.first()

    m Then "there is none, whatever the config would have said"
    assertNull(account)
    assertNull(names)
    assertEquals(AccountUiState.Unavailable, state)
    assertEquals(emptyList<String>(), flags.reads)
  }

  @Test
  fun `With the key off, or no word of it, there is no account`() = coScenario {
    m Given "a direct build under a config that turns the account off, and one that is silent"
    val gates = listOf(false, null).map { gate(Flags(account = it), Bound()) }

    m When "the screens ask for the account and the state"
    val accounts = gates.map { it.account() }
    val states = gates.map { it.state.first() }

    m Then "there is none under either"
    assertEquals(listOf<Account?>(null, null), accounts)
    assertEquals(listOf(AccountUiState.Unavailable, AccountUiState.Unavailable), states)
  }

  @Test
  fun `With the key on, the account is the one bound, and its state is followed`() =
    coScenario { scope ->
      m Given "a direct build under a config that turns the account on"
      val bound = Bound()
      val gate = gate(Flags(account = true), bound)
      val seen = mutableListOf<AccountUiState>()
      val watching = scope.backgroundScope.launch { gate.state.toList(seen) }

      m When "someone signs in, and out again"
      scope.runCurrent()
      bound.held.value = AccountState.SignedIn("someone@example.com")
      scope.runCurrent()
      bound.held.value = AccountState.SignedOut
      scope.runCurrent()
      watching.cancel()

      m Then "the screens are given the account, and told each change"
      assertSame(bound, gate.account())
      assertSame(names, gate.names())
      assertEquals(
        listOf(
          AccountUiState.SignedOut,
          AccountUiState.SignedIn("someone@example.com"),
          AccountUiState.SignedOut,
        ),
        seen,
      )
    }
}
