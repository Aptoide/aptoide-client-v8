package com.aptoide.android.aptoidegames.search.presentation

import cm.aptoide.pt.feature_search.presentation.SearchUiState
import cm.aptoide.pt.test.gherkin.scenario
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

// When the list of results asks for the page after the ones it shows
internal class SearchResultsEndTest {

  @Test
  fun `A list is near its end once five rows or fewer are left below the screen`() = scenario {
    m Given "a list of twenty-five rows"
    val rows = 25

    m When "the last row on screen is the tenth, the nineteenth, the twentieth and the last"
    val near = listOf(9, 18, 19, 24).map { nearsItsEnd(lastVisibleIndex = it, totalItems = rows) }

    m Then "it is near its end from the twentieth on, which leaves five below"
    assertEquals(listOf(false, false, true, true), near)
  }

  @Test
  fun `A list that fits on screen is at its end`() = scenario {
    m Given "a list of three rows, all on screen"

    m When "it is asked whether it nears its end"
    val near = nearsItsEnd(lastVisibleIndex = 2, totalItems = 3)

    m Then "it does"
    assertEquals(true, near)
  }

  @Test
  fun `A list that has not been laid out yet is not near its end`() = scenario {
    m Given "a list with nothing on screen yet"

    m When "it is asked whether it nears its end"
    val near = nearsItsEnd(lastVisibleIndex = null, totalItems = 25)

    m Then "it does not"
    assertEquals(false, near)
  }

  @Test
  fun `A list near its end with more to come asks for it`() = scenario {
    m Given "results with more after them, none on their way"
    val results = SearchUiState.Results(emptyList(), hasMore = true)

    m When "the list is near its end, and when it is not"
    val asks = listOf(true, false).map { results.asksForMore(nearsItsEnd = it) }

    m Then "it asks only near its end"
    assertEquals(listOf(true, false), asks)
  }

  @Test
  fun `A list asks for nothing when there is no more, or it is on its way, or it failed`() =
    scenario {
      m Given "results with nothing after them, with more on its way, and with a failed read"
      val states = listOf(
        SearchUiState.Results(emptyList(), hasMore = false),
        SearchUiState.Results(emptyList(), hasMore = true, loadingMore = true),
        SearchUiState.Results(emptyList(), hasMore = true, loadMoreFailed = true),
      )

      m When "each is near its end"
      val asks = states.map { it.asksForMore(nearsItsEnd = true) }

      m Then "none asks: a failed read waits for the user to ask again"
      assertEquals(listOf(false, false, false), asks)
    }
}
