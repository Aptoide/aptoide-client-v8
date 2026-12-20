package com.aptoide.android.aptoidegames.play_and_earn.presentation.blocked

import cm.aptoide.pt.test.gherkin.coScenario
import com.aptoide.android.aptoidegames.play_and_earn.domain.sessions.PaEVpnCheck
import com.aptoide.android.aptoidegames.play_and_earn.domain.sessions.PaEVpnCheckResult
import com.aptoide.android.aptoidegames.play_and_earn.presentation.analytics.PaEBlockedAction
import com.aptoide.android.aptoidegames.play_and_earn.presentation.analytics.PaEBlockedRetryResult
import com.aptoide.android.aptoidegames.play_and_earn.presentation.analytics.PaEBlockedSurface
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

// AND-1007 (T8): "Try again" checks the phone's own VPN report before any request is sent.
@OptIn(ExperimentalCoroutinesApi::class)
internal class PaETryAgainTest {

  private val clicks = mutableListOf<Triple<PaEBlockedSurface, String?, PaEBlockedAction>>()
  private val results = mutableListOf<Triple<PaEBlockedSurface, String?, PaEBlockedRetryResult>>()
  private var checks = 0
  private var answer: CompletableDeferred<PaEVpnCheckResult>? = null
  private var next = PaEVpnCheckResult.OFF

  private val vpnCheck = PaEVpnCheck {
    checks++
    answer?.await() ?: next
  }

  private val scopes = mutableListOf<CoroutineScope>()

  /** Runs at once, on the test's clock. */
  private fun TestScope.screenScope() =
    CoroutineScope(UnconfinedTestDispatcher(testScheduler) + Job()).also { scopes += it }

  @AfterEach
  fun tearDown() = scopes.forEach { it.cancel() }

  private fun TestScope.tryAgain() = PaETryAgain(
    scope = screenScope(),
    vpnCheck = vpnCheck,
    surface = PaEBlockedSurface.REWARDS_TAB,
    clicked = { s, c, a -> clicks += Triple(s, c, a) },
    ended = { s, c, r -> results += Triple(s, c, r) },
  )

  @Test
  fun `VPN off runs the fix and tells it cleared`() = coScenario { test ->
    m Given "a VPN refusal and the VPN now off"
    val tryAgain = test.tryAgain()
    var fixed = 0

    m When "the user taps Try again"
    tryAgain.tryAgain(VPN) { fixed++ }

    m Then "the fix runs once, and one click and one cleared result are told"
    assertEquals(1, fixed)
    assertEquals(listOf(Triple(SURFACE, VPN, PaEBlockedAction.TRY_AGAIN)), clicks)
    assertEquals(listOf(Triple(SURFACE, VPN, PaEBlockedRetryResult.CLEARED)), results)
  }

  @Test
  fun `VPN still on runs nothing and says so`() = coScenario { test ->
    m Given "a VPN refusal and the VPN still on"
    next = PaEVpnCheckResult.STILL_ON
    val tryAgain = test.tryAgain()
    var fixed = 0

    m When "the user taps Try again"
    tryAgain.tryAgain(VPN) { fixed++ }

    m Then "nothing runs, the note shows and the result is still blocked"
    assertEquals(0, fixed)
    assertEquals(PaEVpnCheckResult.STILL_ON, tryAgain.state.value.lastResult)
    assertEquals(PaEBlockedRetryResult.STILL_BLOCKED, results.single().third)
  }

  @Test
  fun `A VPN that cannot be read runs nothing and is an error`() =
    coScenario { test ->
      m Given "a phone whose network state cannot be read"
      next = PaEVpnCheckResult.UNKNOWN
      val tryAgain = test.tryAgain()
      var fixed = 0

      m When "the user taps Try again"
      tryAgain.tryAgain(VPN) { fixed++ }

      m Then "nothing runs and the result is an error"
      assertEquals(0, fixed)
      assertEquals(PaEBlockedRetryResult.ERROR, results.single().third)
    }

  @Test
  fun `A failing check runs nothing and is an error`() = coScenario { test ->
    m Given "a check that throws"
    val tryAgain = PaETryAgain(
      scope = test.screenScope(),
      vpnCheck = { error("boom") },
      surface = SURFACE,
      clicked = { s, c, a -> clicks += Triple(s, c, a) },
      ended = { s, c, r -> results += Triple(s, c, r) },
    )
    var fixed = 0

    m When "the user taps Try again"
    tryAgain.tryAgain(VPN) { fixed++ }

    m Then "nothing runs, one click and one error"
    assertEquals(0, fixed)
    assertEquals(1, clicks.size)
    assertEquals(PaEBlockedRetryResult.ERROR, results.single().third)
    assertFalse(tryAgain.state.value.checking)
  }

  @Test
  fun `Two taps run one check`() = coScenario { test ->
    m Given "a check that has not answered yet"
    answer = CompletableDeferred()
    val tryAgain = test.tryAgain()
    var fixed = 0

    m When "the user taps twice, then the check answers"
    tryAgain.tryAgain(VPN) { fixed++ }
    tryAgain.tryAgain(VPN) { fixed++ }
    assertTrue(tryAgain.state.value.checking)
    answer!!.complete(PaEVpnCheckResult.OFF)

    m Then "one check ran, one click and one result were told"
    assertEquals(1, checks)
    assertEquals(1, fixed)
    assertEquals(1, clicks.size)
    assertEquals(1, results.size)
  }

  @Test
  fun `The button rests for 3 seconds after a check`() = coScenario { test ->
    m Given "a check that ended with the VPN still on"
    next = PaEVpnCheckResult.STILL_ON
    val tryAgain = test.tryAgain()
    tryAgain.tryAgain(VPN) {}

    m When "the user taps at once, just before 3 seconds, and at 3 seconds"
    tryAgain.tryAgain(VPN) {}
    test.advanceTimeBy(2_999)
    tryAgain.tryAgain(VPN) {}
    val restingJustBefore = !tryAgain.state.value.enabled
    test.advanceTimeBy(1)
    test.runCurrent()
    tryAgain.tryAgain(VPN) {}

    m Then "the taps inside the 3 seconds are ignored, the later one checks again"
    assertTrue(restingJustBefore)
    assertEquals(2, checks)
    assertEquals(2, clicks.size)
    assertEquals(2, results.size)
  }

  @Test
  fun `A fix that fails does not leave the button off`() = coScenario { test ->
    m Given "the VPN off, and a fix that throws"
    val scope = CoroutineScope(
      UnconfinedTestDispatcher(test.testScheduler) + Job() + CoroutineExceptionHandler { _, _ -> }
    ).also { scopes += it }
    val tryAgain = PaETryAgain(scope, vpnCheck, SURFACE, { _, _, _ -> }, { _, _, _ -> })

    m When "the user taps Try again"
    tryAgain.tryAgain(VPN) { throw IllegalStateException("fix failed") }
    test.runCurrent()

    m Then "the button can be tapped again"
    assertTrue(tryAgain.state.value.enabled)
  }

  @Test
  fun `Leaving the screen forgets the last note`() = coScenario { test ->
    m Given "a check that found the VPN still on"
    next = PaEVpnCheckResult.STILL_ON
    val tryAgain = test.tryAgain()
    tryAgain.tryAgain(VPN) {}

    m When "the screen forgets its note"
    tryAgain.forgetNote()

    m Then "no note is left to show"
    assertEquals(null, tryAgain.state.value.lastResult)
  }

  @Test
  fun `A cancelled check runs nothing and is still told`() =
    coScenario { test ->
      m Given "a check under way on a screen that is going away"
      answer = CompletableDeferred()
      val scope = test.screenScope()
      val tryAgain = PaETryAgain(
        scope = scope,
        vpnCheck = vpnCheck,
        surface = SURFACE,
        clicked = { s, c, a -> clicks += Triple(s, c, a) },
        ended = { s, c, r -> results += Triple(s, c, r) },
      )
      var fixed = 0
      tryAgain.tryAgain(VPN) { fixed++ }

      m When "the screen goes before the answer"
      scope.cancel()

      m Then "nothing runs, and the click still has its result"
      assertEquals(0, fixed)
      assertEquals(PaEBlockedRetryResult.ERROR, results.single().third)
    }

  private companion object {
    const val VPN = "VPN_NOT_ALLOWED"
    val SURFACE = PaEBlockedSurface.REWARDS_TAB
  }
}
