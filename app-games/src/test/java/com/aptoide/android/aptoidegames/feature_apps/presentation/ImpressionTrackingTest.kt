package com.aptoide.android.aptoidegames.feature_apps.presentation

import cm.aptoide.pt.test.gherkin.scenario
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

// An ad is reported as seen when it is among its list's visible items and the list itself is
// on screen. A list inside another has "visible" items from the moment it is laid out.
internal class ImpressionTrackingTest {

  @Test
  fun `A row that is wholly on screen counts`() = scenario {
    m Given "a sideways row 720 px wide and 290 px tall, all of it inside the window"

    m When "it is asked whether its items can be seen"
    val onScreen = listIsOnScreen(
      sideways = true, width = 720, height = 290, visibleWidth = 720f, visibleHeight = 290f
    )

    m Then "they can"
    assertTrue(onScreen)
  }

  @Test
  fun `A row whose top edge alone has come on screen does not count`() = scenario {
    m Given "the row as the home shows it while its icons are still below: 18 of 290 px"

    m When "it is asked whether its items can be seen"
    val onScreen = listIsOnScreen(
      sideways = true, width = 720, height = 290, visibleWidth = 720f, visibleHeight = 18f
    )

    m Then "they cannot"
    assertFalse(onScreen)
  }

  @Test
  fun `A row counts from the moment half of its height is on screen`() = scenario {
    m Given "a row 290 px tall with one pixel less than half, and with exactly half, on screen"

    m When "each is asked whether its items can be seen"
    val justUnder = listIsOnScreen(
      sideways = true, width = 720, height = 290, visibleWidth = 720f, visibleHeight = 144f
    )
    val half = listIsOnScreen(
      sideways = true, width = 720, height = 290, visibleWidth = 720f, visibleHeight = 145f
    )

    m Then "only the one with half does"
    assertFalse(justUnder)
    assertTrue(half)
  }

  @Test
  fun `Half of an odd height is not rounded down`() = scenario {
    m Given "a row 291 px tall with 145 px, and with 146 px, on screen"

    m When "each is asked whether its items can be seen"
    val under = listIsOnScreen(
      sideways = true, width = 720, height = 291, visibleWidth = 720f, visibleHeight = 145f
    )
    val over = listIsOnScreen(
      sideways = true, width = 720, height = 291, visibleWidth = 720f, visibleHeight = 146f
    )

    m Then "145 is under half, and 146 is over it"
    assertFalse(under)
    assertTrue(over)
  }

  @Test
  fun `A row beside the screen does not count, whatever its height shows`() = scenario {
    m Given "a row on a page beside the screen, and a list with none of its height on screen"

    m When "each is asked whether its items can be seen"
    val rowBeside = listIsOnScreen(
      sideways = true, width = 720, height = 290, visibleWidth = 0f, visibleHeight = 290f
    )
    val listBelow = listIsOnScreen(
      sideways = false, width = 688, height = 4000, visibleWidth = 688f, visibleHeight = 0f
    )

    m Then "neither does"
    assertFalse(rowBeside)
    assertFalse(listBelow)
  }

  @Test
  fun `A row that is below the screen, or not laid out yet, does not count`() = scenario {
    m Given "a row prepared ahead below the fold, and one with no size yet"

    m When "each is asked whether its items can be seen"
    val below = listIsOnScreen(
      sideways = true, width = 720, height = 290, visibleWidth = 0f, visibleHeight = 0f
    )
    val noSize = listIsOnScreen(
      sideways = true, width = 0, height = 0, visibleWidth = 0f, visibleHeight = 0f
    )

    m Then "neither does"
    assertFalse(below)
    assertFalse(noSize)
  }

  @Test
  fun `A list that runs down the screen counts by its width, however much of it shows`() =
    scenario {
      m Given "a See all list longer than the screen, and one on a page beside the screen"

      m When "each is asked whether its items can be seen"
      val longList = listIsOnScreen(
        sideways = false, width = 688, height = 4000, visibleWidth = 688f, visibleHeight = 1200f
      )
      val pageBeside = listIsOnScreen(
        sideways = false, width = 688, height = 4000, visibleWidth = 0f, visibleHeight = 1200f
      )
      val sliverOfWidth = listIsOnScreen(
        sideways = false, width = 688, height = 4000, visibleWidth = 343f, visibleHeight = 1200f
      )
      val halfOfWidth = listIsOnScreen(
        sideways = false, width = 688, height = 4000, visibleWidth = 344f, visibleHeight = 1200f
      )

      m Then "the one on screen does, and so does half; beside it, or under half, does not"
      assertTrue(longList)
      assertFalse(pageBeside)
      assertFalse(sliverOfWidth)
      assertTrue(halfOfWidth)
    }

  @Test
  fun `Nothing is reported while the list is not on screen`() = scenario {
    m Given "a row laid out below the fold, with its first four items in its own view"

    m When "the items to report are asked"
    val report = itemsToReport(
      listOnScreen = false, visible = listOf(0, 1, 2, 3), sent = emptySet()
    )

    m Then "there is none, and they are still to be reported once the row is on screen"
    assertEquals(emptyList<Int>(), report)
    assertEquals(
      listOf(0, 1, 2, 3),
      itemsToReport(listOnScreen = true, visible = listOf(0, 1, 2, 3), sent = emptySet())
    )
  }

  @Test
  fun `Each item is reported once`() = scenario {
    m Given "a row on screen whose first four items were reported, swiped on by two"

    m When "the items to report are asked"
    val report = itemsToReport(
      listOnScreen = true, visible = listOf(2, 3, 4, 5), sent = setOf(0, 1, 2, 3)
    )

    m Then "only the two new ones are"
    assertEquals(listOf(4, 5), report)
  }
}
