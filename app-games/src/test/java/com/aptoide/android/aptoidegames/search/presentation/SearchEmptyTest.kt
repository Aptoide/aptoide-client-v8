package com.aptoide.android.aptoidegames.search.presentation

import cm.aptoide.pt.feature_apps.data.App
import cm.aptoide.pt.feature_apps.data.randomApp
import cm.aptoide.pt.feature_apps.presentation.AppsListUiState
import cm.aptoide.pt.feature_campaigns.CampaignImpl
import cm.aptoide.pt.feature_campaigns.CampaignRepository
import cm.aptoide.pt.test.gherkin.scenario
import com.aptoide.android.aptoidegames.analytics.AnalyticsSender
import com.aptoide.android.aptoidegames.analytics.GenericAnalytics
import com.aptoide.android.aptoidegames.analytics.dto.AnalyticsUIContext
import com.aptoide.android.aptoidegames.analytics.dto.BundleMeta
import com.aptoide.android.aptoidegames.analytics.dto.SearchMeta
import com.aptoide.android.aptoidegames.analytics.presentation.withItemPosition
import com.aptoide.android.aptoidegames.appview.buildAppViewRoute
import com.aptoide.android.aptoidegames.experiments.declaredExperiments
import com.aptoide.android.aptoidegames.feature_apps.analytics.BundleAnalytics
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

// The screen of a search that found nothing, in the arm with apps: which arm shows it, what it
// draws for each state of the Trending apps, and what a tap on an app or an install from it
// reports, which must be what today's row of Trending apps reports.
internal class SearchEmptyTest {

  private val campaign = CampaignImpl(
    impressions = emptyList(),
    clicks = emptyList(),
    downloads = emptyList(),
    campaignId = "campaign-42",
    repository = object : CampaignRepository {
      override suspend fun knock(url: String) = Unit
    },
  )

  private val searched =
    SearchMeta(insertedKeyword = "gta 5", searchKeyword = "gta 5", searchType = "manual")

  // The screen's own placement, as searchScreen() sets it around everything it draws
  private val screenMeta = BundleMeta(tag = "search", bundleSource = "MANUAL")

  private fun apps(count: Int): List<App> =
    List(count) { randomApp.copy(packageName = "app.$it", name = "App $it") }

  @Test
  fun `The experiment is declared with today's message as control and the apps as the other arm`() =
    scenario {
      m Given "the experiments this build can run"
      m When "the search empty one is looked up"
      val experiment = declaredExperiments.firstOrNull { it.key == "search_empty" }

      m Then "it has two arms and today's message is the control"
      assertEquals(listOf("message", SEARCH_EMPTY_APPS), experiment?.arms)
      assertEquals("message", experiment?.control)
      assertEquals("exp_search_empty", experiment?.configKey)
    }

  @Test
  fun `Only the apps arm shows apps, and an arm this build does not know is the control`() =
    scenario {
      m Given "the arms a slot can be handed"
      val arms = listOf("apps", "message", "carousel", "")

      m When "each is asked whether it shows apps"
      val shows = arms.map(::showsEmptyApps)

      m Then "only the apps arm does"
      assertEquals(listOf(true, false, false, false), shows)
    }

  @Test
  fun `While the Trending apps load, the arm draws its list with the space kept for them`() =
    scenario {
      m Given "the Trending apps on their way"
      val trending = AppsListUiState.Loading

      m When "what the arm draws is decided"
      val shown = searchEmptyShown(trending)

      m Then "it is its list, loading"
      assertEquals(SearchEmptyShown.Loading, shown)
    }

  @Test
  fun `Before the Trending row is known, the arm draws its list with the space kept for them`() =
    scenario {
      m Given "no Trending row yet: it is known a moment after the screen is drawn"
      val trending: AppsListUiState? = null

      m When "what the arm draws is decided"
      val shown = searchEmptyShown(trending)

      m Then "it is its list, loading, and not today's screen for a frame"
      assertEquals(SearchEmptyShown.Loading, shown)
    }

  @Test
  fun `With Trending apps, the arm draws all of them in its list, in their order`() = scenario {
    m Given "twelve Trending apps"
    val twelve = apps(12)
    val trending = AppsListUiState.Idle(apps = twelve)

    m When "what the arm draws is decided"
    val shown = searchEmptyShown(trending)

    m Then "it is the list with all twelve, in the order they came"
    assertEquals(SearchEmptyShown.Apps(twelve), shown)
  }

  @Test
  fun `With no Trending app to show, the arm draws today's screen`() = scenario {
    m Given "the Trending apps empty, failed, without a connection, or read as no app"
    val states = listOf(
      AppsListUiState.Empty,
      AppsListUiState.Error,
      AppsListUiState.NoConnection,
      AppsListUiState.Idle(apps = emptyList()),
    )

    m When "what the arm draws is decided for each"
    val shown = states.map(::searchEmptyShown)

    m Then "it is today's screen for every one"
    assertEquals(List(4) { SearchEmptyShown.TodaysScreen }, shown)
  }

  @Test
  fun `A Trending app reports its place and keeps the screen's search and placement`() =
    scenario {
      m Given "the screen's context after a search that found nothing, in the apps arm"
      val context = AnalyticsUIContext.Empty.copy(
        currentScreen = "Search",
        searchMeta = searched,
        bundleMeta = screenMeta,
        experiment = "search_empty:apps",
      )

      m When "the third app's context is made"
      val forApp = context.forTrendingApp(2)

      m Then "it has the app's place"
      assertEquals(2, forApp.itemPosition)
      m And "the search, the placement, the screen and the arm are kept"
      assertEquals(searched, forApp.searchMeta)
      assertEquals(screenMeta, forApp.bundleMeta)
      assertEquals("Search", forApp.currentScreen)
      assertEquals("search_empty:apps", forApp.experiment)
    }

  @Test
  fun `A Trending app's page opens as today's row opens it, with its place and campaign`() =
    scenario {
      m Given "the fourth Trending app, which comes with a campaign"
      val app = randomApp.copy(packageName = "com.trending", campaigns = campaign)

      m When "the route of its page is made"
      val route = trendingAppRoute(app, 3)

      m Then "it is the route today's row of Trending apps opens"
      assertEquals(
        buildAppViewRoute(appSource = app, utmCampaign = "campaign-42").withItemPosition(3),
        route,
      )
      m And "it names the app's place and its campaign"
      assertTrue("itemPosition=3" in route)
      assertTrue("utm_campaign=campaign-42" in route)
    }

  @Test
  fun `An install from a line carries the app's campaign, as one from its page would`() =
    scenario {
      m Given "a Trending app with a campaign and one without"
      val withCampaign = randomApp.copy(campaigns = campaign)
      val without = randomApp.copy(campaigns = null)

      m When "the UTM campaign of each line is asked for"
      val campaigns = listOf(withCampaign, without).map(::trendingAppUtmCampaign)

      m Then "it is the app's campaign, and none for the app without one"
      assertEquals("campaign-42", campaigns[0])
      assertNull(campaigns[1])
    }

  @Test
  fun `A tap on a Trending app sends today's campaign click and promo click, then opens it`() =
    scenario {
      m Given "the screen of a search that found nothing, with its Trending apps"
      val happened = mutableListOf<String>()
      val events = mutableListOf<Pair<String, Map<String, Any?>?>>()
      val analytics = BundleAnalytics(
        GenericAnalytics(
          object : AnalyticsSender {
            override fun logEvent(name: String, params: Map<String, Any?>?) {
              events += name to params
              happened += name
            }
          }
        )
      )
      val context = AnalyticsUIContext.Empty.copy(
        currentScreen = "Search",
        searchMeta = searched,
        bundleMeta = screenMeta,
      )
      val app = randomApp.copy(packageName = "com.trending", campaigns = campaign)

      m When "the second app is tapped"
      openTrendingApp(
        app = app,
        index = 1,
        analyticsContext = context,
        bundleAnalytics = analytics,
        reportCampaignClick = { happened += "campaign_click" },
        navigate = { happened += "open:$it" },
      )

      m Then "the campaign click, the promo click and the page come in today's order"
      assertEquals(
        listOf("campaign_click", "app_promo_clicked", "open:${trendingAppRoute(app, 1)}"),
        happened,
      )
      m And "the promo click names the app's place, the screen's placement and its search"
      val params = events.single().second.orEmpty()
      assertEquals(1, params["item_position"])
      assertEquals("search", params["section_id"])
      assertEquals("gta 5", params["search_keyword"])
      assertEquals("manual", params["search_type"])
    }

  @Test
  fun `An install handed over to a Trending app's page opens it and reports no tap`() =
    scenario {
      m Given "the screen of a search that found nothing, with its Trending apps"
      val happened = mutableListOf<String>()
      val app = randomApp.copy(packageName = "com.trending", campaigns = campaign)

      m When "the install of the second app is handed over to its page"
      openTrendingAppForInstall(app = app, index = 1, navigate = { happened += "open:$it" })

      m Then "the page a tap on the line opens is opened, and nothing else happens"
      assertEquals(listOf("open:${trendingAppRoute(app, 1)}"), happened)
    }
}
