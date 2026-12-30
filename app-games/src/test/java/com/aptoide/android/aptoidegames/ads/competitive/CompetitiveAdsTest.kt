package com.aptoide.android.aptoidegames.ads.competitive

import cm.aptoide.pt.feature_apps.data.App
import cm.aptoide.pt.feature_apps.data.randomApp
import cm.aptoide.pt.feature_apps.domain.AppOrigin
import cm.aptoide.pt.feature_campaigns.AptoideMMPCampaign
import cm.aptoide.pt.test.gherkin.coScenario
import com.aptoide.android.aptoidegames.ads.competitive.data.CompetitiveAdsApi
import com.aptoide.android.aptoidegames.ads.competitive.data.CompetitiveAdsRepository
import com.aptoide.android.aptoidegames.ads.competitive.data.CompetitiveAdsState
import com.aptoide.android.aptoidegames.ads.competitive.data.CompetitiveEventsBody
import com.aptoide.android.aptoidegames.ads.competitive.data.InMemoryCompetitiveAdsStore
import com.aptoide.android.aptoidegames.ads.native_ads.RecordingAnalytics
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.setMain
import okhttp3.ResponseBody
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import retrofit2.Response

@OptIn(ExperimentalCoroutinesApi::class)
internal class CompetitiveAdsTest {

  private val harness = CompetitiveAdsHarness()
  private val search = harness.search
  private val blockamo = harness.blockamo
  private val recorded = harness.recorded
  private val store = harness.store
  private val lookups = harness.lookups
  private val campaign = harness.campaign

  @BeforeEach
  fun setUp() {
    Dispatchers.setMain(UnconfinedTestDispatcher())
    AptoideMMPCampaign.init("oem-1")
  }

  @AfterEach
  fun tearDown() {
    Dispatchers.resetMain()
  }

  private suspend fun TestScope.ads(
    document: String? = harness.document(),
    findApp: suspend (String) -> App = { blockamo },
  ) = harness.ads(this, document, findApp)

  private suspend fun counted() = harness.counted()

  @Test
  fun `With no rules nobody is in the test and nothing is looked up`() = coScenario { scope ->
    m Given "a phone that has no document yet"
    val ads = scope.ads(document = null)

    m When "a search is made"
    val inTest = ads.isInTest(search)

    m Then "it shows what it shows today, at no cost"
    assertFalse(inTest)
    assertEquals(0, harness.idReads)
    assertEquals(emptyList<String>(), lookups)
  }

  @Test
  fun `A rule puts the screen in the test, and only the card looks for the game`() =
    coScenario { scope ->
      m Given "the rule of the contract"
      val ads = scope.ads()

      m When "a search is asked whether it is in the test, and then for its card"
      val inTest = ads.isInTest(search)
      val before = lookups.toList()
      val ad = ads.cardFor(search)

      m Then "the control never waits for the catalogue"
      assertTrue(inTest)
      assertEquals(emptyList<String>(), before)
      assertEquals(listOf(BLOCKAMO), lookups)
      assertEquals(blockamo, ad?.app)
      assertEquals(search, ad?.trigger)

      m And "a rule for everyone needs no id"
      assertEquals(0, harness.idReads)
    }

  @Test
  fun `A share of the phones is told by the installation`() = coScenario { scope ->
    m Given "a rule for half of the phones"
    val ads = scope.ads(harness.document(share = 50))

    m When "a search is made"
    ads.isInTest(search)

    m Then "the id is read"
    assertEquals(1, harness.idReads)
  }

  @Test
  fun `A game the catalogue does not have, or not in two seconds, gives no card`() =
    coScenario { scope ->
      m Given "a catalogue that fails and one that takes its time"
      val failing = scope.ads(findApp = { throw IOException() })
      val failed = failing.cardFor(search)
      val slow = scope.ads(findApp = {
        delay(60_000)
        blockamo
      })

      m When "the second is asked"
      val started = scope.currentTime
      val late = slow.cardFor(search)

      m Then "there is no card in either, and nobody waits longer"
      assertNull(failed)
      assertNull(late)
      assertEquals(2_000, scope.currentTime - started)
    }

  @Test
  fun `A game shown as often as it may gives today's ad, still in the test`() =
    coScenario { scope ->
      m Given "a rule that may show twice a day"
      val ads = scope.ads()

      m When "the card is shown twice"
      repeat(2) {
        ads.shown(checkNotNull(ads.cardFor(search)))
        scope.runCurrent()
      }

      m Then "the third time there is none, and the user is still counted"
      assertNull(ads.cardFor(search))
      assertTrue(ads.isInTest(search))
    }

  @Test
  fun `What the card does is counted for live ops and reported to the store`() =
    coScenario { scope ->
      m Given "a card on a search"
      val ads = scope.ads()
      val ad = checkNotNull(ads.cardFor(search))

      m When "it is shown, touched and installed from"
      ads.shown(ad)
      ads.touched(ad)
      ads.installStarted(ad)
      scope.runCurrent()
      val beforeItEnds = counted()
      harness.installed.complete(true)
      scope.runCurrent()

      m Then "each is counted, the end of the install when it comes"
      val started =
        listOf("search impression 1", "search click 2", "search install_started 1")
      assertEquals(started, beforeItEnds)
      assertEquals(started + "search install_completed 1", counted())
      assertEquals(
        listOf(
          "comp_ad_search_impression",
          "comp_ad_search_click",
          "comp_ad_search_click",
          "comp_ad_search_install",
        ),
        recorded.names(),
      )

      m And "the campaign of the game hears of it, but for what the install flow tells it"
      assertEquals(listOf("impression", "click"), campaign.told.map { it.first })
    }

  @Test
  fun `One install is counted once, however often its button is touched`() = coScenario { scope ->
    m Given "a card whose install was started, called off and started again"
    val ads = scope.ads()
    val ad = checkNotNull(ads.cardFor(search))
    ads.installStarted(ad)
    ads.installStarted(ad)
    scope.runCurrent()

    m When "the game is installed"
    harness.installed.complete(true)
    scope.runCurrent()

    m Then "it is one install"
    assertTrue("search install_completed 1" in counted(), counted().toString())
  }

  @Test
  fun `An install that is called off or fails is not counted as one that ended`() =
    coScenario { scope ->
      m Given "an install that started"
      val ads = scope.ads()
      ads.installStarted(checkNotNull(ads.cardFor(search)))

      m When "it ends with no game installed"
      harness.installed.complete(false)
      scope.runCurrent()

      m Then "only its start is counted"
      assertEquals(listOf("search click 1", "search install_started 1"), counted())
    }

  @Test
  fun `A disk that fails costs the card and not the screen`() = coScenario { scope ->
    m Given "a card, and then a disk that fails"
    val ads = scope.ads()
    val ad = checkNotNull(ads.cardFor(search))
    store.isBroken = true

    m When "a screen is decided and the card seen, touched and installed from"
    val inTest = ads.isInTest(search)
    val card = ads.cardFor(search)
    ads.shown(ad)
    ads.touched(ad)
    ads.installStarted(ad)
    scope.runCurrent()

    m Then "it shows today's ad, and nothing is thrown"
    assertFalse(inTest)
    assertNull(card)
  }

  @Test
  fun `The game is read where it brings its campaign, if its page can be opened`() = coScenario {
    m Given "a game as the old service and as the new ones have it"
    val old = blockamo.copy(origin = AppOrigin.V7)
    val new = blockamo.copy(origin = AppOrigin.DEVICE_API)
    val details = mutableListOf<App>()
    val detail: suspend () -> App = { new.also(details::add) }

    m When "pages read the new services, then the old one, then an old one without the game"
    val onNew = promotedApp(page = { new }, detail = detail)
    val readTwice = details.isNotEmpty()
    val onOld = promotedApp(page = { old }, detail = detail)
    val missing = runCatching { promotedApp(page = { throw IOException() }, detail = detail) }

    m Then "it is the new one, read once, and none when touching the card would open an error"
    assertEquals(new, onNew)
    assertFalse(readTwice)
    assertEquals(new, onOld)
    assertTrue(missing.isFailure)
  }
}
