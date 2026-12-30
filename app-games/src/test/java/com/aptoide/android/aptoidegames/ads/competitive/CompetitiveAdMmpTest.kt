package com.aptoide.android.aptoidegames.ads.competitive

import cm.aptoide.pt.feature_apps.data.randomApp
import cm.aptoide.pt.feature_campaigns.AptoideMMPCampaign
import cm.aptoide.pt.feature_campaigns.MMPLinkerCampaign
import cm.aptoide.pt.test.gherkin.coScenario
import com.aptoide.android.aptoidegames.installer.reportInstallStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

/** What the card tells the campaign of the game, together with what its install tells it. */
@OptIn(ExperimentalCoroutinesApi::class)
internal class CompetitiveAdMmpTest {

  private val campaign = RecordingCampaign()
  private val rule = rule()
  private val app = randomApp.copy(packageName = BLOCKAMO)
  private val mmp = CompetitiveAdMmp { campaign }
  private val onSearch = CompetitiveAd(rule, CompetitiveTrigger.Search("Block Blast!"), app)
  private val onPage = CompetitiveAd(rule, CompetitiveTrigger.Page(BLOCK_BLAST), app)

  private val shown = mapOf(
    "utm_source" to "aptoide",
    "utm_medium" to "competitive",
    "utm_campaign" to "blockamo-vs-block-blast",
  )
  private val fromSearch = shown + mapOf("utm_content" to "search", "utm_term" to "Block Blast!")
  private val fromPage = shown + mapOf("utm_content" to "appview", "utm_term" to BLOCK_BLAST)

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

  @Test
  fun `A card that is seen and touched tells one impression and one click`() = coScenario {
    m Given "a card on a search and one on a page"
    val cards = listOf(onSearch, onPage)

    m When "each is seen and touched"
    cards.forEach {
      mmp.shown(it)
      mmp.touched(it)
    }

    m Then "the campaign is told where it was, and what was searched for or seen"
    assertEquals(
      listOf(
        "impression" to shown,
        "click" to fromSearch,
        "impression" to shown,
        "click" to fromPage,
      ),
      campaign.told,
    )
  }

  @Test
  fun `An install from the search card is one click and one download`() = coScenario {
    m Given "the install flow, which tells the click of what starts outside a page"
    val flow = { campaign.reportInstallStart(onSearch.utmInfo, onAppView = false) }

    m When "the button of the card is touched"
    mmp.installStarted(onSearch)
    flow()

    m Then "the card adds no second click"
    assertEquals(listOf("click" to fromSearch, "download" to fromSearch), campaign.told)
  }

  @Test
  fun `An install from the card of a page is one click and one download`() = coScenario {
    m Given "the install flow, which takes what starts on a page as already clicked"
    val flow = { campaign.reportInstallStart(onPage.utmInfo, onAppView = true) }

    m When "the button of the card is touched"
    mmp.installStarted(onPage)
    flow()

    m Then "the card tells the click, as the page opened was the competitor's"
    assertEquals(listOf("click" to fromPage, "download" to fromPage), campaign.told)
  }

  @Test
  fun `A game that came with no campaign is told to nobody`() = coScenario {
    m Given "a card of a game with no tracking links"
    val nobody = CompetitiveAdMmp { null }

    m When "it is seen, touched and installed from"
    nobody.shown(onPage)
    nobody.touched(onPage)
    nobody.installStarted(onPage)

    m Then "nothing is told and nothing fails"
    assertEquals(emptyList<Pair<String, Map<String, String>>>(), campaign.told)
  }
}
