package com.aptoide.android.aptoidegames.account

import cm.aptoide.pt.feature_account.domain.Account
import cm.aptoide.pt.feature_account.domain.AccountFailure
import cm.aptoide.pt.feature_account.domain.AccountState
import cm.aptoide.pt.feature_account.domain.CodeChallenge
import cm.aptoide.pt.feature_flags.domain.FeatureFlags
import cm.aptoide.pt.test.fakes.notFaked
import cm.aptoide.pt.test.gherkin.coScenario
import com.aptoide.android.aptoidegames.analytics.AnalyticsSender
import com.aptoide.android.aptoidegames.analytics.GenericAnalytics
import com.aptoide.android.aptoidegames.newservices.SurfaceBackend
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import java.util.Optional

/** Signing in by a code sent to an address: the two steps of the screen, and their failures. */
@ExperimentalCoroutinesApi
internal class AccountSignInViewModelTest {

  private class Service : Account by notFaked() {
    val calls = mutableListOf<String>()
    var codeFailure: Exception? = null
    var signInFailure: Exception? = null
    var gate: CompletableDeferred<Unit>? = null
    val held = MutableStateFlow<AccountState>(AccountState.SignedOut)

    override val state: Flow<AccountState> = held

    override suspend fun requestCode(email: String): CodeChallenge {
      calls += "code:$email"
      gate?.await()
      codeFailure?.let { throw it }
      return CodeChallenge(email, state = "st-${calls.size}")
    }

    override suspend fun signIn(challenge: CodeChallenge, code: String) {
      calls += "sign-in:${challenge.state}:$code"
      gate?.await()
      signInFailure?.let { throw it }
    }
  }

  private class World(
    scope: TestScope,
    bound: Boolean = true,
    signedIn: Boolean = false,
  ) {
    val service = Service().apply {
      if (signedIn) held.value = AccountState.SignedIn("someone@example.com")
    }
    val events = mutableListOf<Pair<String, Map<String, Any?>?>>()
    val viewModel: AccountSignInViewModel

    init {
      Dispatchers.setMain(StandardTestDispatcher(scope.testScheduler))
      viewModel = AccountSignInViewModel(
        AccountGate(
          account = Optional.ofNullable(service.takeIf { bound }),
          names = Optional.empty(),
          surfaces = SurfaceBackend(
            object : FeatureFlags {
              override suspend fun getFlag(key: String, default: Boolean) = true
            },
            forced = null,
          ),
        ),
        GenericAnalytics(
          object : AnalyticsSender {
            override fun logEvent(name: String, params: Map<String, Any?>?) {
              events += name to params
            }
          }
        ),
      )
    }

    val state get() = viewModel.uiState.value
  }

  @AfterEach
  fun tearDown() = Dispatchers.resetMain()

  @Test
  fun `The screen opens on the email step`() = coScenario { scope ->
    m Given "the sign-in screen"
    val world = World(scope)

    m When "it opens"
    val state = world.state

    m Then "it asks for an address, and nothing was sent"
    assertEquals(AccountSignInUiState.Email(), state)
    assertEquals(emptyList<String>(), world.service.calls)
  }

  @Test
  fun `An address that is taken moves to the code step`() = coScenario { scope ->
    m Given "the email step"
    val world = World(scope)

    m When "an address is given"
    world.viewModel.requestCode("someone@example.com")
    scope.runCurrent()

    m Then "a code was asked for it, and the screen waits for the code"
    assertEquals(listOf("code:someone@example.com"), world.service.calls)
    assertEquals(
      AccountSignInUiState.Code(email = "someone@example.com", resendIn = 30),
      world.state,
    )
  }

  @Test
  fun `While the code is on its way the step is busy, and a second tap sends nothing`() =
    coScenario { scope ->
      m Given "an address given, and a service that takes its time"
      val world = World(scope)
      world.service.gate = CompletableDeferred()
      world.viewModel.requestCode("someone@example.com")
      scope.runCurrent()

      m When "the button is tapped again"
      val busy = world.state
      world.viewModel.requestCode("someone@example.com")
      scope.runCurrent()

      m Then "the step shows that it is busy, and one code was asked for"
      assertEquals(AccountSignInUiState.Email(busy = true), busy)
      assertEquals(1, world.service.calls.size)
    }

  @Test
  fun `A failure of the email step stays there and says what went wrong`() =
    coScenario { scope ->
      m Given "each way the email step fails"
      val failures = mapOf(
        AccountFailure.InvalidEmail() to AccountSignInFailure.INVALID_EMAIL,
        AccountFailure.TooManyRequests() to AccountSignInFailure.TOO_MANY_REQUESTS,
        AccountFailure.DeliveryFailed() to AccountSignInFailure.DELIVERY_FAILED,
        AccountFailure.NoConnection() to AccountSignInFailure.NO_CONNECTION,
        AccountFailure.Unavailable() to AccountSignInFailure.UNEXPECTED,
        AccountFailure.Unexpected() to AccountSignInFailure.UNEXPECTED,
      )
      val world = World(scope)

      m When "an address is given under each"
      val states = failures.keys.map { failure ->
        world.service.codeFailure = failure
        world.viewModel.requestCode("someone@example.com")
        scope.runCurrent()
        world.state
      }

      m Then "each leaves the email step, no longer busy, with its own failure"
      assertEquals(failures.values.map { AccountSignInUiState.Email(failure = it) }, states)
    }

  @Test
  fun `The right code signs in`() = coScenario { scope ->
    m Given "the code step"
    val world = World(scope)
    world.viewModel.requestCode("someone@example.com")
    scope.runCurrent()

    m When "the code is given"
    world.viewModel.submitCode("123456")
    scope.runCurrent()

    m Then "it went with the state of the code that was asked for, and the screen is done"
    assertEquals("sign-in:st-1:123456", world.service.calls.last())
    assertEquals(AccountSignInUiState.Done, world.state)
    m And "one event says that someone signed in, and nothing of who"
    assertEquals(listOf("account_signed_in" to emptyMap<String, Any?>()), world.events)
  }

  @Test
  fun `A code the service refuses stays on the code step and says so`() = coScenario { scope ->
    m Given "the code step, and a service that refuses the code"
    val world = World(scope)
    world.viewModel.requestCode("someone@example.com")
    scope.runCurrent()
    world.service.signInFailure = AccountFailure.WrongOrExpiredCode()

    m When "a code is given"
    world.viewModel.submitCode("000000")
    scope.runCurrent()

    m Then "the step says the code is wrong or expired, takes another, and no event is sent"
    assertEquals(emptyList<Pair<String, Map<String, Any?>?>>(), world.events)
    val state = world.state as AccountSignInUiState.Code
    assertEquals(AccountSignInFailure.WRONG_OR_EXPIRED_CODE, state.failure)
    assertEquals(false, state.busy)
    assertEquals("someone@example.com", state.email)
  }

  @Test
  fun `A new code can be asked for after half a minute, not before`() = coScenario { scope ->
    m Given "the code step, twenty-nine seconds after the code was asked for"
    val world = World(scope)
    world.viewModel.requestCode("someone@example.com")
    scope.runCurrent()
    scope.advanceTimeBy(29_000)
    scope.runCurrent()

    m When "a new code is asked for, then again two seconds later"
    val before = (world.state as AccountSignInUiState.Code).resendIn
    world.viewModel.resendCode()
    scope.runCurrent()
    val early = world.service.calls.size
    scope.advanceTimeBy(2_000)
    scope.runCurrent()
    val ready = (world.state as AccountSignInUiState.Code).resendIn
    world.viewModel.resendCode()
    scope.runCurrent()

    m Then "the first is ignored with a second left, and the second asks for one"
    assertEquals(1, before)
    assertEquals(1, early)
    assertEquals(0, ready)
    assertEquals(List(2) { "code:someone@example.com" }, world.service.calls)
    m And "the wait starts over, and the next code goes with the state of the new one"
    assertEquals(30, (world.state as AccountSignInUiState.Code).resendIn)
    world.viewModel.submitCode("123456")
    scope.runCurrent()
    assertEquals("sign-in:st-2:123456", world.service.calls.last())
  }

  @Test
  fun `A new code that cannot be sent says so, and keeps the old one usable`() =
    coScenario { scope ->
      m Given "the code step after half a minute, and a limit that was reached"
      val world = World(scope)
      world.viewModel.requestCode("someone@example.com")
      scope.runCurrent()
      scope.advanceTimeBy(30_000)
      scope.runCurrent()
      world.service.codeFailure = AccountFailure.TooManyRequests()

      m When "a new code is asked for, and the first code is given after all"
      world.viewModel.resendCode()
      scope.runCurrent()
      val refused = world.state as AccountSignInUiState.Code
      world.viewModel.submitCode("123456")
      scope.runCurrent()

      m Then "the step says too many were asked for, and the first code still signs in"
      assertEquals(AccountSignInFailure.TOO_MANY_REQUESTS, refused.failure)
      assertEquals("sign-in:st-1:123456", world.service.calls.last())
      assertEquals(AccountSignInUiState.Done, world.state)
      // Another try at once would only be refused again
      m And "the wait had started over"
      assertEquals(30, refused.resendIn)
    }

  @Test
  fun `A new code that fails for the connection can be asked for again at once`() =
    coScenario { scope ->
      m Given "the code step after half a minute, and no connection"
      val world = World(scope)
      world.viewModel.requestCode("someone@example.com")
      scope.runCurrent()
      scope.advanceTimeBy(30_000)
      scope.runCurrent()
      world.service.codeFailure = AccountFailure.NoConnection()

      m When "a new code is asked for, and again once the connection is back"
      world.viewModel.resendCode()
      scope.runCurrent()
      val failed = world.state as AccountSignInUiState.Code
      world.service.codeFailure = null
      world.viewModel.resendCode()
      scope.runCurrent()

      m Then "the first says there is no connection without a wait, and the second goes out"
      assertEquals(AccountSignInFailure.NO_CONNECTION, failed.failure)
      assertEquals(0, failed.resendIn)
      assertEquals(3, world.service.calls.size)
      assertEquals(AccountSignInUiState.Code("someone@example.com", resendIn = 30), world.state)
    }

  @Test
  fun `While a code is being checked, a second tap and a new code send nothing`() =
    coScenario { scope ->
      m Given "the code step after half a minute, with a code on its way to be checked"
      val world = World(scope)
      world.viewModel.requestCode("someone@example.com")
      scope.runCurrent()
      scope.advanceTimeBy(30_000)
      scope.runCurrent()
      world.service.gate = CompletableDeferred()
      world.viewModel.submitCode("123456")
      scope.runCurrent()

      m When "the code is given again, a new one is asked for, and the person goes back"
      world.viewModel.submitCode("123456")
      world.viewModel.resendCode()
      world.viewModel.changeEmail()
      scope.runCurrent()
      val waiting = world.state

      // Going back with a request on its way would let its answer land on a step that
      // never asked for it
      m Then "one check went out, and the step waits for it"
      assertEquals(listOf("code:someone@example.com", "sign-in:st-1:123456"), world.service.calls)
      assertEquals(AccountSignInUiState.Code("someone@example.com", busy = true), waiting)
    }

  @Test
  fun `Going back while a new code is on its way waits for it`() = coScenario { scope ->
    m Given "the code step, with a new code being asked for"
    val world = World(scope)
    world.viewModel.requestCode("someone@example.com")
    scope.runCurrent()
    scope.advanceTimeBy(30_000)
    scope.runCurrent()
    world.service.gate = CompletableDeferred()
    world.viewModel.resendCode()
    scope.runCurrent()

    m When "the person goes back before it answers, and again after"
    world.viewModel.changeEmail()
    val during = world.state
    world.service.gate?.complete(Unit)
    scope.runCurrent()
    world.viewModel.changeEmail()
    world.viewModel.submitCode("123456")
    scope.runCurrent()

    // A late answer must not become the handle of a code asked for another address
    m Then "the first is ignored, the second leaves the step, and no code can be given there"
    assertEquals(AccountSignInUiState.Code("someone@example.com", busy = true), during)
    assertEquals(AccountSignInUiState.Email(), world.state)
    assertEquals(List(2) { "code:someone@example.com" }, world.service.calls)
  }

  @Test
  fun `Each failure of the code step has its own text`() = coScenario { scope ->
    m Given "each way the code step fails, one of them not the account's own"
    val failures = mapOf(
      AccountFailure.WrongOrExpiredCode() to AccountSignInFailure.WRONG_OR_EXPIRED_CODE,
      AccountFailure.TooManyRequests() to AccountSignInFailure.TOO_MANY_REQUESTS,
      AccountFailure.NoConnection() to AccountSignInFailure.NO_CONNECTION,
      AccountFailure.DeliveryFailed() to AccountSignInFailure.DELIVERY_FAILED,
      AccountFailure.SignedOut() to AccountSignInFailure.UNEXPECTED,
      AccountFailure.Unavailable() to AccountSignInFailure.UNEXPECTED,
      AccountFailure.Unexpected() to AccountSignInFailure.UNEXPECTED,
      IllegalStateException("not the account's") to AccountSignInFailure.UNEXPECTED,
    )
    val world = World(scope)
    world.viewModel.requestCode("someone@example.com")
    scope.runCurrent()

    m When "a code is given under each"
    val states = failures.keys.map { failure ->
      world.service.signInFailure = failure
      world.viewModel.submitCode("000000")
      scope.runCurrent()
      world.state as AccountSignInUiState.Code
    }

    m Then "each is told as itself, the step takes another code, and nobody signed in"
    assertEquals(failures.values.toList(), states.map { it.failure })
    assertEquals(List(failures.size) { false }, states.map { it.busy })
    assertEquals(emptyList<Pair<String, Map<String, Any?>?>>(), world.events)
  }

  @Test
  fun `A failure nobody foresaw at the email step is told, and the step can be tried again`() =
    coScenario { scope ->
      m Given "an account that fails in a way that is not its own"
      val world = World(scope)
      world.service.codeFailure = IllegalStateException("not the account's")

      m When "an address is given, and again once the account works"
      world.viewModel.requestCode("someone@example.com")
      scope.runCurrent()
      val failed = world.state
      world.service.codeFailure = null
      world.viewModel.requestCode("someone@example.com")
      scope.runCurrent()

      // Left uncaught it would bring the app down, with the step busy for good
      m Then "the first says something went wrong, and the second moves on"
      assertEquals(AccountSignInUiState.Email(failure = AccountSignInFailure.UNEXPECTED), failed)
      assertEquals(AccountSignInUiState.Code("someone@example.com", resendIn = 30), world.state)
    }

  @Test
  fun `Another address starts over`() = coScenario { scope ->
    m Given "the code step"
    val world = World(scope)
    world.viewModel.requestCode("someone@example.com")
    scope.runCurrent()

    m When "the person goes back, time passes, and another address is given"
    world.viewModel.changeEmail()
    scope.advanceTimeBy(60_000)
    scope.runCurrent()
    val back = world.state
    world.viewModel.submitCode("123456")
    world.viewModel.resendCode()
    scope.runCurrent()
    val callsOnEmailStep = world.service.calls.size
    world.viewModel.requestCode("other@example.com")
    scope.runCurrent()
    val again = world.state
    world.viewModel.submitCode("123456")
    scope.runCurrent()

    m Then "the screen went to the email step and stayed, and no code could be given there"
    assertEquals(AccountSignInUiState.Email(), back)
    assertEquals(1, callsOnEmailStep)
    m And "the new address has its own wait, and its code goes with its own state"
    assertEquals(AccountSignInUiState.Code("other@example.com", resendIn = 30), again)
    assertEquals("sign-in:st-2:123456", world.service.calls.last())
  }

  @Test
  fun `Where there is no account, the screen leaves and sends nothing`() = coScenario { scope ->
    m Given "a build that binds no account, whose sign-in screen was reached all the same"
    val world = World(scope, bound = false)

    m When "it opens, and an address is given"
    scope.runCurrent()
    val opened = world.state
    world.viewModel.requestCode("someone@example.com")
    scope.runCurrent()

    // Any app can send this activity a route: the screen must not stay where it has no use
    m Then "the screen is done at once, and nothing was sent"
    assertEquals(AccountSignInUiState.Done, opened)
    assertEquals(AccountSignInUiState.Done, world.state)
    assertEquals(emptyList<String>(), world.service.calls)
    assertEquals(emptyList<Pair<String, Map<String, Any?>?>>(), world.events)
  }

  @Test
  fun `Someone signed in already has nothing to do on the sign-in screen`() =
    coScenario { scope ->
      m Given "someone signed in, whose sign-in screen was reached all the same"
      val world = World(scope, signedIn = true)

      m When "it opens, and an address is given"
      scope.runCurrent()
      world.viewModel.requestCode("other@example.com")
      scope.runCurrent()

      // A second sign-in would put another person's session over this one
      m Then "the screen is done at once, no code is asked for, and no event says signed in"
      assertEquals(AccountSignInUiState.Done, world.state)
      assertEquals(emptyList<String>(), world.service.calls)
      assertEquals(emptyList<Pair<String, Map<String, Any?>?>>(), world.events)
    }

  @Test
  fun `What the screen holds does not print the address`() = coScenario {
    m Given "the code step for an address"
    val state = AccountSignInUiState.Code(email = "someone@example.com")

    m When "it is printed"
    val printed = state.toString()

    m Then "the address is not in it"
    assertEquals(false, printed.contains("someone"))
  }
}
