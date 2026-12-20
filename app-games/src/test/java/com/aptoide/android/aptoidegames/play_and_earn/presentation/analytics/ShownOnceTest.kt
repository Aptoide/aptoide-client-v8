package com.aptoide.android.aptoidegames.play_and_earn.presentation.analytics

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

// AND-1003: an impression is told once per visit, whatever the number of times it is drawn.
internal class ShownOnceTest {

  @Test
  fun `An impression is told the first time only`() {
    val shown = ShownOnce()
    var told = 0

    repeat(3) { shown.tell { told++ } }

    assertEquals(1, told)
  }

  @Test
  fun `An impression restored as told is not told again`() {
    // What rememberSaveable gives back after a rotation.
    val restored = ShownOnce(told = true)
    var told = 0

    restored.tell { told++ }

    assertEquals(0, told)
  }
}
