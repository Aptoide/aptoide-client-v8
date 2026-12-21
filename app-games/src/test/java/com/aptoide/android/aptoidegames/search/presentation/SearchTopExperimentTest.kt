package com.aptoide.android.aptoidegames.search.presentation

import cm.aptoide.pt.test.gherkin.scenario
import com.aptoide.android.aptoidegames.experiments.declaredExperiments
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

internal class SearchTopExperimentTest {

  @Test
  fun `The top of the search results is tested with the banner as control`() = scenario {
    m Given "the experiments the build declares"
    val declared = declaredExperiments

    m When "the one on the top of the search results is looked for"
    val experiment = declared.single { it.key == "search_top" }

    m Then "it shows today's banner as control, or the match first"
    assertEquals(listOf("banner", "match_first"), experiment.arms)
    assertEquals("banner", experiment.control)
  }
}
