package com.aptoide.android.aptoidegames.feature_rtb.presentation

import androidx.compose.ui.unit.dp
import cm.aptoide.pt.test.gherkin.scenario
import com.aptoide.android.aptoidegames.experiments.declaredExperiments
import com.aptoide.android.aptoidegames.experiments.homeSuggested
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

// The rules of the home_suggested test: which arm shows what, how the ads are cut into
// columns, what a row reports, and how wide a column is.
internal class HomeSuggestedTest {

  @Test
  fun `The sponsored block of the home is tested with today's row as control`() = scenario {
    m Given "the experiments this build declares"
    val declared = declaredExperiments

    m When "the home_suggested test is looked up"
    val test = declared.find { it.key == "home_suggested" }

    m Then "it is declared, with today's row as control and two arms of columns"
    assertEquals(homeSuggested, test)
    m And "its arms are row, columns and columns_sponsored"
    assertEquals(listOf("row", "columns", "columns_sponsored"), test?.arms)
    assertEquals("row", test?.control)
  }

  @Test
  fun `Each arm shows its own layout, title and label`() = scenario {
    m Given "the arms of the test, and a name no arm has"
    val arms = homeSuggested.arms + "carousel"

    m When "what each arm shows is asked"
    val looks = arms.associateWith(::homeSuggestedLook)

    m Then "the row keeps today's row and title, with no label"
    assertEquals(HomeSuggestedLook(false, false, false), looks["row"])
    m And "columns are titled Suggested for you, with no label"
    assertEquals(HomeSuggestedLook(true, true, false), looks["columns"])
    m And "columns_sponsored adds the label by the title"
    assertEquals(HomeSuggestedLook(true, true, true), looks["columns_sponsored"])
    m And "a name no arm has falls back to today's row"
    assertEquals(looks["row"], looks["carousel"])
  }

  @Test
  fun `Twenty ads make seven columns of three, the last with two`() = scenario {
    m Given "the twenty ads an answer brings at most"
    val ads = List(20) { "ad$it" }

    m When "they are cut into columns"
    val columns = suggestedColumns(ads)

    m Then "there are seven columns, six of three rows and the last of two"
    assertEquals(listOf(3, 3, 3, 3, 3, 3, 2), columns.map { it.size })
    m And "the ads keep their order, top to bottom and then to the next column"
    assertEquals(ads, columns.flatten().map { it.value })
    m And "each ad keeps its place in the answer"
    assertEquals((0 until 20).toList(), columns.flatten().map { it.index })
  }

  @Test
  fun `More than twenty ads show only the first twenty`() = scenario {
    m Given "an answer with more ads than the block shows"
    val ads = List(26) { "ad$it" }

    m When "they are cut into columns"
    val columns = suggestedColumns(ads)

    m Then "the first twenty are shown, in seven columns"
    assertEquals(ads.take(20), columns.flatten().map { it.value })
    assertEquals(7, columns.size)
  }

  @Test
  fun `Fewer than three ads make one short column, and none make no column`() = scenario {
    m Given "an answer of two ads and an answer of none"
    val two = listOf("a", "b")
    val none = emptyList<String>()

    m When "each is cut into columns"
    val fromTwo = suggestedColumns(two)
    val fromNone = suggestedColumns(none)

    m Then "two ads make one column of two rows"
    assertEquals(listOf(listOf(IndexedValue(0, "a"), IndexedValue(1, "b"))), fromTwo)
    m And "no ads make no column"
    assertTrue(fromNone.isEmpty())
  }

  @Test
  fun `A column on screen reports the ads of its rows, and no other`() = scenario {
    m Given "seven ads in three columns"
    val columns = suggestedColumns(List(7) { "ad$it" })

    m When "the ads of each column, and of a column that is not there, are asked"
    val first = columns.adsIn(0)
    val last = columns.adsIn(2)
    val missing = columns.adsIn(3)

    m Then "a full column reports its three ads"
    assertEquals(listOf(0, 1, 2), first)
    m And "the last column reports the one ad it holds"
    assertEquals(listOf(6), last)
    m And "a column that is not there reports nothing"
    assertTrue(missing.isEmpty())
  }

  @Test
  fun `A column counts as seen when at least half of it is inside the list`() = scenario {
    m Given "a list 720 px wide and columns 576 px wide at different places in it"
    val places = listOf(
      "whole, at the start" to 0,
      "whole, pushed to the end" to 144,
      "half off the end" to 432,
      "a little more than half off the end" to 433,
      "peeking at the end" to 672,
      "just past the end" to 720,
      "half off the start" to -288,
      "a little more than half off the start" to -289,
      "wholly before the start" to -576,
    )

    m When "each is asked whether its rows count as seen"
    val seen = places.map { (_, start) ->
      showsEnough(start = start, size = 576, viewportStart = 0, viewportEnd = 720)
    }

    m Then "the whole ones and the ones half inside count, the others do not"
    assertEquals(
      listOf(true, true, true, false, false, false, true, false, false),
      seen,
      places.joinToString { it.first }
    )
  }

  @Test
  fun `A column is measured against what the list shows, its padding included`() = scenario {
    m Given "a list whose first 28 px are padding that still shows what scrolls under it"
    val viewportStart = -28
    val viewportEnd = 692

    m When "a column mostly under the start padding and one of no width are asked"
    val underPadding = showsEnough(-300, 576, viewportStart, viewportEnd)
    val noWidth = showsEnough(0, 0, viewportStart, viewportEnd)

    m Then "the first counts by what shows of it, 304 of 576 px"
    assertTrue(underPadding)
    m And "a column that has no width yet does not count"
    assertFalse(noWidth)
  }

  @Test
  fun `A column leaves the next one peeking, and does not grow past a phone's width`() =
    scenario {
      m Given "a phone 360 dp wide, a large phone 411 dp wide and a tablet 800 dp wide"
      val widths = listOf(360.dp, 411.dp, 800.dp)

      m When "the width of a column is asked for each"
      val columns = widths.map(::suggestedColumnWidth)

      m Then "on phones the next column shows 40 dp past the gap"
      assertEquals(288.dp, columns[0])
      assertEquals(339.dp, columns[1])
      m And "on a tablet a column stays 360 dp wide, so that several show"
      assertEquals(360.dp, columns[2])
    }

  @Test
  fun `A column on a very narrow screen keeps room for its rows`() = scenario {
    m Given "a screen narrower than any phone the app supports"
    val viewport = 240.dp

    m When "the width of a column is asked"
    val column = suggestedColumnWidth(viewport)

    m Then "the column keeps its least width and the list scrolls"
    assertEquals(240.dp, column)
  }
}
