package com.aptoide.android.aptoidegames.search.presentation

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
}
