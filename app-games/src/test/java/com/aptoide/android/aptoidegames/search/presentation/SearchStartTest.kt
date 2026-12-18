package com.aptoide.android.aptoidegames.search.presentation

import androidx.compose.ui.unit.dp
import cm.aptoide.pt.feature_apps.data.App
import cm.aptoide.pt.feature_apps.data.randomApp
import cm.aptoide.pt.feature_campaigns.UTMInfo
import cm.aptoide.pt.feature_categories.domain.Category
import cm.aptoide.pt.test.gherkin.scenario
import com.aptoide.android.aptoidegames.analytics.AnalyticsSender
import com.aptoide.android.aptoidegames.analytics.GenericAnalytics
import com.aptoide.android.aptoidegames.analytics.dto.AnalyticsUIContext
import com.aptoide.android.aptoidegames.analytics.dto.SearchMeta
import com.aptoide.android.aptoidegames.analytics.presentation.withSearchMeta
import com.aptoide.android.aptoidegames.experiments.declaredExperiments
import com.aptoide.android.aptoidegames.feature_apps.analytics.BundleAnalytics
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

// The search start screen with apps: which popular apps it shows and in how many columns,
// which genres it offers, and what a tap on a popular app reports and opens.
internal class SearchStartTest {

  private fun apps(count: Int): List<App> =
    List(count) { randomApp.copy(packageName = "app.$it", name = "App $it") }

  private val stale = SearchMeta(
    insertedKeyword = "rob",
    searchKeyword = "roblox",
    searchType = "recent",
  )

  @Test
  fun `The experiment is declared with today's terms as control and the apps as the other arm`() =
    scenario {
      m Given "the experiments this build can run"
      m When "the search start one is looked up"
      val experiment = declaredExperiments.single { it.key == "search_start" }

      m Then "it has two arms and today's terms are the control"
      assertEquals(listOf("terms", SEARCH_START_APPS), experiment.arms)
      assertEquals("terms", experiment.control)
      assertEquals("exp_search_start", experiment.configKey)
    }

  @Test
  fun `Only the apps arm shows apps, and an arm this build does not know is the control`() =
    scenario {
      m Given "the arms a slot can be handed"
      val arms = listOf("apps", "terms", "carousel", "")

      m When "each is asked whether it shows apps"
      val shows = arms.map(::showsApps)

      m Then "only the apps arm does"
      assertEquals(listOf(true, false, false, false), shows)
    }

  @Test
  fun `Four apps a row when each of four cells is wide enough`() = scenario {
    m Given "a 360 dp phone, whose list is 328 dp wide between its margins"
    val width = 328.dp

    m When "the columns are worked out"
    val columns = popularColumns(width)

    m Then "four cells of 76 dp fit with the gaps between them"
    assertEquals(4, columns)
  }

  @Test
  fun `Three apps a row when four cells would be too narrow`() = scenario {
    m Given "a list 320 dp wide, where four cells would be 74 dp each"
    val width = 320.dp

    m When "the columns are worked out"
    val columns = popularColumns(width)

    m Then "the row takes three"
    assertEquals(3, columns)
  }

  @Test
  fun `A button label wider than a cell of four takes the grid to three`() = scenario {
    m Given "a 360 dp phone and an install button 94 dp wide, as 'Installieren' is"
    val width = 328.dp

    m When "the columns are worked out for that button"
    val columns = popularColumns(width, minCellWidth = 94.dp)

    m Then "the row takes three, whose cells are wide enough for the whole label"
    assertEquals(3, columns)
  }

  @Test
  fun `A label narrower than the narrowest cell asks for nothing narrower`() = scenario {
    m Given "a list 320 dp wide and a button only 40 dp wide"
    val width = 320.dp

    m When "the columns are worked out for that button"
    val columns = popularColumns(width, minCellWidth = 40.dp)

    m Then "cells are still at least 76 dp, so the row takes three"
    assertEquals(3, columns)
  }

  @Test
  fun `The grid shows at most eight apps`() = scenario {
    m Given "twelve popular apps"
    val popular = apps(12)

    m When "they are laid out four a row"
    val rows = popularRows(popular, columns = 4)

    m Then "the first eight are shown, in their order"
    assertEquals(popular.take(8), rows.flatten())
  }

  @Test
  fun `Eight apps make two rows of four, five make a row of four and one of one`() = scenario {
    m Given "eight popular apps, and five"
    val eight = apps(8)
    val five = apps(5)

    m When "each is laid out four a row"
    val eightRows = popularRows(eight, columns = 4)
    val fiveRows = popularRows(five, columns = 4)

    m Then "the rows are as long as the apps fill them"
    assertEquals(listOf(4, 4), eightRows.map { it.size })
    assertEquals(listOf(4, 1), fiveRows.map { it.size })
  }

  @Test
  fun `With three apps a row the popular apps are still two rows`() = scenario {
    m Given "eight popular apps and a screen that takes three a row"
    val eight = apps(8)

    m When "they are cut into rows"
    val rows = popularRows(eight, columns = 3)

    m Then "there are two rows of three: the first six, in their order"
    assertEquals(listOf(3, 3), rows.map { it.size })
    assertEquals(eight.take(6), rows.flatten())
  }

  @Test
  fun `A popular app's place counts along the rows`() = scenario {
    m Given "grids of four and of three apps a row"
    m When "the place of the first app, and of the third app of the second row, is asked"
    val places = listOf(
      popularCellIndex(row = 0, column = 0, columns = 4),
      popularCellIndex(row = 1, column = 2, columns = 4),
      popularCellIndex(row = 1, column = 2, columns = 3),
    )

    m Then "they are the first, the seventh and the sixth of the list"
    assertEquals(listOf(0, 6, 5), places)
  }

  @Test
  fun `A genre's page keeps no search the screen adds on the way`() = scenario {
    m Given "the route of the page of the third genre to browse"
    val route = browseCategoryRoute(Category(id = 7, name = "action", title = "Action"), 2)

    m When "the screen adds the term searched before coming back"
    val opened = route.withSearchMeta(stale)

    m Then "the route names the genre's place, and says there was no search"
    assertTrue("itemPosition=2" in opened)
    assertEquals(route, opened)
    m And "what it carries for the search is read as none"
    assertNull(SearchMeta.fromString(opened.substringAfter("searchMeta=").substringBefore('&')))
  }

  @Test
  fun `No popular apps make no rows`() = scenario {
    m Given "no popular apps"
    val none = emptyList<App>()

    m When "they are laid out"
    val rows = popularRows(none, columns = 4)

    m Then "there is no row"
    assertTrue(rows.isEmpty())
  }

  @Test
  fun `At most eight genres are offered, in the service's order`() = scenario {
    m Given "eleven genres"
    val genres = List(11) { Category(id = it.toLong(), name = "genre-$it", title = "Genre $it") }

    m When "the genres to browse are picked"
    val offered = browseCategories(genres)

    m Then "the first eight are offered"
    assertEquals(genres.take(8), offered)
  }

  @Test
  fun `A popular app reports its place and no search, and keeps the rest`() = scenario {
    m Given "the screen's context, holding the term searched before coming back"
    val context = AnalyticsUIContext.Empty.copy(
      currentScreen = "Search",
      searchMeta = stale,
      bundleMeta = POPULAR_APPS_META,
      experiment = "search_start:apps",
    )

    m When "the third popular app's context is made"
    val forApp = context.forPopularApp(2)

    m Then "it has the app's place and no search"
    assertEquals(2, forApp.itemPosition)
    assertNull(forApp.searchMeta)
    m And "the placement, the screen and the arm are kept"
    assertEquals(POPULAR_APPS_META, forApp.bundleMeta)
    assertEquals("Search", forApp.currentScreen)
    assertEquals("search_start:apps", forApp.experiment)
  }

  @Test
  fun `The UTM of the popular apps carries no search term`() = scenario {
    m Given "the screen's UTM, with the term searched before coming back"
    val utm = UTMInfo(utmSource = "aptoide", utmContent = "search", utmTerm = "roblox")

    m When "the term is taken out"
    val popular = utm.withoutSearchTerm()

    m Then "everything else is kept"
    assertEquals(UTMInfo(utmSource = "aptoide", utmContent = "search"), popular)
  }

  @Test
  fun `A popular app's page keeps no search the screen adds on the way`() = scenario {
    m Given "the route of the page of the second popular app"
    val route = popularAppRoute(randomApp.copy(packageName = "com.roblox"), 1)

    m When "the screen adds the term searched before coming back"
    val opened = route.withSearchMeta(stale)

    m Then "the route names the app's place, and says there was no search"
    assertTrue("itemPosition=1" in opened)
    assertEquals(route, opened)
    m And "what it carries for the search is read as none"
    assertNull(SearchMeta.fromString(opened.substringAfter("searchMeta=").substringBefore('&')))
  }

  @Test
  fun `A tap on a popular app sends only the promo click, at its place and with no search`() =
    scenario {
      m Given "a screen holding the term searched before coming back"
      val events = mutableListOf<Pair<String, Map<String, Any?>?>>()
      val analytics = BundleAnalytics(
        GenericAnalytics(
          object : AnalyticsSender {
            override fun logEvent(name: String, params: Map<String, Any?>?) {
              events += name to params
            }
          }
        )
      )
      val context = AnalyticsUIContext.Empty.copy(
        currentScreen = "Search",
        searchMeta = stale,
        bundleMeta = POPULAR_APPS_META,
      )
      val opened = mutableListOf<String>()
      val app = randomApp.copy(packageName = "com.roblox", campaigns = null)

      m When "the fourth popular app is tapped"
      openPopularApp(
        app = app,
        index = 3,
        analyticsContext = context,
        bundleAnalytics = analytics,
        navigate = { opened += it },
      )

      m Then "one event is sent, the promo click, at the app's place under the placement"
      assertEquals(listOf("app_promo_clicked"), events.map { it.first })
      val params = events.single().second.orEmpty()
      assertEquals(3, params["item_position"])
      assertEquals("search-popular", params["section_id"])
      m And "it carries no search"
      assertFalse("search_keyword" in params)
      m And "the app's page is opened at its place, with no search"
      assertEquals(listOf(popularAppRoute(app, 3)), opened)
    }
}
