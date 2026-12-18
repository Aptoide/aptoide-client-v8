package com.aptoide.android.aptoidegames.home

import cm.aptoide.pt.test.gherkin.scenario
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

// The chips of Top Charts in Aptoide.
internal class TopChartsFiltersTest {

  @Test
  fun `Aptoide filters by All, Apps and Games`() = scenario {
    m Given "the chips of Aptoide's Top Charts"
    m When "what each asks for is worked out, on a tab sorted by downloads"
    val requests = parentFilters.map { it.request(sort = "pdownloads") }

    m Then "the whole chart is first, then the apps and the games as categories of the catalog"
    assertEquals(
      listOf(
        ChartRequest.Sorted("pdownloads"),
        ChartRequest.Category("applications"),
        ChartRequest.Category("games"),
      ),
      requests
    )
    assertEquals(
      listOf("top-charts", "top-charts-applications", "top-charts-games"),
      parentFilters.map { it.placement().tag }
    )
  }
}
