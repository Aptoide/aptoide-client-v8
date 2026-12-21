package com.aptoide.android.aptoidegames.home

import cm.aptoide.pt.feature_apps.data.App
import cm.aptoide.pt.feature_apps.data.randomApp
import cm.aptoide.pt.feature_categories.domain.Category
import cm.aptoide.pt.test.gherkin.scenario
import com.aptoide.android.aptoidegames.analytics.dto.AnalyticsUIContext
import com.aptoide.android.aptoidegames.experiments.declaredExperiments
import com.aptoide.android.aptoidegames.feature_rtb.presentation.isRTB
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

// The Top Charts arm with a podium: which apps it shows and in what place, what its chips
// ask for, and what a download from it reports.
internal class TopChartsPodiumTest {

  private fun chart(vararg packages: String): List<App> =
    packages.map { randomApp.copy(packageName = it) }

  private fun genre(name: String, title: String) = Category(id = 1, name = name, title = title)

  private val all = ChartFilter(id = ALL_FILTER, category = null)
  private val action = ChartFilter(id = "action", category = "action", title = "Action")

  @Test
  fun `The experiment is declared with today's list as control and the podium as the other arm`() =
    scenario {
      m Given "the experiments this build can run"
      m When "the Top Charts one is looked up"
      val experiment = declaredExperiments.single { it.key == "top_charts" }

      m Then "it has two arms and today's list is the control"
      assertEquals(listOf("list", PODIUM), experiment.arms)
      assertEquals("list", experiment.control)
      assertEquals("exp_top_charts", experiment.configKey)
    }

  @Test
  fun `Apps on the phone are left out and counted`() = scenario {
    m Given "a chart of five apps, the first and the fourth on the phone"
    val apps = chart("a", "b", "c", "d", "e")

    m When "the chart to show is worked out"
    val shown = apps.visibleChart(installed = setOf("a", "d"), showInstalled = false)

    m Then "the three others are shown and two are counted as hidden"
    assertEquals(listOf("b", "c", "e"), (shown.podium + shown.rows).map { it.app.packageName })
    assertEquals(2, shown.installedCount)
    assertTrue(shown.hiding)
  }

  @Test
  fun `Ranks are counted over the apps shown`() = scenario {
    m Given "a chart of five apps, the first on the phone"
    val apps = chart("a", "b", "c", "d", "e")

    m When "the chart to show is worked out"
    val shown = apps.visibleChart(installed = setOf("a"), showInstalled = false)

    m Then "the second app of the chart is first, and the ranks run on without a gap"
    assertEquals(
      listOf(1 to "b", 2 to "c", 3 to "d"),
      shown.podium.map { it.rank to it.app.packageName }
    )
    assertEquals(listOf(4 to "e"), shown.rows.map { it.rank to it.app.packageName })
  }

  @Test
  fun `Shown again, every app is back in the chart's own order and the count stays`() = scenario {
    m Given "a chart of four apps, the first on the phone, and a user who asked to see them"
    val apps = chart("a", "b", "c", "d")

    m When "the chart to show is worked out"
    val shown = apps.visibleChart(installed = setOf("a"), showInstalled = true)

    m Then "all four are shown as the chart ranks them, and the line still counts one"
    assertEquals(
      listOf(1 to "a", 2 to "b", 3 to "c", 4 to "d"),
      (shown.podium + shown.rows).map { it.rank to it.app.packageName }
    )
    assertEquals(1, shown.installedCount)
    assertFalse(shown.hiding)
  }

  @Test
  fun `The first three shown are the podium, drawn second, first, third`() = scenario {
    m Given "a chart of four apps"
    val shown = chart("a", "b", "c", "d")
      .visibleChart(installed = emptySet(), showInstalled = false)

    m When "the podium is laid out"
    val drawn = shown.podium.inPodiumOrder()

    m Then "the first is in the middle, the second before it and the third after"
    assertEquals(listOf("b", "a", "c"), drawn.map { it.app.packageName })
    assertEquals(listOf(2, 1, 3), drawn.map { it.rank })
    assertEquals(listOf("d"), shown.rows.map { it.app.packageName })
  }

  @Test
  fun `Fewer than three shown draws no podium`() = scenario {
    m Given "a chart of four apps, two of them on the phone"
    val apps = chart("a", "b", "c", "d")

    m When "the chart to show is worked out"
    val shown = apps.visibleChart(installed = setOf("a", "b"), showInstalled = false)

    m Then "the two left are plain rows, ranked first and second"
    assertTrue(shown.podium.isEmpty())
    assertEquals(listOf(1 to "c", 2 to "d"), shown.rows.map { it.rank to it.app.packageName })
  }

  @Test
  fun `A screen the podium does not fit draws plain rows`() = scenario {
    m Given "a chart of four apps on a screen with very large text"
    val apps = chart("a", "b", "c", "d")

    m When "the chart to show is worked out"
    val shown = apps.visibleChart(
      installed = emptySet(),
      showInstalled = false,
      podiumFits = podiumFits(fontScale = 1.5f)
    )

    m Then "there is no podium and every app is a row"
    assertTrue(shown.podium.isEmpty())
    assertEquals(listOf(1, 2, 3, 4), shown.rows.map { it.rank })
    assertTrue(podiumFits(fontScale = 1.0f))
    assertTrue(podiumFits(fontScale = 1.3f))
  }

  @Test
  fun `Nothing on the phone hides nothing`() = scenario {
    m Given "a chart with no app that is on the phone"
    val apps = chart("a", "b", "c")

    m When "the chart to show is worked out"
    val shown = apps.visibleChart(installed = setOf("z"), showInstalled = false)

    m Then "nothing is counted, so there is no line to draw"
    assertEquals(0, shown.installedCount)
    assertFalse(shown.hiding)
    assertEquals(3, shown.podium.size)
  }

  @Test
  fun `Everything on the phone leaves an empty chart and its count`() = scenario {
    m Given "a chart of two apps, both on the phone"
    val apps = chart("a", "b")

    m When "the chart to show is worked out"
    val shown = apps.visibleChart(installed = setOf("a", "b"), showInstalled = false)

    m Then "no app is shown and the line counts two, so the user can ask for them"
    assertTrue(shown.podium.isEmpty())
    assertTrue(shown.rows.isEmpty())
    assertEquals(2, shown.installedCount)
    assertTrue(shown.hiding)
  }

  @Test
  fun `An app the chart lists twice is ranked twice`() = scenario {
    m Given "a chart that lists the same app twice"
    val apps = chart("a", "b", "a", "c")

    m When "the chart to show is worked out"
    val shown = apps.visibleChart(installed = emptySet(), showInstalled = false)

    m Then "both are shown, each with its rank"
    assertEquals(listOf(1, 2, 3, 4), (shown.podium + shown.rows).map { it.rank })
  }

  @Test
  fun `An installed app the chart lists twice is counted once`() = scenario {
    m Given "a chart that lists the same app twice, with that app on the phone"
    val apps = chart("a", "b", "a", "c")

    m When "the chart to show is worked out"
    val shown = apps.visibleChart(installed = setOf("a"), showInstalled = false)

    m Then "the line speaks of one app, and neither of its two entries is shown"
    assertEquals(1, shown.installedCount)
    assertEquals(listOf("b", "c"), (shown.podium + shown.rows).map { it.app.packageName })
  }

  @Test
  fun `All asks for the tab's sort, a genre for its category`() = scenario {
    m Given "the chip for the whole chart and the chip of a genre, on a tab sorted by downloads"
    m When "what each asks for is worked out"
    val whole = all.request(sort = "pdownloads")
    val ofGenre = action.request(sort = "pdownloads")

    m Then "the whole chart is the tab's sort and the genre is its category"
    assertEquals(ChartRequest.Sorted("pdownloads"), whole)
    assertEquals(ChartRequest.Category("action"), ofGenre)
  }

  @Test
  fun `Genres become chips after All, in the order of the list`() = scenario {
    m Given "two genres as the categories screen lists them"
    val genres = listOf(genre("action", "Action"), genre("puzzle", "Puzzle"))

    m When "the chips are built"
    val chips = genreFilters(genres)

    m Then "All is first and each genre follows, with the server's title"
    assertEquals(listOf(ALL_FILTER, "action", "puzzle"), chips.map { it.id })
    assertEquals(listOf(null, "action", "puzzle"), chips.map { it.category })
    assertEquals(listOf(null, "Action", "Puzzle"), chips.map { it.title })
  }

  @Test
  fun `No genres leaves All alone`() = scenario {
    m Given "no genre, as before they are read or when reading them failed"
    m When "the chips are built"
    val chips = genreFilters(emptyList())

    m Then "the whole chart is the only choice"
    assertEquals(listOf(ALL_FILTER), chips.map { it.id })
    assertNull(chips.single().category)
  }

  @Test
  fun `A picked chip that is gone falls back to All`() = scenario {
    m Given "chips for All and Action, and a user who had picked Puzzle"
    val chips = listOf(all, action)

    m When "the chip to show as picked is worked out"
    val picked = chips.selected(picked = "puzzle")
    val none = chips.selected(picked = null)
    val kept = chips.selected(picked = "action")

    m Then "it is All, as when nothing was picked, and a chip that is there is kept"
    assertEquals(all, picked)
    assertEquals(all, none)
    assertEquals(action, kept)
  }

  @Test
  fun `All reports the Top Charts placement`() = scenario {
    m Given "the chip for the whole chart"
    m When "the placement it reports is asked"
    val placement = all.placement()

    m Then "it is the one the tab has for everyone"
    assertEquals(TOP_CHARTS_META, placement)
  }

  @Test
  fun `A chip reports itself after the placement, as a section of the app`() = scenario {
    m Given "the chip of a genre"
    m When "the placement it reports is asked"
    val placement = action.placement()

    m Then "it starts as Top Charts does and ends with the genre"
    assertEquals("top-charts-action", placement.tag)
    assertEquals(TOP_CHARTS_META.bundleSource, placement.bundleSource)
  }

  @Test
  fun `The chip of a genre named with its half reports its slug, as before`() = scenario {
    m Given "the chips of genres named by the half of the catalog and the slug"
    val chips = genreFilters(listOf(genre("games/action", "Action"), genre("games/sports", "S")))

    m When "the placement each reports is asked"
    val tags = chips.drop(1).map { it.placement().tag }

    m Then "it ends with the slug alone"
    assertEquals(listOf("top-charts-action", "top-charts-sports"), tags)
    m And "each chip still asks for its genre by its whole name, under an id of its own"
    assertEquals(listOf("games/action", "games/sports"), chips.drop(1).map { it.category })
    assertEquals(listOf("games/action", "games/sports"), chips.drop(1).map { it.id })
  }

  @Test
  fun `No chip reads as a sponsored row`() = scenario {
    m Given "the chips of Aptoide and of a few genres of Aptoide Games"
    val chips = listOf("applications", "games", "action", "strategy", "sports-games", "arcade")
      .map { ChartFilter(id = it, category = it) } + all

    m When "a row under each is asked whether it is sponsored"
    val sponsored = chips.map {
      AnalyticsUIContext.Empty.copy(bundleMeta = it.placement()).isRTB()
    }

    m Then "none is"
    assertTrue(sponsored.none { it })
  }
}
