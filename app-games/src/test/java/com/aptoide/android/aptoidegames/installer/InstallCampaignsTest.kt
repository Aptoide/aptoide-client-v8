package com.aptoide.android.aptoidegames.installer

import cm.aptoide.pt.feature_apps.data.App
import cm.aptoide.pt.feature_apps.data.randomApp
import cm.aptoide.pt.feature_apps.domain.AppOrigin
import cm.aptoide.pt.feature_campaigns.AptoideMMPCampaign
import cm.aptoide.pt.feature_campaigns.Campaign
import cm.aptoide.pt.feature_campaigns.CampaignImpl
import cm.aptoide.pt.feature_campaigns.CampaignRepository
import cm.aptoide.pt.feature_campaigns.CampaignTuple
import cm.aptoide.pt.feature_campaigns.MMPLinkerCampaign
import cm.aptoide.pt.feature_campaigns.UTMInfo
import cm.aptoide.pt.test.gherkin.coScenario
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import timber.log.Timber
import java.io.IOException

/**
 * AS a publisher who runs a campaign for a game,
 * I WANT an install started where the new services name the game without its campaign
 * (inside an article, on a promo card) to be reported to it,
 * FOR those installs to count as the ones started from a row do (APT-359).
 */
@ExperimentalCoroutinesApi
internal class InstallCampaignsTest {

  @BeforeEach
  fun setUp() {
    Dispatchers.setMain(UnconfinedTestDispatcher())
    AptoideMMPCampaign.init("oem-1")
    MMPLinkerCampaign.init("oem-1")
  }

  @AfterEach
  fun tearDown() {
    Dispatchers.resetMain()
  }

  // No network: a campaign made here knocks on nothing
  private val nowhere = object : CampaignRepository {
    override suspend fun knock(url: String) = Unit
  }

  private fun campaign(address: String) = CampaignImpl(
    impressions = emptyList(),
    clicks = listOf(CampaignTuple(name = "aptoide-mmp", url = "$address/click")),
    downloads = listOf(CampaignTuple(name = "aptoide-mmp", url = "$address/download")),
    repository = nowhere,
  )

  // What an article of the new services says of its app: a name, no campaign, no files
  private val articleApp = randomApp.copy(
    appId = 0,
    origin = AppOrigin.DEVICE_API,
    hasMeta = false,
    campaigns = null,
  )

  private val utm = UTMInfo(utmSource = "aptoide", shouldSendClickEvents = true)

  private class Reports {
    val made = mutableListOf<Triple<Campaign, UTMInfo, Boolean>>()
    val report: (Campaign, UTMInfo, Boolean) -> Unit = { campaign, utm, onAppView ->
      made += Triple(campaign, utm, onAppView)
    }
  }

  private class Details(private val read: suspend (App) -> App) {
    val asked = mutableListOf<String>()
    val of: suspend (App) -> App = { app ->
      asked += app.packageName
      read(app)
    }
  }

  private fun installCampaigns(scope: CoroutineScope, details: Details, reports: Reports) =
    InstallCampaigns(detailOf = details.of, scope = scope, report = reports.report)

  @Test
  fun `An install started from an article is reported to the campaign of the app's detail`() =
    coScenario { scope ->
      m Given "a tracked game named by an article, whose detail carries its campaign"
      val ofDetail = campaign("https://detail.example")
      val details = Details { it.copy(hasMeta = true, campaigns = ofDetail) }
      val reports = Reports()
      val campaigns = installCampaigns(scope, details, reports)

      m When "its install starts in the article"
      campaigns.onInstallStarted(articleApp, utm, onAppView = false)
      scope.advanceUntilIdle()

      m Then "the detail is read once"
      assertEquals(listOf(articleApp.packageName), details.asked)
      m And "one report is made, to the campaign of the detail, as from outside the app page"
      assertEquals(1, reports.made.size)
      val (campaign, utmSent, onAppView) = reports.made.single()
      assertSame(ofDetail, campaign)
      assertEquals(utm, utmSent)
      assertEquals(false, onAppView)
    }

  @Test
  fun `The install does not wait for the detail`() = coScenario { scope ->
    m Given "a game named by an article, on a scope that runs nothing by itself"
    val waiting = TestScope(StandardTestDispatcher(scope.testScheduler))
    val details = Details { it.copy(hasMeta = true, campaigns = campaign("https://d.example")) }
    val reports = Reports()
    val campaigns = installCampaigns(waiting, details, reports)

    m When "its install starts"
    campaigns.onInstallStarted(articleApp, utm, onAppView = false)

    m Then "the call returns before anything is read"
    assertTrue(details.asked.isEmpty())
    m And "the report is made once the read is done"
    waiting.advanceUntilIdle()
    assertEquals(1, reports.made.size)
  }

  @Test
  fun `An untracked game named by an article reports nothing`() = coScenario { scope ->
    m Given "a game named by an article, whose detail has no campaign"
    val details = Details { it.copy(hasMeta = true, campaigns = null) }
    val reports = Reports()
    val campaigns = installCampaigns(scope, details, reports)

    m When "its install starts"
    campaigns.onInstallStarted(articleApp, utm, onAppView = false)
    scope.advanceUntilIdle()

    m Then "the detail is read once and nothing is reported"
    assertEquals(1, details.asked.size)
    assertTrue(reports.made.isEmpty())
  }

  @Test
  fun `A detail that cannot be read reports nothing and breaks nothing`() =
    coScenario { scope ->
      m Given "a game named by an article, whose detail fails to load"
      val details = Details { throw IOException("offline") }
      val reports = Reports()
      val campaigns = installCampaigns(scope, details, reports)

      m When "its install starts"
      campaigns.onInstallStarted(articleApp, utm, onAppView = false)
      scope.advanceUntilIdle()

      m Then "nothing is reported"
      assertTrue(reports.made.isEmpty())
    }

  @Test
  fun `A read cut short is not taken for a failed one`() = coScenario { scope ->
    m Given "a game named by an article, whose detail never answers"
    val logged = mutableListOf<String>()
    val tree = object : Timber.Tree() {
      override fun log(priority: Int, tag: String?, message: String, t: Throwable?) {
        logged += message
      }
    }
    Timber.plant(tree)
    try {
      val reading = TestScope(StandardTestDispatcher(scope.testScheduler))
      val details = Details { awaitCancellation() }
      val reports = Reports()
      val campaigns = installCampaigns(reading, details, reports)
      campaigns.onInstallStarted(articleApp, utm, onAppView = false)
      reading.advanceUntilIdle()

      m When "the work is cancelled"
      reading.cancel()
      scope.advanceUntilIdle()

      m Then "nothing is reported, and nothing is logged as a failure"
      assertEquals(1, details.asked.size)
      assertTrue(reports.made.isEmpty())
      assertTrue(logged.isEmpty(), logged.toString())
    } finally {
      Timber.uproot(tree)
    }
  }

  @Test
  fun `An app with a campaign of its own reports to it, and its detail is not read`() =
    coScenario { scope ->
      m Given "an app of a row, with the campaign it came with"
      val own = campaign("https://row.example")
      val rowApp = articleApp.copy(campaigns = own)
      val details = Details { it.copy(campaigns = campaign("https://detail.example")) }
      val reports = Reports()
      val campaigns = installCampaigns(scope, details, reports)

      m When "its install starts"
      campaigns.onInstallStarted(rowApp, utm, onAppView = false)
      scope.advanceUntilIdle()

      m Then "one report is made, to its own campaign"
      assertSame(own, reports.made.single().first)
      m And "no detail is read"
      assertTrue(details.asked.isEmpty())
    }

  @Test
  fun `An app page keeps reporting as one`() = coScenario { scope ->
    m Given "an app with a campaign, shown on its page"
    val own = campaign("https://page.example")
    val pageApp = articleApp.copy(hasMeta = true, campaigns = own)
    val reports = Reports()
    val campaigns = installCampaigns(scope, Details { it }, reports)

    m When "its install starts there"
    campaigns.onInstallStarted(pageApp, utm, onAppView = true)

    m Then "the report says it came from the app page"
    assertEquals(true, reports.made.single().third)
  }

  @Test
  fun `An app of the old services with no campaign reports nothing and reads nothing`() =
    coScenario { scope ->
      m Given "an app of the old services that came with no campaign"
      val v7App = articleApp.copy(origin = AppOrigin.V7)
      val details = Details { it.copy(campaigns = campaign("https://detail.example")) }
      val reports = Reports()
      val campaigns = installCampaigns(scope, details, reports)

      m When "its install starts"
      campaigns.onInstallStarted(v7App, utm, onAppView = false)
      scope.advanceUntilIdle()

      m Then "nothing is read and nothing is reported"
      assertTrue(details.asked.isEmpty())
      assertTrue(reports.made.isEmpty())
    }

  @Test
  fun `A detail of the new services with no campaign is not read again`() =
    coScenario { scope ->
      m Given "the detail of an untracked app of the new services, as its page shows it"
      val detail = articleApp.copy(hasMeta = true, campaigns = null)
      val details = Details { it.copy(campaigns = campaign("https://detail.example")) }
      val reports = Reports()
      val campaigns = installCampaigns(scope, details, reports)

      m When "its install starts"
      campaigns.onInstallStarted(detail, utm, onAppView = true)
      scope.advanceUntilIdle()

      m Then "nothing is read and nothing is reported"
      assertTrue(details.asked.isEmpty())
      assertTrue(reports.made.isEmpty())
    }

  @Test
  fun `A build that makes no calls for the apps of the new services reads no detail`() =
    coScenario { scope ->
      m Given "the Play build, and a game named by an article"
      val details = Details { it.copy(hasMeta = true, campaigns = campaign("https://d.example")) }
      val reports = Reports()
      val campaigns = InstallCampaigns(
        detailOf = details.of,
        scope = scope,
        report = reports.report,
        readsDetails = false,
      )

      m When "its install starts"
      campaigns.onInstallStarted(articleApp, utm, onAppView = false)
      scope.advanceUntilIdle()

      m Then "nothing is read and nothing is reported"
      assertTrue(details.asked.isEmpty())
      assertTrue(reports.made.isEmpty())
    }

  @Test
  fun `A report from outside the app page is a click and a download`() = coScenario {
    m Given "a campaign"
    val campaign = RecordingCampaign()

    m When "an install is reported to it from outside the app page"
    campaign.reportInstallStart(utm, onAppView = false)

    m Then "a click and a download go to Aptoide-MMP, and a download to the linker"
    assertEquals(
      listOf("click:aptoide-mmp", "download:aptoide-mmp", "download:mmp-linker"),
      campaign.sent,
    )
  }

  @Test
  fun `A report from the app page is a download alone`() = coScenario {
    m Given "a campaign"
    val campaign = RecordingCampaign()

    m When "an install is reported to it from the app page"
    campaign.reportInstallStart(utm, onAppView = true)

    m Then "no click is sent: the tap that opened the page was the click"
    assertEquals(listOf("download:aptoide-mmp", "download:mmp-linker"), campaign.sent)
  }

  private class RecordingCampaign : Campaign {
    val sent = mutableListOf<String>()
    override val adListId: String? = null
    override val campaignId: String? = null
    override var deepLinkUtms: Map<String, String> = emptyMap()

    override suspend fun sendImpressionEvent(
      type: String,
      toReplace: Map<String, String>,
      toAppend: Map<String, String>,
    ) {
      sent += "impression:$type"
    }

    override suspend fun sendClickEvent(
      type: String,
      toReplace: Map<String, String>,
      toAppend: Map<String, String>,
    ) {
      sent += "click:$type"
    }

    override suspend fun sendDownloadEvent(
      type: String,
      toReplace: Map<String, String>,
      toAppend: Map<String, String>,
    ) {
      sent += "download:$type"
    }

    override fun extractParameter(parameter: String, type: String): String? = null
  }
}
