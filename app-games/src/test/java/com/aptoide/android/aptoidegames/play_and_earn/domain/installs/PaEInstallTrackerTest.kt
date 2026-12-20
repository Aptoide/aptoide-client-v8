package com.aptoide.android.aptoidegames.play_and_earn.domain.installs

import cm.aptoide.pt.aptoide_network.play_and_earn.PaERefusal
import cm.aptoide.pt.aptoide_network.play_and_earn.PaERefusalCode
import cm.aptoide.pt.aptoide_network.play_and_earn.PaERefusalException
import cm.aptoide.pt.play_and_earn.sessions.data.PaEInstallAnswer
import cm.aptoide.pt.play_and_earn.sessions.data.PaEInstallsRepository
import cm.aptoide.pt.test.gherkin.coScenario
import com.aptoide.android.aptoidegames.play_and_earn.data.InMemoryPreferencesDataStore
import com.aptoide.android.aptoidegames.play_and_earn.data.PaEInstallFact
import com.aptoide.android.aptoidegames.play_and_earn.data.PaEInstallFact.Entry
import com.aptoide.android.aptoidegames.play_and_earn.data.PaEInstallFacts
import com.aptoide.android.aptoidegames.play_and_earn.data.PaEPendingInstall
import com.aptoide.android.aptoidegames.play_and_earn.data.PaEPendingInstall.Click
import com.aptoide.android.aptoidegames.play_and_earn.data.PaEPendingInstalls
import com.aptoide.android.aptoidegames.play_and_earn.domain.mmp.PaEMmpClickCampaign
import com.aptoide.android.aptoidegames.play_and_earn.domain.mmp.PaEMmpClickOutcome
import com.aptoide.android.aptoidegames.play_and_earn.domain.mmp.PaEMmpClickSender
import com.aptoide.android.aptoidegames.play_and_earn.domain.mmp.PaEMmpClickUrlSource
import com.aptoide.android.aptoidegames.play_and_earn.domain.risk.PaEDeviceReport
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.EnumSource
import org.junit.jupiter.params.provider.ValueSource
import retrofit2.HttpException
import retrofit2.Response
import java.io.IOException
import java.time.Instant

// AND-954: every Play & Earn install start is told to the backend (the click) and every finished
// one is reported, with one click id that the MMP link carries too.
@OptIn(ExperimentalCoroutinesApi::class)
internal class PaEInstallTrackerTest {

  private class FakeInstallsRepository : PaEInstallsRepository {
    val calls = mutableListOf<String>()
    val reports = mutableListOf<List<String?>>()
    var clickResult: Result<PaEInstallAnswer> = Result.success(PaEInstallAnswer(eligible = true))
    var reportResult: Result<Unit> = Result.success(Unit)
    var clickGate: CompletableDeferred<Unit>? = null

    override suspend fun click(packageName: String, clickId: String): Result<PaEInstallAnswer> {
      calls += "click $packageName $clickId"
      clickGate?.await()
      return clickResult
    }

    override suspend fun report(
      packageName: String,
      clickId: String,
      installer: String?,
      signature: String?,
    ): Result<Unit> {
      calls += "report $packageName $clickId"
      reports += listOf(packageName, clickId, installer, signature)
      return reportResult
    }
  }

  private class FakeInstalledGames : PaEInstalledGames {
    val installed = mutableMapOf<String, PaEInstallEvidence>()
    override fun isInstalled(packageName: String) = packageName in installed
    override fun evidence(packageName: String) = installed[packageName]
  }

  private val repository = FakeInstallsRepository()
  private val installedGames = FakeInstalledGames()
  private val dataStore = InMemoryPreferencesDataStore()
  private var nextId = 0
  private val pendingInstalls = PaEPendingInstalls(
    dataStore = dataStore,
    nowMillis = { 1_000_000L },
    newClickId = { "click-${++nextId}" },
  )
  private val facts = PaEInstallFacts(dataStore = dataStore, nowMillis = { 1_000_000L })
  private var trackerNow = 1_000_000L
  private val events = mutableListOf<String>()
  private var eventsFailure: Exception? = null
  private val installEvents = object : PaEInstallEvents {
    private fun tell(event: String) {
      eventsFailure?.let { throw it }
      events += event
    }

    override fun installStarted(packageName: String, entry: Entry) =
      tell("started $packageName $entry")

    override fun mmpClick(packageName: String, outcome: PaEMmpClickOutcome) =
      tell("mmp $packageName $outcome")

    override fun installRefused(packageName: String, reason: String) =
      tell("refused $packageName $reason")

    override fun installFinished(fact: PaEInstallFact) =
      tell("finished ${fact.packageName} ${fact.entry} ${fact.mmpClick}")
  }
  private val mmpClicks = mutableListOf<String>()
  private var mmpFailure: Exception? = null
  private var mmpOutcome = PaEMmpClickOutcome.OK
  private var wallet: String? = OWNER
  private var paeAvailable = true
  private var trackingAllowed = true
  private val paeGames = mutableSetOf("com.game")
  private var paeGameFailure: Exception? = null
  private val evidence = PaEInstallEvidence(installer = "com.aptoide.store", signature = "ab12")

  private fun tracker(
    scope: TestScope = TestScope(),
    mmpClick: suspend (String, String, Int?) -> PaEMmpClickOutcome =
      { packageName, clickId, position ->
        mmpFailure?.let { throw it }
        mmpClicks += listOfNotNull(packageName, clickId, position?.let { "at $it" })
          .joinToString(" ")
        mmpOutcome
      },
    deviceReport: PaEDeviceReport = PaEDeviceReport.None,
  ) = PaEInstallTracker(
    repository = repository,
    pendingInstalls = pendingInstalls,
    walletAddress = { wallet },
    isPaEAvailable = { paeAvailable },
    isTrackingAllowed = { trackingAllowed },
    isPaEGame = { packageName ->
      paeGameFailure?.let { throw it }
      packageName in paeGames
    },
    installedGames = installedGames,
    mmpClick = mmpClick,
    scope = scope,
    deviceReport = deviceReport,
    facts = facts,
    events = installEvents,
    nowMillis = { trackerNow },
  )

  // AND-954 (decided 2026-11-30): the user's "Play & Earn tracking" switch stops the calls.

  @Test
  fun `With tracking switched off an install start sends nothing`() = coScenario {
    m Given "a signed-in user who switched Play & Earn tracking off in Settings"
    trackingAllowed = false
    val tracker = tracker()

    m When "installs start from a Play & Earn view and from anywhere else"
    tracker.start("com.game", fromPaEView = true)
    tracker.start("com.game", fromPaEView = false)

    m Then "our backend heard nothing, and nothing waits to be reported"
    assertEquals(emptyList<String>(), repository.calls)
    assertEquals(emptyList<PaEPendingInstall>(), pendingInstalls.all())
  }

  @Test
  fun `With tracking switched off the MMP click still goes from a Play & Earn view`() =
    coScenario {
      m Given "a signed-in user who switched Play & Earn tracking off in Settings"
      trackingAllowed = false
      val tracker = tracker()

      m When "an install starts from a Play & Earn view's fifth card, and another from elsewhere"
      tracker.start("com.game", fromPaEView = true, position = 4)
      tracker.start("com.game", fromPaEView = false)

      m Then "one MMP click went for the view's install, with an id of its own and the position"
      assertEquals(1, mmpClicks.size)
      assertTrue(mmpClicks.single().startsWith("com.game "))
      assertTrue(mmpClicks.single().endsWith(" at 4"))
      assertTrue(mmpClicks.single().removePrefix("com.game ").removeSuffix(" at 4").isNotBlank())
      assertEquals(emptyList<String>(), repository.calls)
    }

  @Test
  fun `With tracking switched off a finished install is not reported`() = coScenario {
    m Given "an install whose click was recorded, finished, and tracking then switched off"
    val tracker = tracker()
    tracker.start("com.game", fromPaEView = true)
    installedGames.installed["com.game"] = evidence
    trackingAllowed = false

    m When "the reports go"
    tracker.reportPending()

    m Then "nothing was reported, and the install still waits"
    assertEquals(emptyList<List<String?>>(), repository.reports)
    assertEquals(listOf("click-1"), pendingInstalls.all().map { it.clickId })
  }

  @Test
  fun `Tracking switched back on, the waiting report goes`() = coScenario {
    m Given "a finished install that was not reported while tracking was off"
    val tracker = tracker()
    tracker.start("com.game", fromPaEView = true)
    installedGames.installed["com.game"] = evidence
    trackingAllowed = false
    tracker.reportPending()

    m When "the user switches tracking back on and the reports go again"
    trackingAllowed = true
    tracker().reportPending()

    m Then "the install is reported"
    assertEquals(listOf("click-1"), repository.reports.map { it[1] })
  }

  @Test
  fun `The device report goes before the click`() = coScenario {
    m Given "a signed-in user and a game that is not installed"
    val callsAtReport = mutableListOf<List<String>>()
    val tracker = tracker(deviceReport = { callsAtReport += repository.calls.toList() })

    m When "the install starts"
    tracker.start("com.game", fromPaEView = true)

    m Then "the report was asked for once, before any call, and the click followed"
    assertEquals(listOf(emptyList<String>()), callsAtReport)
    assertEquals(listOf("click com.game click-1"), repository.calls)
  }

  @Test
  fun `An install that sends no click sends no device report`() = coScenario {
    m Given "a game that is already on the phone"
    var reports = 0
    installedGames.installed["com.game"] = evidence
    val tracker = tracker(deviceReport = { reports++ })

    m When "its install is told"
    tracker.start("com.game", fromPaEView = true)

    m Then "no report was asked for"
    assertEquals(0, reports)
  }

  @Test
  fun `The MMP link and the backend click carry the same id`() = coScenario {
    m Given "a signed-in user and a game that is not installed"
    val tracker = tracker()

    m When "the install starts from a Play & Earn install view"
    tracker.start("com.game", fromPaEView = true)

    m Then "the backend click and the MMP click carry one id, which is saved as recorded"
    assertEquals(listOf("click com.game click-1"), repository.calls)
    assertEquals(listOf("com.game click-1"), mmpClicks)
    assertEquals(listOf(Click.RECORDED), pendingInstalls.all().map { it.click })
  }

  @Test
  fun `The MMP click carries the position of the card the install started on`() = coScenario {
    m Given "a signed-in user and a game that is not installed"
    val tracker = tracker()

    m When "the install starts from the third card of a Play & Earn list"
    tracker.start("com.game", fromPaEView = true, position = 2)

    m Then "the MMP click knows the position; the backend click is as before"
    assertEquals(listOf("com.game click-1 at 2"), mmpClicks)
    assertEquals(listOf("click com.game click-1"), repository.calls)
  }

  @Test
  fun `An Aptoide-MMP call that fails leaves the backend click alone`() = coScenario {
    m Given "the real MMP click sender, whose call to Aptoide-MMP throws"
    val sender = PaEMmpClickSender(
      urlSource = object : PaEMmpClickUrlSource {
        override suspend fun clickCampaign(packageName: String) =
          PaEMmpClickCampaign(id = "23", name = "Autumn launch")
      },
      clickClient = { throw IllegalArgumentException("bad url") },
      baseUrl = "https://aptoide-mmp.aptoide.com/api/v1/",
      oemId = { "oem-1" },
      guestUid = { null },
      advertisingId = { "gaid-1" },
    )
    val tracker = tracker(mmpClick = sender::sendNow)

    m When "the install starts from a Play & Earn install view"
    tracker.start("com.game", fromPaEView = true, position = 2)

    m Then "nothing escapes, and the backend click is recorded all the same"
    assertEquals(listOf("click com.game click-1"), repository.calls)
    assertEquals(listOf(Click.RECORDED), pendingInstalls.all().map { it.click })
  }

  @Test
  fun `An install from anywhere else sends the backend click only`() = coScenario {
    m Given "a signed-in user and a Play & Earn game that is not installed"
    val tracker = tracker()

    m When "its install starts from search or the plain game page"
    tracker.start("com.game", fromPaEView = false)

    m Then "the backend click is sent and no MMP click, as before for those screens"
    assertEquals(listOf("click com.game click-1"), repository.calls)
    assertEquals(emptyList<String>(), mmpClicks)
  }

  @Test
  fun `A game with no tracking link still sends the backend click`() = coScenario {
    m Given "a game whose campaign has no MMP link, with the real MMP click sender"
    val knocked = mutableListOf<String>()
    val sender = PaEMmpClickSender(
      urlSource = object : PaEMmpClickUrlSource {
        override suspend fun clickCampaign(packageName: String): PaEMmpClickCampaign? = null
      },
      clickClient = { url ->
        knocked += url
        PaEMmpClickOutcome.OK
      },
      baseUrl = "https://aptoide-mmp.aptoide.com/api/v1/",
      oemId = { "oem-1" },
      guestUid = { null },
      advertisingId = { "gaid-1" },
    )
    val tracker = tracker(mmpClick = sender::sendNow)

    m When "the install starts from a Play & Earn install view"
    tracker.start("com.other", fromPaEView = true)

    m Then "no MMP link is called, and the backend click is sent all the same"
    assertEquals(emptyList<String>(), knocked)
    assertEquals(listOf("click com.other click-1"), repository.calls)
  }

  @Test
  fun `A failing MMP click does not stop the backend click`() = coScenario {
    m Given "an MMP click that fails"
    mmpFailure = IllegalArgumentException("bad url")
    val tracker = tracker()

    m When "the install starts from a Play & Earn install view"
    tracker.start("com.game", fromPaEView = true)

    m Then "the backend click is sent and recorded"
    assertEquals(listOf("click com.game click-1"), repository.calls)
    assertEquals(listOf(Click.RECORDED), pendingInstalls.all().map { it.click })
  }

  @Test
  fun `A failing backend click does not stop the MMP click`() = coScenario {
    m Given "a backend that cannot be reached"
    repository.clickResult = Result.failure(IOException("offline"))
    val tracker = tracker()

    m When "the install starts from a Play & Earn install view"
    tracker.start("com.game", fromPaEView = true)

    m Then "the MMP click is sent, and the install stays pending with its click not sent"
    assertEquals(listOf("com.game click-1"), mmpClicks)
    assertEquals(
      listOf(PaEPendingInstall("com.game", "click-1", 1_000_000L, Click.NOT_SENT, OWNER)),
      pendingInstalls.all()
    )
  }

  @ParameterizedTest(name = "wallet \"{0}\"")
  @ValueSource(strings = ["", " "])
  fun `Nothing is sent for a signed-out user`(blank: String) = coScenario {
    m Given "no wallet: \"$blank\" and then none at all"
    val tracker = tracker()

    m When "an install starts each time"
    wallet = blank
    tracker.start("com.game", fromPaEView = true)
    wallet = null
    tracker.start("com.game", fromPaEView = true)

    m Then "no click is sent and nothing is pending"
    assertEquals(emptyList<String>(), repository.calls + mmpClicks)
    assertEquals(emptyList<PaEPendingInstall>(), pendingInstalls.all())
  }

  @Test
  fun `An update, migration or retry of an installed game sends nothing`() = coScenario {
    m Given "the game is already on the phone"
    installedGames.installed["com.game"] = evidence
    val tracker = tracker()

    m When "its install starts again, from a Play & Earn view and from the install manager"
    tracker.start("com.game", fromPaEView = true)
    tracker.start("com.game", fromPaEView = false)

    m Then "no click is sent and nothing is pending"
    assertEquals(emptyList<String>(), repository.calls + mmpClicks)
    assertEquals(emptyList<PaEPendingInstall>(), pendingInstalls.all())
  }

  @Test
  fun `A game that is not a Play & Earn game sends nothing`() = coScenario {
    m Given "a game outside Play & Earn"
    val tracker = tracker()

    m When "its install starts from search"
    tracker.start("com.not.pae", fromPaEView = false)

    m Then "no click is sent and nothing is pending"
    assertEquals(emptyList<String>(), repository.calls)
    assertEquals(emptyList<PaEPendingInstall>(), pendingInstalls.all())
  }

  @Test
  fun `The same start told twice sends one click`() = coScenario { scope ->
    m Given "a backend click still on its way"
    repository.clickGate = CompletableDeferred()
    val tracker = tracker()
    scope.launch { tracker.start("com.game", fromPaEView = true) }
    scope.runCurrent()

    m When "the install manager tells the same start, then the answer arrives"
    scope.launch { tracker.start("com.game", fromPaEView = false) }
    scope.runCurrent()
    repository.clickGate?.complete(Unit)
    scope.advanceUntilIdle()

    m Then "one backend click was sent"
    assertEquals(listOf("click com.game click-1"), repository.calls)
  }

  @Test
  fun `A finished install is reported with its evidence and forgotten`() = coScenario {
    m Given "a recorded click for a game that is now installed"
    val tracker = tracker()
    tracker.start("com.game", fromPaEView = true)
    installedGames.installed["com.game"] = evidence

    m When "the game's install finishes"
    tracker.reportPending("com.game")

    m Then "the report carries the click id, the installer and the signature, and is done"
    assertEquals(
      listOf(listOf("com.game", "click-1", "com.aptoide.store", "ab12")),
      repository.reports
    )
    assertEquals(emptyList<PaEPendingInstall>(), pendingInstalls.all())
  }

  @Test
  fun `A report without readable evidence is still sent`() = coScenario {
    m Given "a recorded click for an installed game whose installer and signature can't be read"
    val tracker = tracker()
    tracker.start("com.game", fromPaEView = true)
    installedGames.installed["com.game"] = PaEInstallEvidence(installer = null, signature = null)

    m When "the game's install finishes"
    tracker.reportPending("com.game")

    m Then "the report is sent without them"
    assertEquals(listOf(listOf<String?>("com.game", "click-1", null, null)), repository.reports)
  }

  @Test
  fun `A report that failed waits for the next start, whatever the phone installs`() = coScenario {
    m Given "a recorded click for an installed game, and a backend that fails the report"
    val tracker = tracker()
    tracker.start("com.game", fromPaEView = true)
    installedGames.installed["com.game"] = evidence
    repository.reportResult = Result.failure(IOException("offline"))
    tracker.reportPending("com.game")

    m When "the phone tells of the same game again and again"
    tracker.reportPending("com.game")
    tracker.reportPending("com.game")

    m Then "it was tried once, and is still kept for the next start"
    assertEquals(1, repository.reports.size)
    assertEquals(listOf("click-1"), pendingInstalls.all().map { it.clickId })
  }

  @Test
  fun `A click that could not be sent again waits for the next start too`() = coScenario {
    m Given "an installed game whose click never reached the backend"
    repository.clickResult = Result.failure(IOException("offline"))
    val tracker = tracker()
    tracker.start("com.game", fromPaEView = true)
    installedGames.installed["com.game"] = evidence
    tracker.reportPending("com.game")
    val clicksAfterFirstTry = repository.calls.count { it.startsWith("click") }

    m When "the phone tells of the same game again"
    tracker.reportPending("com.game")

    m Then "the click was not sent a third time"
    assertEquals(clicksAfterFirstTry, repository.calls.count { it.startsWith("click") })
    assertEquals(emptyList<List<String?>>(), repository.reports)
  }

  @Test
  fun `A report that fails is kept and sent at the next start`() = coScenario {
    m Given "a recorded click for an installed game, and a backend that fails the report once"
    val tracker = tracker()
    tracker.start("com.game", fromPaEView = true)
    installedGames.installed["com.game"] = evidence
    repository.reportResult = Result.failure(IOException("offline"))
    tracker.reportPending("com.game")
    val keptAfterFailure = pendingInstalls.all().map { it.clickId }

    m When "the app starts again with the backend back"
    repository.reportResult = Result.success(Unit)
    tracker().reportPending()

    m Then "it was kept after the failure, sent once more, and is now done"
    assertEquals(listOf("click-1"), keptAfterFailure)
    assertEquals(2, repository.reports.size)
    assertEquals(emptyList<PaEPendingInstall>(), pendingInstalls.all())
  }

  @Test
  fun `A click that failed is sent again before its report`() = coScenario {
    m Given "a click that never reached the backend, for a game now installed"
    repository.clickResult = Result.failure(IOException("offline"))
    tracker().start("com.game", fromPaEView = true)
    installedGames.installed["com.game"] = evidence
    repository.clickResult = Result.success(PaEInstallAnswer(eligible = true))

    m When "the app starts again"
    tracker().reportPending()

    m Then "the same click is sent again, then the report"
    assertEquals(
      listOf("click com.game click-1", "click com.game click-1", "report com.game click-1"),
      repository.calls
    )
    assertEquals(emptyList<PaEPendingInstall>(), pendingInstalls.all())
  }

  @Test
  fun `A click that fails again holds its report back`() = coScenario {
    m Given "a click that never reached the backend, for a game now installed"
    repository.clickResult = Result.failure(IOException("offline"))
    tracker().start("com.game", fromPaEView = true)
    installedGames.installed["com.game"] = evidence

    m When "the app starts again, still offline"
    tracker().reportPending()

    m Then "no report is sent, and the install waits for the next start"
    assertEquals(emptyList<List<String?>>(), repository.reports)
    assertEquals(listOf("click-1"), pendingInstalls.all().map { it.clickId })
  }

  @Test
  fun `A game that is not installed is never reported`() = coScenario {
    m Given "a recorded click for a game whose install has not finished, or was cancelled"
    val tracker = tracker()
    tracker.start("com.game", fromPaEView = true)

    m When "the app starts again"
    tracker.reportPending()

    m Then "no report is sent, and the install is still pending"
    assertEquals(emptyList<List<String?>>(), repository.reports)
    assertEquals(listOf("click-1"), pendingInstalls.all().map { it.clickId })
  }

  @Test
  fun `Another game finishing reports nothing for this one`() = coScenario {
    m Given "a recorded click for a game, now installed"
    val tracker = tracker()
    tracker.start("com.game", fromPaEView = true)
    installedGames.installed["com.game"] = evidence

    m When "another package is installed"
    tracker.reportPending("com.another")

    m Then "nothing is reported"
    assertEquals(emptyList<List<String?>>(), repository.reports)
  }

  @Test
  fun `The day's limit is told once, with its end, and the install is never reported`() =
    coScenario { scope ->
      m Given "a backend that answers the click with the day's install limit"
      val retryAt = Instant.parse("2026-11-28T00:00:00Z")
      repository.clickResult = Result.failure(
        PaERefusalException(PaERefusal(PaERefusalCode.INSTALL_LIMIT, retryAt))
      )
      val tracker = tracker()
      val told = mutableListOf<PaEInstallLimit>()
      scope.backgroundScope.launch(UnconfinedTestDispatcher(scope.testScheduler)) {
        tracker.installLimitReached.collect { told += it }
      }

      m When "the install starts from the view and the install manager, then finishes"
      tracker.start("com.game", fromPaEView = true)
      tracker.start("com.game", fromPaEView = false)
      installedGames.installed["com.game"] = evidence
      tracker.reportPending("com.game")

      m Then "the limit is told once with its end, one click went out and nothing is reported"
      assertEquals(listOf(PaEInstallLimit(retryAt)), told)
      assertEquals(listOf("click com.game click-1"), repository.calls)
      assertEquals(emptyList<PaEPendingInstall>(), pendingInstalls.all())
    }

  @Test
  fun `Other answers tell nothing`() = coScenario { scope ->
    m Given "someone listening for the limit"
    val tracker = tracker()
    val told = mutableListOf<PaEInstallLimit>()
    scope.backgroundScope.launch(UnconfinedTestDispatcher(scope.testScheduler)) {
      tracker.installLimitReached.collect { told += it }
    }

    m When "clicks are answered not eligible, restricted, unprocessable and unreachable"
    listOf(
      Result.success(PaEInstallAnswer(eligible = false)),
      Result.failure(PaERefusalException(PaERefusal(PaERefusalCode.ACCOUNT_RESTRICTED))),
      Result.failure(httpError(422)),
      Result.failure(httpError(503)),
      Result.failure(IOException("offline")),
    ).forEachIndexed { index, result ->
      repository.clickResult = result
      paeGames += "com.game$index"
      tracker.start("com.game$index", fromPaEView = false)
    }

    m Then "no limit is told; only the unreachable ones stay to be clicked again"
    assertEquals(emptyList<PaEInstallLimit>(), told)
    assertEquals(
      listOf(Click.RECORDED, Click.REFUSED, Click.REFUSED, Click.NOT_SENT, Click.NOT_SENT),
      pendingInstalls.all().map { it.click }
    )
  }

  @Test
  fun `A refused report is not tried again`() = coScenario {
    m Given "a recorded click for an installed game, and an account restricted since"
    val tracker = tracker()
    tracker.start("com.game", fromPaEView = true)
    installedGames.installed["com.game"] = evidence
    repository.reportResult =
      Result.failure(PaERefusalException(PaERefusal(PaERefusalCode.ACCOUNT_RESTRICTED)))

    m When "the game's install finishes"
    tracker.reportPending("com.game")

    m Then "the install is forgotten"
    assertEquals(emptyList<PaEPendingInstall>(), pendingInstalls.all())
  }

  @Test
  fun `A start told in the background runs off the caller`() = coScenario { scope ->
    m Given "a tracker working on its own scope"
    val tracker = tracker(scope)

    m When "an install start is told, then the background work runs"
    tracker.onInstallStarted("com.game")
    val sentBeforeRunning = repository.calls.toList()
    scope.advanceUntilIdle()

    m Then "nothing was sent while the caller went on; the click went out afterwards"
    assertEquals(emptyList<String>(), sentBeforeRunning)
    assertEquals(listOf("click com.game click-1"), repository.calls)
  }

  @Test
  fun `The installs finishing are reported as they come`() = coScenario { scope ->
    m Given "a recorded click and the stream of packages being installed"
    val tracker = tracker()
    tracker.start("com.game", fromPaEView = true)
    val installed = MutableSharedFlow<String>()
    scope.backgroundScope.launch(UnconfinedTestDispatcher(scope.testScheduler)) {
      tracker.initialize(installed)
    }

    m When "the game is installed"
    installedGames.installed["com.game"] = evidence
    installed.emit("com.game")
    scope.advanceUntilIdle()

    m Then "its report is sent"
    assertEquals(listOf("click-1"), repository.reports.map { it[1] })
  }

  @Test
  fun `Nothing is sent while Play & Earn is not available`() = coScenario {
    m Given "a signed-in user for whom Play & Earn is hidden (region, device or remote flag)"
    paeAvailable = false
    val tracker = tracker()

    m When "a Play & Earn game's install starts from the install manager and from a PaE view"
    tracker.start("com.game", fromPaEView = false)
    tracker.start("com.game", fromPaEView = true)

    m Then "no click of either kind is sent and nothing is pending"
    assertEquals(emptyList<String>(), repository.calls + mmpClicks)
    assertEquals(emptyList<PaEPendingInstall>(), pendingInstalls.all())
  }

  @Test
  fun `A report waits while Play & Earn is hidden and goes when it is back`() = coScenario {
    m Given "a recorded click for an installed game, and Play & Earn then hidden"
    val tracker = tracker()
    tracker.start("com.game", fromPaEView = true)
    installedGames.installed["com.game"] = evidence
    paeAvailable = false
    tracker.reportPending()
    val reportsWhileHidden = repository.reports.size
    val keptWhileHidden = pendingInstalls.all().map { it.clickId }

    m When "Play & Earn is available again at the next start"
    paeAvailable = true
    tracker.reportPending()

    m Then "nothing was reported while hidden, the install was kept, and it is reported now"
    assertEquals(0, reportsWhileHidden)
    assertEquals(listOf("click-1"), keptWhileHidden)
    assertEquals(listOf("click-1"), repository.reports.map { it[1] })
  }

  @Test
  fun `Another account's install is dropped, not reported`() = coScenario {
    m Given "a recorded click of one account for an installed game, kept on disk"
    tracker().start("com.game", fromPaEView = true)
    installedGames.installed["com.game"] = evidence

    m When "another wallet is the current one when the reports go"
    wallet = "0xOther"
    tracker().reportPending()

    m Then "nothing is reported or clicked again, and the install is gone"
    assertEquals(listOf("click com.game click-1"), repository.calls)
    assertEquals(emptyList<PaEPendingInstall>(), pendingInstalls.all())
  }

  @Test
  fun `Another account's failed click is not sent again`() = coScenario {
    m Given "a click of one account that never reached the backend, for an installed game"
    repository.clickResult = Result.failure(IOException("offline"))
    tracker().start("com.game", fromPaEView = true)
    installedGames.installed["com.game"] = evidence
    repository.clickResult = Result.success(PaEInstallAnswer(eligible = true))

    m When "another wallet is the current one when the reports go"
    wallet = "0xOther"
    tracker().reportPending()

    m Then "the click is not sent again for the other account, and the install is gone"
    assertEquals(listOf("click com.game click-1"), repository.calls)
    assertEquals(emptyList<PaEPendingInstall>(), pendingInstalls.all())
  }

  @Test
  fun `Starting up reports an install that finished while the app was closed`() = coScenario {
    m Given "a recorded click on disk for a game installed while the app was not running"
    tracker().start("com.game", fromPaEView = true)
    installedGames.installed["com.game"] = evidence

    m When "the app starts with no install happening"
    tracker().initialize(emptyFlow())

    m Then "the install is reported and done"
    assertEquals(listOf("click-1"), repository.reports.map { it[1] })
    assertEquals(emptyList<PaEPendingInstall>(), pendingInstalls.all())
  }

  @Test
  fun `A failing check in a start told in the background is contained`() = coScenario { scope ->
    m Given "a Play & Earn game list that cannot be read"
    paeGameFailure = IllegalStateException("database closed")
    val tracker = tracker(scope)

    m When "an install start is told by the install manager and the background work runs"
    tracker.onInstallStarted("com.game")
    scope.advanceUntilIdle()

    m Then "nothing is sent, nothing is pending and nothing was thrown"
    assertEquals(emptyList<String>(), repository.calls)
    assertEquals(emptyList<PaEPendingInstall>(), pendingInstalls.all())
  }

  @Test
  fun `A failing installed-games check in a start told in the background is contained`() =
    coScenario { scope ->
      m Given "a phone whose installed games cannot be read"
      val tracker = PaEInstallTracker(
        repository = repository,
        pendingInstalls = pendingInstalls,
        walletAddress = { wallet },
        isPaEAvailable = { true },
        isTrackingAllowed = { true },
        isPaEGame = { true },
        installedGames = object : PaEInstalledGames {
          override fun isInstalled(packageName: String): Boolean = error("package manager died")
          override fun evidence(packageName: String) = null
        },
        mmpClick = { _, _, _ ->
          mmpClicks += "sent"
          PaEMmpClickOutcome.OK
        },
        scope = scope,
        deviceReport = PaEDeviceReport.None,
        facts = facts,
        events = installEvents,
      )

      m When "an install start is told by a Play & Earn view and the background work runs"
      tracker.onPaEViewInstallStarted("com.game")
      scope.advanceUntilIdle()

      m Then "nothing is sent and nothing was thrown"
      assertEquals(emptyList<String>(), repository.calls + mmpClicks)
    }

  @Test
  fun `The two entry points differ for a game outside Play & Earn`() = coScenario { scope ->
    m Given "a package the campaigns do not list"
    val tracker = tracker(scope)

    m When "the install manager tells its start, then a Play & Earn view tells it"
    tracker.onInstallStarted("com.unlisted")
    scope.advanceUntilIdle()
    val afterInstallManager = repository.calls + mmpClicks
    tracker.onPaEViewInstallStarted("com.unlisted")
    scope.advanceUntilIdle()

    m Then "the install manager's start sends nothing; the view's sends both clicks, one id"
    assertEquals(emptyList<String>(), afterInstallManager)
    assertEquals(listOf("click com.unlisted click-1"), repository.calls)
    assertEquals(listOf("com.unlisted click-1"), mmpClicks)
  }

  @Test
  fun `The install is on disk before its click is answered`() = coScenario { scope ->
    m Given "a backend click that has not been answered yet"
    repository.clickGate = CompletableDeferred()
    val tracker = tracker()

    m When "the install starts"
    scope.launch { tracker.start("com.game", fromPaEView = false) }
    scope.runCurrent()

    m Then "the install is already on disk, its click not sent yet"
    assertEquals(listOf(Click.NOT_SENT), pendingInstalls.all().map { it.click })
    repository.clickGate?.complete(Unit)
  }

  @Test
  fun `An install finishing while its click is on its way is reported once, after it`() =
    coScenario { scope ->
      m Given "a backend click on its way, and the game already installed"
      repository.clickGate = CompletableDeferred()
      val tracker = tracker()
      scope.launch { tracker.start("com.game", fromPaEView = false) }
      scope.runCurrent()
      installedGames.installed["com.game"] = evidence

      m When "the install's finish is told, then the click's answer arrives"
      tracker.reportPending("com.game")
      val callsBeforeAnswer = repository.calls.toList()
      repository.clickGate?.complete(Unit)
      scope.advanceUntilIdle()

      m Then "no second click and no report before the answer; exactly one report after"
      assertEquals(listOf("click com.game click-1"), callsBeforeAnswer)
      assertEquals(
        listOf("click com.game click-1", "report com.game click-1"),
        repository.calls
      )
    }

  @Test
  fun `The limit met when a click is sent again tells nothing and drops the install`() =
    coScenario { scope ->
      m Given "a click that never reached the backend, for a game now installed"
      repository.clickResult = Result.failure(IOException("offline"))
      tracker().start("com.game", fromPaEView = true)
      installedGames.installed["com.game"] = evidence
      val tracker = tracker()
      val told = mutableListOf<PaEInstallLimit>()
      scope.backgroundScope.launch(UnconfinedTestDispatcher(scope.testScheduler)) {
        tracker.installLimitReached.collect { told += it }
      }

      m When "the app starts and the click sent again meets the day's limit"
      repository.clickResult = Result.failure(
        PaERefusalException(PaERefusal(PaERefusalCode.INSTALL_LIMIT, Instant.EPOCH))
      )
      tracker.reportPending()

      m Then "no limit is told, nothing is reported, and the install is gone"
      assertEquals(emptyList<PaEInstallLimit>(), told)
      assertEquals(emptyList<List<String?>>(), repository.reports)
      assertEquals(emptyList<PaEPendingInstall>(), pendingInstalls.all())
    }

  @Test
  fun `A second start after a recorded click sends no second click`() = coScenario {
    m Given "an install whose click is on record"
    val tracker = tracker()
    tracker.start("com.game", fromPaEView = false)

    m When "the same game's install starts again"
    tracker.start("com.game", fromPaEView = false)

    m Then "one click was sent"
    assertEquals(listOf("click com.game click-1"), repository.calls)
  }

  @Test
  fun `Nothing is reported for a signed-out user`() = coScenario {
    m Given "a recorded click for an installed game, and the user signed out since"
    tracker().start("com.game", fromPaEView = true)
    installedGames.installed["com.game"] = evidence
    wallet = null

    m When "the reports go"
    tracker().reportPending()

    m Then "nothing is sent and the install is kept"
    assertEquals(emptyList<List<String?>>(), repository.reports)
    assertEquals(listOf("click-1"), pendingInstalls.all().map { it.clickId })
  }

  // AND-1000: the analytics of where an install started and what became of its MMP click.

  @Test
  fun `An install told by its view and by the install manager starts once`() = coScenario {
    m Given "a signed-in user and a game that is not installed"
    val tracker = tracker()

    m When "the Play & Earn view and then the install manager tell the same install"
    tracker.start("com.game", fromPaEView = true)
    tracker.start("com.game", fromPaEView = false)

    m Then "it started once, from a Play & Earn view, and its MMP click was told"
    assertEquals(listOf("started com.game PAE_VIEW", "mmp com.game OK"), events)
    assertEquals(PaEMmpClickOutcome.OK, facts.get("com.game", OWNER)?.mmpClick)
  }

  @Test
  fun `An install from anywhere else starts with no MMP click`() = coScenario {
    m Given "a signed-in user and a Play & Earn game that is not installed"
    val tracker = tracker()

    m When "its install starts from search or the plain game page"
    tracker.start("com.game", fromPaEView = false)

    m Then "it started from another screen, and no MMP click is told or kept"
    assertEquals(listOf("started com.game OTHER"), events)
    assertEquals(Entry.OTHER, facts.get("com.game", OWNER)?.entry)
    assertEquals(null, facts.get("com.game", OWNER)?.mmpClick)
  }

  @Test
  fun `The install manager telling first still starts from the tapped Play and Earn view`() =
    coScenario {
      m Given "a tap on a Play & Earn install view, whose start has not run yet"
      val tracker = tracker()
      tracker.paeViewTapped("com.game")

      m When "the install manager's start runs first, and the view's after it"
      tracker.start("com.game", fromPaEView = false)
      tracker.start("com.game", fromPaEView = true)

      m Then "the install started once, from a Play & Earn view"
      assertEquals(listOf("started com.game PAE_VIEW", "mmp com.game OK"), events)
    }

  @Test
  fun `A tap is spent by the install it started`() = coScenario {
    m Given "an install from a Play & Earn view that finished and was reported"
    val tracker = tracker()
    tracker.paeViewTapped("com.game")
    tracker.start("com.game", fromPaEView = false)
    tracker.start("com.game", fromPaEView = true)
    installedGames.installed["com.game"] = evidence
    tracker.reportPending()
    events.clear()

    m When "the game is removed and installed again from search"
    installedGames.installed.remove("com.game")
    tracker.start("com.game", fromPaEView = false)

    m Then "the new install started from another screen"
    assertEquals(listOf("started com.game OTHER"), events)
  }

  @Test
  fun `A tap on a game that is already on the phone is not kept for a later install`() =
    coScenario {
      m Given "a tap on the Play & Earn view of a game that is already on the phone"
      installedGames.installed["com.game"] = evidence
      val tracker = tracker()
      tracker.paeViewTapped("com.game")
      tracker.start("com.game", fromPaEView = false)

      m When "the game is removed and installed again from search"
      installedGames.installed.remove("com.game")
      tracker.start("com.game", fromPaEView = false)

      m Then "that install started from another screen"
      assertEquals(listOf("started com.game OTHER"), events)
    }

  @Test
  fun `A tap whose install never started says nothing of a later install`() = coScenario {
    m Given "a tap on a Play & Earn view whose install never started, two minutes ago"
    val tracker = tracker()
    tracker.paeViewTapped("com.game")
    trackerNow += 120_000L

    m When "the game's install starts from search"
    tracker.start("com.game", fromPaEView = false)

    m Then "it started from another screen"
    assertEquals(listOf("started com.game OTHER"), events)
  }

  @Test
  fun `With tracking switched off a finished install is still told finished, once`() =
    coScenario {
      m Given "tracking switched off, and an install from a Play & Earn view"
      trackingAllowed = false
      val tracker = tracker()
      tracker.start("com.game", fromPaEView = true)
      events.clear()

      m When "the game is on the phone, and the app hears of it twice and starts again"
      installedGames.installed["com.game"] = evidence
      tracker.tellFinished("com.game")
      tracker.tellFinished("com.game")
      tracker().tellFinished()

      m Then "it is told finished once, and our backend heard nothing"
      assertEquals(listOf("finished com.game PAE_VIEW OK"), events)
      assertEquals(emptyList<String>(), repository.calls)
    }

  @Test
  fun `An install that is not on the phone is not told finished`() = coScenario {
    m Given "an install that started and is still downloading"
    val tracker = tracker()
    tracker.start("com.game", fromPaEView = false)
    events.clear()

    m When "the app starts again, and another game finishes installing"
    tracker.tellFinished()
    tracker.tellFinished("com.other")

    m Then "nothing is told"
    assertEquals(emptyList<String>(), events)
  }

  @ParameterizedTest(name = "{0}")
  @EnumSource(PaEMmpClickOutcome::class)
  fun `What became of the MMP click is told and kept`(outcome: PaEMmpClickOutcome) =
    coScenario {
      m Given "an MMP click that ends as given"
      mmpOutcome = outcome
      val tracker = tracker()

      m When "the install starts from a Play & Earn install view"
      tracker.start("com.game", fromPaEView = true)

      m Then "the outcome is told, and kept with the install"
      assertEquals(listOf("started com.game PAE_VIEW", "mmp com.game $outcome"), events)
      assertEquals(outcome, facts.get("com.game", OWNER)?.mmpClick)
    }

  @Test
  fun `With tracking switched off the start and the MMP click are still told`() = coScenario {
    m Given "a signed-in user who switched Play & Earn tracking off in Settings"
    trackingAllowed = false
    val tracker = tracker()

    m When "an install starts from a Play & Earn view"
    tracker.start("com.game", fromPaEView = true)

    m Then "both are told, as the install analytics always were, and our backend heard nothing"
    assertEquals(listOf("started com.game PAE_VIEW", "mmp com.game OK"), events)
    assertEquals(emptyList<String>(), repository.calls)
  }

  @Test
  fun `A click the backend refuses is told with its reason`() = coScenario {
    m Given "a backend that refuses the click for the day's install limit"
    repository.clickResult = Result.failure(
      PaERefusalException(PaERefusal(PaERefusalCode.INSTALL_LIMIT, Instant.EPOCH))
    )
    val tracker = tracker()

    m When "an install starts from anywhere"
    tracker.start("com.game", fromPaEView = false)

    m Then "the refusal is told, with the backend's code"
    assertEquals(listOf("started com.game OTHER", "refused com.game install_limit"), events)
  }

  @Test
  fun `A finished install is told once, however often it is reported`() = coScenario {
    m Given "an install from a Play & Earn view, on the phone, whose report fails"
    tracker().start("com.game", fromPaEView = true)
    installedGames.installed["com.game"] = evidence
    repository.reportResult = Result.failure(IOException("offline"))
    tracker().reportPending()
    events.clear()

    m When "the report goes again at the next app start, and succeeds"
    repository.reportResult = Result.success(Unit)
    tracker().reportPending()

    m Then "it was reported twice, and told finished only the first time"
    assertEquals(2, repository.reports.size)
    assertEquals(emptyList<String>(), events)
  }

  @Test
  fun `A finished install tells where it started and what became of its click`() = coScenario {
    m Given "an install from a Play & Earn view whose MMP click failed for the network"
    mmpOutcome = PaEMmpClickOutcome.NETWORK_ERROR
    val tracker = tracker()
    tracker.start("com.game", fromPaEView = true)
    events.clear()

    m When "the game is on the phone and the reports go"
    installedGames.installed["com.game"] = evidence
    tracker.reportPending()

    m Then "it is told finished, with both"
    assertEquals(listOf("finished com.game PAE_VIEW NETWORK_ERROR"), events)
  }

  @Test
  fun `A game already on the phone tells nothing`() = coScenario {
    m Given "the game is already on the phone"
    installedGames.installed["com.game"] = evidence
    val tracker = tracker()

    m When "its install is told, from a Play & Earn view and from the install manager"
    tracker.start("com.game", fromPaEView = true)
    tracker.start("com.game", fromPaEView = false)

    m Then "nothing is told or kept: it is not an install this app started"
    assertEquals(emptyList<String>(), events)
    assertEquals(null, facts.get("com.game", OWNER))
  }

  @Test
  fun `Analytics that fail stop neither click nor report`() = coScenario {
    m Given "analytics that throw"
    eventsFailure = IllegalStateException("analytics down")
    val tracker = tracker()

    m When "an install starts from a Play & Earn view, finishes, and the reports go"
    tracker.start("com.game", fromPaEView = true)
    installedGames.installed["com.game"] = evidence
    tracker.reportPending()

    m Then "the backend click, the MMP click and the report all went"
    assertEquals(
      listOf("click com.game click-1", "report com.game click-1"),
      repository.calls
    )
    assertEquals(listOf("com.game click-1"), mmpClicks)
  }

  private fun httpError(code: Int) = HttpException(
    Response.error<Any>(code, "{}".toResponseBody("application/json".toMediaType()))
  )

  private companion object {
    const val OWNER = "0xWallet"
  }
}
