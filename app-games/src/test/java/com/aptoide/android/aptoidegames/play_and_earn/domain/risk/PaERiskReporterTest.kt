package com.aptoide.android.aptoidegames.play_and_earn.domain.risk

import cm.aptoide.pt.play_and_earn.sessions.data.PaERiskSignalsRepository
import cm.aptoide.pt.test.gherkin.coScenario
import com.aptoide.android.aptoidegames.device_info.checks.DeviceCheckGroup
import com.aptoide.android.aptoidegames.device_info.checks.DeviceCheckOutcome
import com.aptoide.android.aptoidegames.device_info.checks.DeviceCheckReport
import com.aptoide.android.aptoidegames.device_info.checks.DeviceCheckResult
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.currentTime
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import java.io.IOException

// AND-960: the device report goes out before what the backend judges with it, and never holds
// that up for long.
@OptIn(ExperimentalCoroutinesApi::class)
internal class PaERiskReporterTest {

  private class FakeRepository : PaERiskSignalsRepository {
    val sent = mutableListOf<Pair<Map<String, String>, String?>>()
    var result: Result<Unit> = Result.success(Unit)
    var gate: CompletableDeferred<Unit>? = null
    var thrown: Exception? = null

    override suspend fun send(checks: Map<String, String>, appSignature: String?): Result<Unit> {
      sent += checks to appSignature
      gate?.await()
      thrown?.let { throw it }
      return result
    }
  }

  private val repository = FakeRepository()
  private var results = listOf(
    DeviceCheckResult("xposed", DeviceCheckGroup.RUNTIME, DeviceCheckOutcome.FIRED),
    DeviceCheckResult("root_files", DeviceCheckGroup.ROOT, DeviceCheckOutcome.CLEAR),
    DeviceCheckResult("emulator_props", DeviceCheckGroup.EMULATOR, DeviceCheckOutcome.FAILED),
  )
  private var signature: () -> String? = { "ab".repeat(32) }
  private var now = 1_000_000L
  private var wallet: String? = "0xWalletA"

  private fun reporter(scope: TestScope) = PaERiskReporter(
    runChecks = { DeviceCheckReport(results) },
    repository = repository,
    walletAddress = { wallet },
    appSignature = { signature() },
    nowMillis = { now },
    scope = scope.backgroundScope,
  )

  @Test
  fun `The report says what each check found, by name, and how the app is signed`() =
    coScenario { scope ->
      m Given "three checks ran: one fired, one is clear, one could not run"
      val reporter = reporter(scope)

      m When "the report is sent before an action"
      reporter.sendBeforeAction()

      m Then "one report went, with the three names, their outcomes and the signature"
      assertEquals(
        listOf(
          mapOf("xposed" to "fired", "root_files" to "clear", "emulator_props" to "failed") to
            "ab".repeat(32)
        ),
        repository.sent
      )
    }

  @Test
  fun `A signature that cannot be read does not stop the report`() = coScenario { scope ->
    m Given "reading the app's own signature throws"
    signature = { throw IllegalStateException("no package info") }

    m When "the report is sent"
    reporter(scope).sendBeforeAction()

    m Then "it goes without a signature"
    assertEquals(listOf<String?>(null), repository.sent.map { it.second })
  }

  @Test
  fun `No check ran, nothing is sent`() = coScenario { scope ->
    m Given "no check ran"
    results = emptyList()

    m When "the report is asked for"
    reporter(scope).sendBeforeAction()

    m Then "the backend is not called"
    assertEquals(0, repository.sent.size)
  }

  @Test
  fun `The same report is not sent again within five minutes`() = coScenario { scope ->
    m Given "a report the backend received"
    val reporter = reporter(scope)
    reporter.sendBeforeAction()

    m When "another action comes just under five minutes later"
    now += PaERiskReporter.RESEND_AFTER_MILLIS - 1
    reporter.sendBeforeAction()

    m Then "it was sent once"
    assertEquals(1, repository.sent.size)
  }

  @Test
  fun `After five minutes the same report goes again`() = coScenario { scope ->
    m Given "a report the backend received"
    val reporter = reporter(scope)
    reporter.sendBeforeAction()

    m When "another action comes five minutes later"
    now += PaERiskReporter.RESEND_AFTER_MILLIS
    reporter.sendBeforeAction()

    m Then "it was sent twice"
    assertEquals(2, repository.sent.size)
  }

  @Test
  fun `A report that changed goes at once`() = coScenario { scope ->
    m Given "a report the backend received"
    val reporter = reporter(scope)
    reporter.sendBeforeAction()

    m When "a check that could not run before now fires"
    results = results.map {
      if (it.name == "emulator_props") it.copy(outcome = DeviceCheckOutcome.FIRED) else it
    }
    reporter.sendBeforeAction()

    m Then "the new report was sent too"
    assertEquals(listOf("failed", "fired"), repository.sent.map { it.first["emulator_props"] })
  }

  @Test
  fun `A report that failed is not tried again for half a minute`() = coScenario { scope ->
    m Given "a report that did not reach the backend"
    val reporter = reporter(scope)
    repository.result = Result.failure(IOException("offline"))
    reporter.sendBeforeAction()

    m When "the next action comes just under half a minute later"
    repository.result = Result.success(Unit)
    now += PaERiskReporter.RETRY_AFTER_MILLIS - 1
    val startedAt = scope.currentTime
    reporter.sendBeforeAction()

    m Then "nothing was sent again and the action did not wait"
    assertEquals(1, repository.sent.size)
    assertEquals(0L, scope.currentTime - startedAt)
  }

  @Test
  fun `A report that failed goes again after half a minute`() = coScenario { scope ->
    m Given "a report that did not reach the backend"
    val reporter = reporter(scope)
    repository.result = Result.failure(IOException("offline"))
    reporter.sendBeforeAction()

    m When "the next action comes half a minute later"
    repository.result = Result.success(Unit)
    now += PaERiskReporter.RETRY_AFTER_MILLIS
    reporter.sendBeforeAction()

    m Then "it was sent again"
    assertEquals(2, repository.sent.size)
  }

  @Test
  fun `A repository that throws does not reach the action`() = coScenario { scope ->
    m Given "a repository that throws instead of failing"
    repository.thrown = IllegalStateException("boom")

    m When "the report is sent before an action"
    reporter(scope).sendBeforeAction()

    m Then "it was tried once and nothing was thrown"
    assertEquals(1, repository.sent.size)
  }

  @Test
  fun `Signed out, nothing is sent`() = coScenario { scope ->
    m Given "nobody is signed in"
    wallet = null

    m When "the report is asked for"
    reporter(scope).sendBeforeAction()

    m Then "the backend is not called"
    assertEquals(0, repository.sent.size)
  }

  @Test
  fun `Another account on the same phone sends its own report at once`() = coScenario { scope ->
    m Given "a report the backend received for one account"
    val reporter = reporter(scope)
    reporter.sendBeforeAction()

    m When "another account signs in and acts a second later"
    wallet = "0xWalletB"
    now += 1_000
    reporter.sendBeforeAction()

    m Then "the same report went again, for the new account"
    assertEquals(2, repository.sent.size)
  }

  @Test
  fun `Another account does not join a report still on its way`() = coScenario { scope ->
    m Given "one account's report on its way"
    repository.gate = CompletableDeferred()
    val reporter = reporter(scope)
    reporter.sendBeforeAction()

    m When "another account signs in and acts"
    wallet = "0xWalletB"
    reporter.sendBeforeAction()

    m Then "a second request was made for it"
    assertEquals(2, repository.sent.size)
  }

  @Test
  fun `A report stuck for half a minute is not waited for again`() = coScenario { scope ->
    m Given "a report that has been on its way for half a minute"
    repository.gate = CompletableDeferred()
    val reporter = reporter(scope)
    reporter.sendBeforeAction()
    now += PaERiskReporter.STUCK_AFTER_MILLIS

    m When "the next action comes"
    val startedAt = scope.currentTime
    reporter.sendBeforeAction()

    m Then "it did not wait, and no second request was made"
    assertEquals(0L, scope.currentTime - startedAt)
    assertEquals(1, repository.sent.size)
  }

  @Test
  fun `An action waits three seconds for a slow report, then goes on`() = coScenario { scope ->
    m Given "a backend that does not answer"
    repository.gate = CompletableDeferred()
    val reporter = reporter(scope)

    m When "the report is sent before an action"
    val startedAt = scope.currentTime
    reporter.sendBeforeAction()

    m Then "the action went on after three seconds, and the report is still on its way"
    assertEquals(PaERiskReporter.WAIT_MILLIS, scope.currentTime - startedAt)
    assertEquals(1, repository.sent.size)
  }

  @Test
  fun `A slow report still counts once it arrives`() = coScenario { scope ->
    m Given "a report the caller stopped waiting for"
    val gate = CompletableDeferred<Unit>()
    repository.gate = gate
    val reporter = reporter(scope)
    reporter.sendBeforeAction()

    m When "the backend answers at last, and another action comes"
    gate.complete(Unit)
    scope.advanceUntilIdle()
    repository.gate = null
    reporter.sendBeforeAction()

    m Then "it was not sent a second time"
    assertEquals(1, repository.sent.size)
  }

  @Test
  fun `Two actions at once send one report`() = coScenario { scope ->
    m Given "a report on its way"
    val gate = CompletableDeferred<Unit>()
    repository.gate = gate
    val reporter = reporter(scope)
    reporter.sendBeforeAction()

    m When "a second action comes before the answer"
    reporter.sendBeforeAction()

    m Then "there is still one request"
    assertEquals(1, repository.sent.size)
  }

  @Test
  fun `Checks that blow up do not reach the action`() = coScenario { scope ->
    m Given "running the checks throws"
    val reporter = PaERiskReporter(
      runChecks = { throw IllegalStateException("boom") },
      repository = repository,
      walletAddress = { wallet },
      appSignature = { null },
      nowMillis = { now },
      scope = scope.backgroundScope,
    )

    m When "the report is sent before an action"
    reporter.sendBeforeAction()

    m Then "nothing was sent and nothing was thrown"
    assertEquals(0, repository.sent.size)
  }
}
