package com.aptoide.android.aptoidegames.play_and_earn.presentation.app_view

import cm.aptoide.pt.campaigns.domain.PaEAttribution
import cm.aptoide.pt.campaigns.domain.PaEAttributionStatus
import cm.aptoide.pt.campaigns.domain.PaEAttributionStatus.ACTIVE
import cm.aptoide.pt.campaigns.domain.PaEAttributionStatus.NOT_STARTED
import cm.aptoide.pt.campaigns.domain.PaEInstallStage
import cm.aptoide.pt.campaigns.domain.PaEInstallStageResult
import cm.aptoide.pt.campaigns.domain.PaEMissions
import cm.aptoide.pt.campaigns.domain.PaETracking
import cm.aptoide.pt.test.gherkin.coScenario
import cm.aptoide.pt.test.gherkin.scenario
import com.aptoide.android.aptoidegames.play_and_earn.data.InMemoryPreferencesDataStore
import com.aptoide.android.aptoidegames.play_and_earn.data.PaEInstallFacts
import com.aptoide.android.aptoidegames.play_and_earn.domain.installs.PaEInstallOpens
import com.aptoide.android.aptoidegames.play_and_earn.presentation.analytics.PaEStateCheckResult
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.IOException
import java.util.concurrent.TimeUnit

// AND-1005: what holds the install stage of the Rewards tab between the rule and the screen:
// the evidence it reads, the changes it tells, the card that stays, and "Check now".
@OptIn(ExperimentalCoroutinesApi::class)
internal class PaEInstallStageModelTest {

  private var now = INSTALLED_AT + HOUR
  private var wallet: String? = OWNER
  private var firstInstallTime: Long? = INSTALLED_AT
  private val facts = PaEInstallFacts(InMemoryPreferencesDataStore(), nowMillis = { now })
  private val changes = mutableListOf<String>()

  private fun model() = PaEInstallStageModel(
    facts = facts,
    walletAddress = { wallet },
    waitHours = { 24 },
    graceMinutes = { 60 },
    nowMillis = { now },
    firstInstallTime = { firstInstallTime },
    stageChanged = { packageName, from, to, opened, waitHours ->
      changes += "$packageName ${from?.param} ${to.param} $opened $waitHours"
    },
  )

  private fun missions(
    status: PaEAttributionStatus?,
    fromCache: Boolean = false,
  ) = PaEMissions(
    checkpoints = emptyList(),
    missions = emptyList(),
    attribution = status?.let { PaEAttribution(it) },
    tracking = PaETracking.MMP,
    fromCache = fromCache,
  )

  private suspend fun installedByUs() {
    facts.started(GAME, OWNER, fromPaEView = true)
    facts.finished(GAME, OWNER)
  }

  @Test
  fun `An install of ours, never opened, waits on the user`() = coScenario {
    m Given "an install this app started, finished an hour ago"
    installedByUs()

    m When "the stage is computed"
    val result = model().compute(GAME, missions(NOT_STARTED), isInstalled = true)

    m Then "it waits on the user until 24 hours after the phone's install time"
    assertEquals(PaEInstallStage.WAITING_ON_USER, result.stage)
    assertEquals(INSTALLED_AT + 24 * HOUR, result.changesAt)
  }

  @Test
  fun `An open told by our launch moves it to waiting on the game`() = coScenario {
    m Given "an install of ours"
    installedByUs()

    m When "our Play button opens the game, and the stage is computed"
    PaEInstallOpens(facts) { wallet }.opened(GAME)
    val result = model().compute(GAME, missions(NOT_STARTED), isInstalled = true)

    m Then "it waits on the game"
    assertEquals(PaEInstallStage.WAITING_ON_GAME, result.stage)
    assertTrue(result.opened)
  }

  @Test
  fun `Opening the game again after the limit starts no new wait`() = coScenario {
    m Given "an install of ours opened in its first hour"
    installedByUs()
    val opens = PaEInstallOpens(facts) { wallet }
    opens.opened(GAME)

    m When "it is opened again at hour 30, and the stage is computed"
    now = INSTALLED_AT + 30 * HOUR
    opens.opened(GAME)
    val result = model().compute(GAME, missions(NOT_STARTED), isInstalled = true)

    m Then "it still could not confirm (AND-1032)"
    assertEquals(PaEInstallStage.NOT_CONFIRMED, result.stage)
  }

  @Test
  fun `A game on the phone with no install of ours was already installed`() = coScenario {
    m Given "no install fact for the game, or no account"
    m When "the stage is computed with each"
    val noFact = model().compute(GAME, missions(NOT_STARTED), isInstalled = true)
    wallet = null
    val noAccount = model().compute(GAME, missions(NOT_STARTED), isInstalled = true)

    m Then "both read already installed"
    assertEquals(PaEInstallStage.ALREADY_INSTALLED, noFact.stage)
    assertEquals(PaEInstallStage.ALREADY_INSTALLED, noAccount.stage)
  }

  @Test
  fun `A stage change is told once, whatever the number of visits`() = coScenario {
    m Given "an install of ours"
    installedByUs()

    m When "the tab computes the same stage on two visits, then the limit passes"
    model().compute(GAME, missions(NOT_STARTED), isInstalled = true)
    model().compute(GAME, missions(NOT_STARTED), isInstalled = true)
    now = INSTALLED_AT + 30 * HOUR
    model().compute(GAME, missions(NOT_STARTED), isInstalled = true)

    m Then "two changes are told: the first stage, then could not confirm, with the hours"
    assertEquals(
      listOf(
        "$GAME null waiting_user false 1",
        "$GAME waiting_user not_confirmed false 30",
      ),
      changes,
    )
  }

  @Test
  fun `A game with no install of ours tells no change`() = coScenario {
    m Given "no install fact"
    m When "the stage is computed"
    model().compute(GAME, missions(NOT_STARTED), isInstalled = true)

    m Then "nothing is told: there is nowhere to keep the stage"
    assertTrue(changes.isEmpty())
  }

  @Test
  fun `Missions from the cache keep the last stage computed`() = coScenario {
    m Given "a tab showing waiting on the user"
    installedByUs()
    val model = model()
    model.compute(GAME, missions(NOT_STARTED), isInstalled = true)

    m When "a reload fails and the missions come from the cache, with no attribution"
    val result = model.compute(GAME, missions(null, fromCache = true), isInstalled = true)

    m Then "the stage stays"
    assertEquals(PaEInstallStage.WAITING_ON_USER, result.stage)
  }

  @Test
  fun `A cached read with nothing kept is shown but never recorded nor told`() = coScenario {
    m Given "an install of ours already seen waiting on the user, and a fresh process"
    installedByUs()
    model().compute(GAME, missions(NOT_STARTED), isInstalled = true)
    changes.clear()
    val fresh = model()

    m When "the first read of the new process comes from the cache, with no attribution"
    fresh.compute(GAME, missions(null, fromCache = true), isInstalled = true)

    m Then "no change is told, and the next good answer is no change either"
    fresh.compute(GAME, missions(NOT_STARTED), isInstalled = true)
    assertTrue(changes.isEmpty())
  }

  @Test
  fun `Another account never gets the stage kept for the last one`() = coScenario {
    m Given "a tab showing waiting on the user for one wallet"
    installedByUs()
    val model = model()
    model.compute(GAME, missions(NOT_STARTED), isInstalled = true)

    m When "another wallet signs in and the missions come from the cache"
    wallet = "0xOtherWallet"
    val result = model.compute(GAME, missions(null, fromCache = true), isInstalled = true)

    m Then "nothing is carried over: with no answer, that wallet sees the missions"
    assertEquals(PaEInstallStage.MISSIONS, result.stage)
  }

  @Test
  fun `The confirmed card shows until it is consumed`() = coScenario {
    m Given "an install of ours the backend confirmed"
    installedByUs()
    val model = model()

    m When "the stage is computed, the card consumed, and computed again"
    val first = model.compute(GAME, missions(ACTIVE), isInstalled = true)
    model.consumeConfirmed(GAME)
    val after = model.compute(GAME, missions(ACTIVE), isInstalled = true)

    m Then "the card showed, then the missions"
    assertEquals(PaEInstallStage.CONFIRMED, first.stage)
    assertEquals(PaEInstallStage.MISSIONS, after.stage)
  }

  // ---------------------------------------------------------------------------------- Latch

  @Test
  fun `While the latch is set, a missions result keeps the confirmed card`() = scenario {
    m Given "the card was shown on this screen, and the fact now says it was consumed"
    val missions = PaEInstallStageResult(PaEInstallStage.MISSIONS, true, null, INSTALLED_AT)

    m When "the screen applies the latch"
    val shown = latchedStage(missions, latched = true)
    val unlatched = latchedStage(missions, latched = false)

    m Then "the card stays while latched, the missions show otherwise"
    assertEquals(PaEInstallStage.CONFIRMED, shown.stage)
    assertEquals(PaEInstallStage.MISSIONS, unlatched.stage)
  }

  @Test
  fun `The latch does not hide a refusal`() = scenario {
    m Given "the backend refused the install after the card showed"
    val refused = PaEInstallStageResult(PaEInstallStage.NOT_ELIGIBLE, true, null, INSTALLED_AT)

    m When "the screen applies the latch"
    m Then "the refusal shows"
    assertEquals(PaEInstallStage.NOT_ELIGIBLE, latchedStage(refused, latched = true).stage)
  }

  // ------------------------------------------------------------------------------ Check now

  @Test
  fun `Check now twice starts one request`() = runTest {
    val check = PaEStageCheck(this)
    val answer = CompletableDeferred<Result<PaEMissions>>()
    var requests = 0
    val results = mutableListOf<PaEStateCheckResult>()
    val request: suspend () -> Result<PaEMissions> = { requests++; answer.await() }

    val first = check.check(request) { results += it }
    runCurrent()
    val second = check.check(request) { results += it }
    answer.complete(Result.success(missions(ACTIVE)))
    runCurrent()

    assertTrue(first)
    assertFalse(second)
    assertEquals(1, requests)
    assertEquals(listOf(PaEStateCheckResult.CONFIRMED), results)
  }

  @Test
  fun `Check now stays disabled five seconds after its answer`() = runTest {
    val check = PaEStageCheck(this)
    check.check({ Result.success(missions(NOT_STARTED)) }) {}
    runCurrent()
    assertTrue(check.busy.value)

    advanceTimeBy(4_999)
    assertTrue(check.busy.value)
    assertFalse(check.check({ Result.success(missions(NOT_STARTED)) }) {})

    advanceTimeBy(2)
    assertFalse(check.busy.value)
  }

  @Test
  fun `A failed check is an error and changes nothing else`() = runTest {
    val check = PaEStageCheck(this)
    val results = mutableListOf<PaEStateCheckResult>()

    check.check({ Result.failure(IOException("offline")) }) { results += it }
    runCurrent()

    assertEquals(listOf(PaEStateCheckResult.ERROR), results)
  }

  @Test
  fun `A check's answer is read as confirmed, waiting or not eligible`() = scenario {
    m Given "the backend's answers"
    m When "each is read"
    val read = listOf(ACTIVE, PaEAttributionStatus.COMPLETED, NOT_STARTED, null,
      PaEAttributionStatus.NOT_ELIGIBLE)
      .map { stageCheckResult(Result.success(missions(it))) }

    m Then "a confirmation, a wait, or a refusal"
    assertEquals(
      listOf(
        PaEStateCheckResult.CONFIRMED,
        PaEStateCheckResult.CONFIRMED,
        PaEStateCheckResult.WAITING,
        PaEStateCheckResult.WAITING,
        PaEStateCheckResult.NOT_ELIGIBLE,
      ),
      read,
    )
  }

  private companion object {
    const val GAME = "com.game"
    const val OWNER = "0xOwner"
    val HOUR = TimeUnit.HOURS.toMillis(1)
    val INSTALLED_AT = TimeUnit.DAYS.toMillis(20_000)
  }
}
