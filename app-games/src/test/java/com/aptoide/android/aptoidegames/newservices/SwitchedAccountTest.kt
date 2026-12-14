package com.aptoide.android.aptoidegames.newservices

import cm.aptoide.pt.feature_account.domain.Account
import cm.aptoide.pt.feature_account.domain.AccountFailure
import cm.aptoide.pt.feature_account.domain.AccountState
import cm.aptoide.pt.feature_account.domain.CodeChallenge
import cm.aptoide.pt.feature_account.domain.DeletionChallenge
import cm.aptoide.pt.feature_flags.domain.FeatureFlags
import cm.aptoide.pt.test.gherkin.coScenario
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Test

/** The account, which is there only while the config has it on. */
@ExperimentalCoroutinesApi
internal class SwitchedAccountTest {

  private class Real : Account {
    val asked = mutableListOf<String>()

    override val state: Flow<AccountState> = flowOf(AccountState.SignedIn("someone@example.com"))

    override suspend fun requestCode(email: String): CodeChallenge {
      asked += "code:$email"
      return CodeChallenge(email, "st-1")
    }

    override suspend fun signIn(challenge: CodeChallenge, code: String) {
      asked += "sign-in:$code"
    }

    override suspend fun signOut() {
      asked += "sign-out"
    }

    override suspend fun requestDeletion(): DeletionChallenge {
      asked += "delete"
      return DeletionChallenge("del-1")
    }

    override suspend fun confirmDeletion(challenge: DeletionChallenge, code: String) {
      asked += "confirm:$code"
    }
  }

  private class World(on: Boolean?) {
    val real = Real()
    var opened = 0
    val account = SwitchedAccount(
      surfaces = SurfaceBackend(
        object : FeatureFlags {
          override suspend fun getFlag(key: String, default: Boolean) =
            on.takeIf { key == "v1_account" } ?: default
        },
        forced = null,
      ),
      account = {
        opened++
        real
      },
    )

    suspend fun failureOf(block: suspend () -> Unit) = runCatching { block() }.exceptionOrNull()
  }

  @Test
  fun `With the account on, every step is the one of the account`() = coScenario {
    m Given "a config that turns the account on"
    val world = World(on = true)

    m When "its state is read and each step is taken"
    val state = world.account.state.first()
    val challenge = world.account.requestCode("someone@example.com")
    world.account.signIn(challenge, "123456")
    val deletion = world.account.requestDeletion()
    world.account.confirmDeletion(deletion, "654321")
    world.account.signOut()

    m Then "the state and every answer come from the account"
    assertEquals(AccountState.SignedIn("someone@example.com"), state)
    assertEquals(CodeChallenge("someone@example.com", "st-1"), challenge)
    assertEquals(
      listOf("code:someone@example.com", "sign-in:123456", "delete", "confirm:654321", "sign-out"),
      world.real.asked,
    )
  }

  @Test
  fun `With the account off, nobody is signed in, even on a device that signed in before`() =
    coScenario {
      m Given "a config that turns the account off, on a device with a stored session"
      val world = World(on = false)

      m When "the state is read"
      val state = world.account.state.first()

      // The session stays where it is, unread: a header that said "signed in" over writes
      // that all fail as signed out would be two answers to one question
      m Then "it says signed out, and the stored session was never reached"
      assertEquals(AccountState.SignedOut, state)
      assertEquals(0, world.opened)
    }

  @Test
  fun `With the account off, no step reaches the service`() = coScenario {
    m Given "a config that turns the account off"
    val world = World(on = false)

    m When "each step is taken"
    val failures = listOf(
      world.failureOf { world.account.requestCode("someone@example.com") },
      world.failureOf { world.account.signIn(CodeChallenge("a@b.c", "st-1"), "123456") },
      world.failureOf { world.account.requestDeletion() },
      world.failureOf { world.account.confirmDeletion(DeletionChallenge("del-1"), "654321") },
    )

    m Then "each is told that the account is not available, and nothing was asked"
    failures.forEach { assertInstanceOf(AccountFailure.Unavailable::class.java, it) }
    assertEquals(0, world.opened)
  }

  @Test
  fun `With the account off, signing out leaves the stored session alone`() = coScenario {
    m Given "a config that turns the account off, on a device with a stored session"
    val world = World(on = false)

    m When "the person signs out, as of the wallet beside it"
    val failure = world.failureOf { world.account.signOut() }

    // The key going back on must find the session as it was left
    m Then "nothing fails, and the stored session was never reached"
    assertEquals(null, failure)
    assertEquals(0, world.opened)
  }

  @Test
  fun `With no word from the config the account is off`() = coScenario {
    m Given "a config that says nothing of the account"
    val world = World(on = null)

    m When "the state is read"
    val state = world.account.state.first()

    m Then "it says signed out, and the stored session was never reached"
    assertEquals(AccountState.SignedOut, state)
    assertEquals(0, world.opened)
  }
}
