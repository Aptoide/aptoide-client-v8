package com.aptoide.android.aptoidegames.search.analytics

import cm.aptoide.pt.test.gherkin.scenario
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

// A click on a search result says whether the search had a dominant match and where the
// server had put the result, so that the two arms of search_top can be compared on the same
// kind of search and by the same place
internal class SearchResultClickParametersTest {

  @Test
  fun `A click says whether there was a dominant match and the place the server gave`() =
    scenario {
      m Given "a click on a match the server had seventh, and one on a result with no match"
      val clicks = listOf(true to 6, false to 2)

      m When "the parameters of each are built"
      val parameters = clicks.map { (dominantMatch, serverPosition) ->
        resultPlaceParameters(dominantMatch, serverPosition)
      }

      m Then "each says both"
      assertEquals(
        listOf(
          mapOf("dominant_match" to true, "server_position" to 6),
          mapOf("dominant_match" to false, "server_position" to 2),
        ),
        parameters
      )
    }

  @Test
  fun `A click where no dominant match was looked for adds nothing`() = scenario {
    m Given "a click on the Play build's results, where nobody looks for a dominant match"
    val dominantMatch: Boolean? = null
    val serverPosition: Int? = null

    m When "the parameters are built"
    val parameters = resultPlaceParameters(dominantMatch, serverPosition)

    m Then "the event carries nothing new"
    assertEquals(emptyMap<String, Any>(), parameters)
  }
}
