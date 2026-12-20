package com.aptoide.android.aptoidegames.play_and_earn.presentation.sign_in

import cm.aptoide.pt.test.gherkin.scenario
import com.aptoide.android.aptoidegames.play_and_earn.presentation.analytics.PaESignInReason
import com.aptoide.android.aptoidegames.play_and_earn.presentation.analytics.PaESignInResult
import com.aptoide.android.aptoidegames.play_and_earn.presentation.analytics.PaESignInSource
import com.aptoide.android.aptoidegames.play_and_earn.presentation.analytics.RecordingPaEAnalytics
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

// AND-1003: one `pae_signin_result` per sign-in attempt, with where it started.
internal class PaESignInAttemptsTest {

  private val recorded = RecordingPaEAnalytics()
  private val attempts = PaESignInAttempts(recorded.analytics::sendPaESignInResult)
  private val results get() = recorded.named("pae_signin_result")

  @Test
  fun `A success is told once, with where it started`() = scenario {
    m Given "a sign-in started from the bonus offer"
    attempts.start(PaESignInSource.REWARD)

    m When "it succeeds, and the success is somehow handled twice"
    attempts.end(null)
    attempts.end(null)

    m Then "one success is told, from the reward source"
    assertEquals(listOf(mapOf("result" to "success", "source" to "reward")), results)
  }

  @Test
  fun `A cancel is told with its step`() = scenario {
    m Given "a sign-in started from an install"
    attempts.start(PaESignInSource.INSTALL)

    m When "the user closes the consent screen"
    attempts.end(cancelled(PaESignInReason.CONSENT))

    m Then "one cancel at the consent step is told"
    assertEquals(
      listOf(mapOf("result" to "cancelled", "reason" to "consent", "source" to "install")),
      results,
    )
  }

  @Test
  fun `Each attempt tells its own result, and a late one tells nothing`() = scenario {
    m Given "a sign-in from the account screen"
    attempts.start(PaESignInSource.ACCOUNT)

    m When "it fails, the user tries again, it fails again, then a late error arrives"
    attempts.end(failed(PaESignInReason.CREDENTIAL))
    attempts.start(PaESignInSource.ACCOUNT)
    attempts.end(failed(PaESignInReason.NO_ACCOUNT))
    attempts.end(failed(PaESignInReason.AUTHORIZATION))

    m Then "two results are told, one per attempt"
    assertEquals(
      listOf(
        mapOf("result" to "failed", "reason" to "credential", "source" to "account"),
        mapOf("result" to "failed", "reason" to "no_account", "source" to "account"),
      ),
      results,
    )
  }

  @Test
  fun `A new attempt replaces one that never ended, which tells nothing`() = scenario {
    m Given "a sign-in left with no callback, from the bonus offer"
    attempts.start(PaESignInSource.REWARD)

    m When "the user starts again from the account screen, and that one succeeds"
    attempts.start(PaESignInSource.ACCOUNT)
    attempts.end(null)

    m Then "only the second is told: an abandon is under-counted, never counted twice"
    assertEquals(listOf(mapOf("result" to "success", "source" to "account")), results)
  }

  @Test
  fun `With no attempt in progress nothing is told`() = scenario {
    m Given "no sign-in started"

    m When "a result arrives"
    attempts.end(PaESignInOutcome(PaESignInResult.FAILED, PaESignInReason.BACKEND))

    m Then "nothing is told"
    assertEquals(emptyList<Map<String, Any?>?>(), results)
  }
}
