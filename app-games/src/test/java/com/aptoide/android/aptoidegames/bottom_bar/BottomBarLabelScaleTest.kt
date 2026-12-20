package com.aptoide.android.aptoidegames.bottom_bar

import cm.aptoide.pt.test.gherkin.scenario
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource

// AND-1010: with five items, long labels ("Categories", "Belohnungen", "Ενημερώσεις") no longer
// fit an item at 360 dp. All labels shrink by the same factor, just enough for the widest one,
// and never below 75% of the bar's text size.
internal class BottomBarLabelScaleTest {

  @ParameterizedTest(name = "widest {0}px in {1}px gives {2}")
  @CsvSource(
    "100,120,1.0",
    "120,120,1.0",
    "150,120,0.8",
    "200,120,0.75",
    "0,120,1.0",
    "100,0,1.0",
  )
  fun `Labels shrink together only as much as the widest needs`(
    widestLabelPx: Int,
    availablePx: Int,
    expected: Float,
  ) = scenario {
    m Given "the widest label of $widestLabelPx px and $availablePx px for each label"
    m When "the label scale is computed"
    val scale = bottomBarLabelScale(widestLabelPx, availablePx)

    m Then "it is $expected"
    assertEquals(expected, scale, 0.001f)
  }
}
