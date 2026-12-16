package com.aptoide.android.aptoidegames.search.analytics

import cm.aptoide.pt.test.gherkin.scenario
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

// A click on a search result says whether the match_first arm put a dominant match on top,
// so that the moved match and the moved sponsored result can be told apart in the results
internal class SearchResultClickParametersTest {

  @Test
  fun `A click in the match_first arm says whether there was a dominant match`() = scenario {
    m Given "clicks on results with a dominant match on top and without one"
    val told = listOf(true, false)

    m When "the parameter of each is built"
    val parameters = told.map { dominantMatchParameters(it) }

    m Then "each says so"
    assertEquals(
      listOf(mapOf("dominant_match" to true), mapOf("dominant_match" to false)),
      parameters
    )
  }

  @Test
  fun `A click where no dominant match was looked for adds nothing`() = scenario {
    m Given "a click on today's results, where nobody looked for a dominant match"
    val told: Boolean? = null

    m When "the parameter is built"
    val parameters = dominantMatchParameters(told)

    m Then "the event carries nothing new"
    assertEquals(emptyMap<String, Any>(), parameters)
  }
}
