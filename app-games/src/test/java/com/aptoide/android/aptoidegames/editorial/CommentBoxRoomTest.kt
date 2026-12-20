package com.aptoide.android.aptoidegames.editorial

import cm.aptoide.pt.test.gherkin.scenario
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

/** When the box under an article is called back into view, as the room for it changes. */
internal class CommentBoxRoomTest {

  @Test
  fun `A box given focus is called into view`() = scenario {
    m Given "a box of 400 in a list of 1200, not yet looked at"
    m When "it is asked whether to come into view"
    val comes = boxComesIntoView(room = 1200, own = 400, roomBefore = Int.MAX_VALUE, ownBefore = 0)

    m Then "it does"
    assertEquals(true, comes)
  }

  @Test
  fun `A box is called into view as the keyboard takes room, and as it grows`() = scenario {
    m Given "a box of 400 in a list of 1200"
    m When "the list is left 800, and when the box grows to 500"
    val lessRoom = boxComesIntoView(room = 800, own = 400, roomBefore = 1200, ownBefore = 400)
    val grown = boxComesIntoView(room = 800, own = 500, roomBefore = 800, ownBefore = 400)

    m Then "it comes into view both times"
    assertEquals(listOf(true, true), listOf(lessRoom, grown))
  }

  @Test
  fun `A box is left where it is when the keyboard goes, and when it shrinks`() = scenario {
    // Whoever scrolled away to read and closed the keyboard is not pulled back to the box
    m Given "a box of 400 in a list the keyboard left 800 of"
    m When "the list is given its 1200 back, and when the box shrinks to 300"
    val moreRoom = boxComesIntoView(room = 1200, own = 400, roomBefore = 800, ownBefore = 400)
    val shrunk = boxComesIntoView(room = 800, own = 300, roomBefore = 800, ownBefore = 400)

    m Then "it is called neither time"
    assertEquals(listOf(false, false), listOf(moreRoom, shrunk))
  }

  @Test
  fun `A box taller than the room left is not called`() = scenario {
    // Its top would be shown and the line being written hidden: the field sees to that line
    m Given "a box of 400 in a list of 1200"
    m When "the keyboard leaves the list 300"
    val comes = boxComesIntoView(room = 300, own = 400, roomBefore = 1200, ownBefore = 400)

    m Then "it is not called into view"
    assertEquals(false, comes)
  }
}
