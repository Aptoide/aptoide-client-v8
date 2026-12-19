package com.aptoide.android.aptoidegames.home

import cm.aptoide.pt.test.gherkin.scenario
import com.aptoide.android.aptoidegames.analytics.dto.AnalyticsUIContext
import com.aptoide.android.aptoidegames.analytics.dto.BundleMeta
import com.aptoide.android.aptoidegames.analytics.toBiParameters
import com.aptoide.android.aptoidegames.analytics.toGenericParameters
import com.aptoide.android.aptoidegames.feature_rtb.presentation.isRTB
import com.aptoide.android.aptoidegames.mmp.getBundleHomeUTMInfo
import java.io.File
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

// Where a download that starts in the Top Charts tab is told to come from.
internal class TopChartsPlacementTest {

  private val onTopCharts = AnalyticsUIContext.Empty.copy(
    currentScreen = "Home",
    homeTab = "TopCharts",
    bundleMeta = TOP_CHARTS_META,
  )

  @Test
  fun `The BI is told the placement beside the tab`() = scenario {
    m Given "a tap on a row of Top Charts"
    m When "the BI parameters are built"
    val params = onTopCharts.toBiParameters()

    m Then "the tag names Top Charts and the screen and tab are as before"
    assertEquals("top-charts", params["tag"])
    assertEquals("TopCharts", params["tab"])
    assertEquals("Home", params["context"])
  }

  @Test
  fun `Firebase is told the section`() = scenario {
    m Given "a tap on the third row of Top Charts"
    m When "the Firebase parameters are built"
    val params = onTopCharts.copy(itemPosition = 2).toGenericParameters()

    m Then "the section is Top Charts, a section of the app's own"
    assertEquals("top-charts", params["section_id"])
    assertEquals("app", params["section_type"])
    assertEquals(2, params["item_position"])
    assertEquals("Home", params["context"])
  }

  @Test
  fun `The placement travels in a route and comes back whole`() = scenario {
    m Given "the placement as a route carries it"
    val carried = TOP_CHARTS_META.toString()

    m When "the next screen reads it"
    val read = BundleMeta.fromString(carried)

    m Then "it is the same placement"
    assertEquals(TOP_CHARTS_META, read)
  }

  @Test
  fun `Top Charts does not read as a sponsored row`() = scenario {
    m Given "a row of Top Charts"
    m When "it is asked whether it is a sponsored row"
    val sponsored = onTopCharts.isRTB()

    m Then "it is not"
    assertFalse(sponsored)
  }

  @Test
  fun `No row of the home is told to come from the same place`() = scenario {
    m Given "rows of the home that could be named alike, of v7 and of the new services"
    m When "what installs from each come from is asked"
    val ofV7 = getBundleHomeUTMInfo("apps-group-top-charts").utmContent
    val ofV1 = getBundleHomeUTMInfo("home-top_chart-1").utmContent

    m Then "neither is the Top Charts tab"
    assertNotEquals(TOP_CHARTS_UTM_CONTENT, ofV7)
    assertNotEquals(TOP_CHARTS_UTM_CONTENT, ofV1)
  }

  @Test
  fun `The names the reports are read by are the ones agreed`() = scenario {
    m Given "the placement of Top Charts"
    m When "its names are read"
    val tag = TOP_CHARTS_META.tag
    val section = TOP_CHARTS_META.bundleSource
    val content = TOP_CHARTS_UTM_CONTENT

    m Then "they are the ones the reports use: a rename here orphans the data gathered so far"
    assertEquals("top-charts", tag)
    assertEquals("app", section)
    assertEquals("home-tab-top-charts", content)
  }

  // The tab is given its placement by two wrappers in a composable, which no unit test draws.
  // This reads the source, so that taking either away, or passing the wrong navigation on,
  // fails here and not in a report weeks on.
  @Test
  fun `The Top Charts tab is drawn under its placement name`() = scenario {
    m Given "the source of the home's tabs, without its comments"
    val source = File(
      System.getProperty("user.dir"),
      "src/main/java/com/aptoide/android/aptoidegames/home/GamesScreen.kt"
    ).readText()
      .replace(Regex("/\\*[\\s\\S]*?\\*/"), "")
      .replace(Regex("//.*"), "")

    m When "the way the Top Charts tab is drawn is read"
    val tab = source.substringAfter("private fun TopChartsTabView(", missingDelimiterValue = "")
      .substringBefore("\n}\n")

    m Then "the home draws the tab through it"
    assertTrue("is HomeTab.TopCharts -> TopChartsTabView(" in source)
    m And "the UTM content is put on the navigation the tab was given"
    assertTrue("WithUTM(" in tab && "content = TOP_CHARTS_UTM_CONTENT" in tab)
    assertEquals(1, Regex("navigate = navigate\\b").findAll(tab).count())
    m And "the section is put on the navigation that carries the UTM content"
    assertTrue("OverrideAnalyticsBundleMeta(" in tab && "bundleMeta = TOP_CHARTS_META" in tab)
    assertTrue("navigate = navigateWithUtm" in tab)
    m And "the experiment is given the navigation that carries both"
    assertTrue("navigate = navigateNamed" in tab)
    m And "each arm navigates with what the experiment hands it"
    assertEquals(2, Regex("navigate = navigateTo\\b").findAll(tab).count())
  }
}
