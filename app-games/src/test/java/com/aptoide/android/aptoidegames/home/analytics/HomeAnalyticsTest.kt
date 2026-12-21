package com.aptoide.android.aptoidegames.home.analytics

import cm.aptoide.pt.test.gherkin.scenario
import com.aptoide.android.aptoidegames.analytics.AnalyticsSender
import com.aptoide.android.aptoidegames.analytics.GenericAnalytics
import com.aptoide.android.aptoidegames.analytics.dto.AnalyticsUIContext
import com.aptoide.android.aptoidegames.analytics.dto.BundleMeta
import com.aptoide.android.aptoidegames.home.TOP_CHARTS_META
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

// What the Top Charts arm with a podium tells Firebase about its chips and its line.
internal class HomeAnalyticsTest {

  private class Sent : AnalyticsSender {
    val events = mutableListOf<Pair<String, Map<String, Any?>?>>()
    override fun logEvent(name: String, params: Map<String, Any?>?) {
      events += name to params
    }
  }

  private val firebase = Sent()
  private val analytics = HomeAnalytics(GenericAnalytics(firebase))

  private val onTopCharts = AnalyticsUIContext.Empty.copy(
    currentScreen = "Home",
    homeTab = "TopCharts",
    bundleMeta = TOP_CHARTS_META,
    experiment = "top_charts:podium",
  )

  @Test
  fun `A chip picked is told with its name, its place and the arm`() = scenario {
    m Given "a user in the podium arm on Top Charts"
    m When "the third chip, Action, is picked"
    analytics.sendTopChartsFilterClick(
      filter = "action",
      position = 2,
      analyticsContext = onTopCharts,
    )

    m Then "Firebase gets one event with the chip, its place, the placement and the arm"
    val (name, params) = firebase.events.single()
    assertEquals("top_charts_filter_clicked", name)
    assertEquals("action", params?.get("category"))
    assertEquals(2, params?.get("item_position"))
    assertEquals("top-charts", params?.get("section_id"))
    assertEquals("Home", params?.get("context"))
    assertEquals("top_charts:podium", params?.get("experiment"))
  }

  @Test
  fun `The chip of a genre named with its half is told by its slug, as before`() = scenario {
    m Given "a user on Top Charts with the chips of the new services' genres"
    m When "the chip of the games' action is picked, then the one of the whole chart"
    analytics.sendTopChartsFilterClick("games/action", 1, onTopCharts)
    analytics.sendTopChartsFilterClick("all", 0, onTopCharts)

    m Then "the genre is told by its slug and the whole chart as it was"
    assertEquals(listOf("action", "all"), firebase.events.map { it.second?.get("category") })
  }

  @Test
  fun `Bringing the installed apps back and leaving them out again are told apart`() = scenario {
    m Given "a chart with nine apps that are already on the phone"
    m When "the user asks to see them, then to hide them"
    analytics.sendTopChartsInstalledToggle(shown = true, count = 9, analyticsContext = onTopCharts)
    analytics.sendTopChartsInstalledToggle(shown = false, count = 9, analyticsContext = onTopCharts)

    m Then "Firebase gets a show and a hide, each with the count and the arm"
    assertEquals(
      listOf("top_charts_installed_toggled", "top_charts_installed_toggled"),
      firebase.events.map { it.first }
    )
    assertEquals(listOf("show", "hide"), firebase.events.map { it.second?.get("action") })
    assertTrue(firebase.events.all { it.second?.get("count") == 9 })
    assertTrue(firebase.events.all { it.second?.get("experiment") == "top_charts:podium" })
  }

  @Test
  fun `A genre chip chosen is told with its genre, the genre's row, its place and the arm`() =
    scenario {
      m Given "a user in the selector arm on the home, with the Action genre showing"
      val onHome = AnalyticsUIContext.Empty.copy(
        currentScreen = "Home",
        homeTab = "ForYou",
        bundleMeta = BundleMeta(tag = "apps-group-action-games", bundleSource = "MANUAL"),
        experiment = "home_genres:selector",
      )

      m When "the fourth chip, RPG, is chosen"
      analytics.sendGenreChipClick(
        genre = "rpg",
        row = BundleMeta(tag = "apps-group-rpg-games", bundleSource = "MANUAL"),
        position = 3,
        analyticsContext = onHome,
      )

      m Then "Firebase gets one event with the genre, the RPG row as the section and the arm"
      val (name, params) = firebase.events.single()
      assertEquals("genre_chip_clicked", name)
      assertEquals("rpg", params?.get("genre"))
      assertEquals("apps-group-rpg-games", params?.get("section_id"))
      assertEquals("MANUAL", params?.get("section_type"))
      assertEquals(3, params?.get("item_position"))
      assertEquals("Home", params?.get("context"))
      assertEquals("home_genres:selector", params?.get("experiment"))
    }

  @Test
  fun `The names of the events fit what Firebase takes`() = scenario {
    m Given "every event sent once"
    analytics.sendTopChartsFilterClick("action", 0, onTopCharts)
    analytics.sendTopChartsInstalledToggle(true, 1, onTopCharts)
    analytics.sendGenreChipClick("action", TOP_CHARTS_META, 0, onTopCharts)

    m When "their names and parameter names are measured"
    val names = firebase.events.map { it.first }
    val keys = firebase.events.flatMap { it.second.orEmpty().keys }

    m Then "none is longer than 40 characters"
    assertTrue(names.all { it.length <= 40 })
    assertTrue(keys.all { it.length <= 40 })
  }
}
