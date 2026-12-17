package com.aptoide.android.aptoidegames.home

import cm.aptoide.pt.test.gherkin.scenario
import com.aptoide.android.aptoidegames.analytics.dto.AnalyticsUIContext
import com.aptoide.android.aptoidegames.analytics.dto.BundleMeta
import com.aptoide.android.aptoidegames.analytics.toBiParameters
import com.aptoide.android.aptoidegames.analytics.toGenericParameters
import com.aptoide.android.aptoidegames.feature_rtb.presentation.isRTB
import com.aptoide.android.aptoidegames.mmp.getBundleHomeUTMInfo
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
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
    assertEquals("home-tab-top-charts", TOP_CHARTS_UTM_CONTENT)
  }
}
