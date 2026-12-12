package com.aptoide.android.aptoidegames.paging

import cm.aptoide.pt.feature_apps.presentation.AppsListUiState
import cm.aptoide.pt.test.gherkin.scenario
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

// When a list that pages asks for the page after the ones it shows
internal class ListPagingTest {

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
  fun `A list of apps near its end with more to come asks for it`() = scenario {
    m Given "apps with more after them, none on their way"
    val apps = AppsListUiState.Idle(emptyList(), hasMore = true)

    m When "the list is near its end, and when it is not"
    val asks = listOf(true, false).map { apps.asksForMore(nearsItsEnd = it) }

    m Then "it asks only near its end"
    assertEquals(listOf(true, false), asks)
  }

  @Test
  fun `A list of apps asks for nothing when there is no more, or it is coming, or it failed`() =
    scenario {
      m Given "apps with nothing after them, with more on its way, and with a failed read"
      val states = listOf(
        AppsListUiState.Idle(emptyList()),
        AppsListUiState.Idle(emptyList(), hasMore = true, loadingMore = true),
        AppsListUiState.Idle(emptyList(), hasMore = true, loadMoreFailed = true),
      )

      m When "each is near its end"
      val asks = states.map { it.asksForMore(nearsItsEnd = true) }

      m Then "none asks: a list that does not page never does, and a failed read waits"
      assertEquals(listOf(false, false, false), asks)
    }

  @Test
  fun `The row under a list shows only while more is on its way or failed to come`() =
    scenario {
      m Given "apps at rest, with more on its way, and with a failed read"
      val states = listOf(
        AppsListUiState.Idle(emptyList(), hasMore = true),
        AppsListUiState.Idle(emptyList(), hasMore = true, loadingMore = true),
        AppsListUiState.Idle(emptyList(), hasMore = true, loadMoreFailed = true),
      )

      m When "each is asked what goes under its last row"
      val rows = states.map { moreRow(it.loadingMore, it.loadMoreFailed) }

      m Then "nothing at rest, a spinner while it comes, and a way to ask again after a failure"
      assertEquals(listOf(null, MoreRow.LOADING, MoreRow.RETRY), rows)
    }
}
