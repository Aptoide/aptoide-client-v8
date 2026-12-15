package com.aptoide.android.aptoidegames.design_system

import android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING
import android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_PAN
import android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
import android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_UNSPECIFIED
import android.view.WindowManager.LayoutParams.SOFT_INPUT_MASK_STATE
import android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_HIDDEN
import cm.aptoide.pt.test.gherkin.scenario
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource

internal class KeyboardResizeTest {

  /** A window as far as the keyboard goes: the mode it is in, and each one it was put in. */
  private class Window(var mode: Int) {
    val set = mutableListOf<Int>()
    val resize = KeyboardResize()

    fun ask() = resize.ask(mode, ::put)

    fun leave() = resize.leave(::put)

    private fun put(mode: Int) {
      this.mode = mode
      set += mode
    }
  }

  @Test
  fun `A screen that asks gets a window that resizes, and leaves it as it found it`() = scenario {
    m Given "a window the keyboard covers, which opens with the keyboard hidden"
    val window = Window(SOFT_INPUT_ADJUST_PAN or SOFT_INPUT_STATE_HIDDEN)

    m When "a screen asks for room, and then leaves"
    window.ask()
    val during = window.mode
    window.leave()

    m Then "the window resized while it was there, keeping how the keyboard opens"
    assertEquals(SOFT_INPUT_ADJUST_RESIZE or SOFT_INPUT_STATE_HIDDEN, during)
    m And "it is as it was found"
    assertEquals(SOFT_INPUT_ADJUST_PAN or SOFT_INPUT_STATE_HIDDEN, window.mode)
  }

  @Test
  fun `Two screens there at once do not undo each other`() = scenario {
    m Given "a window the keyboard covers, with a screen that asked for room"
    val window = Window(SOFT_INPUT_ADJUST_PAN)
    window.ask()

    // As one screen gives way to another: both are there for the time of the change
    m When "a second screen asks, one of the two leaves, and then the other"
    window.ask()
    window.leave()
    val between = window.set.toList()
    window.leave()

    m Then "the window went on resizing for the screen that stayed, set once"
    assertEquals(listOf(SOFT_INPUT_ADJUST_RESIZE), between)
    m And "it is as it was found once both left"
    assertEquals(SOFT_INPUT_ADJUST_PAN, window.mode)
  }

  @Test
  fun `Asking again later starts from the window as it is then`() = scenario {
    m Given "a window a screen asked room of and left"
    val window = Window(SOFT_INPUT_ADJUST_PAN)
    window.ask()
    window.leave()

    m When "the window changes meanwhile, and a screen asks again and leaves"
    window.mode = SOFT_INPUT_ADJUST_NOTHING
    window.ask()
    val during = window.mode
    window.leave()

    m Then "it resized for it, and went back to what it had become"
    assertEquals(SOFT_INPUT_ADJUST_RESIZE, during)
    assertEquals(SOFT_INPUT_ADJUST_NOTHING, window.mode)
  }

  @Test
  fun `A window never told what to do is covered by the keyboard again`() = scenario {
    // As the main window is: it says nothing, and the keyboard is found to cover it. Told to
    // resize, it would go on resizing if only given back the nothing it had said.
    m Given "a window that says nothing of the keyboard, which opens with it hidden"
    val window = Window(SOFT_INPUT_ADJUST_UNSPECIFIED or SOFT_INPUT_STATE_HIDDEN)

    m When "a screen asks for room, and then leaves"
    window.ask()
    window.leave()

    m Then "the window is told to be covered, keeping how the keyboard opens"
    assertEquals(SOFT_INPUT_ADJUST_PAN or SOFT_INPUT_STATE_HIDDEN, window.mode)
  }

  @Test
  fun `Leaving without having asked changes nothing`() = scenario {
    m Given "a window nobody asked room of"
    val window = Window(SOFT_INPUT_ADJUST_PAN)

    m When "a screen leaves, and then one asks and leaves"
    window.leave()
    val untouched = window.set.toList()
    window.ask()
    window.leave()

    m Then "nothing was set by the first, and the second got its room and gave it back"
    assertEquals(emptyList<Int>(), untouched)
    assertEquals(listOf(SOFT_INPUT_ADJUST_RESIZE, SOFT_INPUT_ADJUST_PAN), window.set)
  }

  @Test
  fun `A screen that leaves twice gives the room back once`() = scenario {
    m Given "a window a screen asked room of and left"
    val window = Window(SOFT_INPUT_ADJUST_PAN)
    window.ask()
    window.leave()

    m When "it leaves again"
    window.leave()

    m Then "the window was set for it and put back, and nothing more"
    assertEquals(listOf(SOFT_INPUT_ADJUST_RESIZE, SOFT_INPUT_ADJUST_PAN), window.set)
  }

  @ParameterizedTest
  @ValueSource(
    ints = [
      SOFT_INPUT_ADJUST_PAN,
      SOFT_INPUT_ADJUST_RESIZE,
      SOFT_INPUT_ADJUST_NOTHING,
      SOFT_INPUT_ADJUST_PAN or SOFT_INPUT_STATE_HIDDEN,
      SOFT_INPUT_ADJUST_RESIZE or SOFT_INPUT_STATE_HIDDEN,
      SOFT_INPUT_ADJUST_NOTHING or SOFT_INPUT_STATE_HIDDEN,
    ]
  )
  fun `A window told what to do is put back exactly so`(found: Int) = scenario {
    m Given "a window told what to do about the keyboard"
    val window = Window(found)

    m When "a screen asks for room, and then leaves"
    window.ask()
    val during = window.mode
    window.leave()

    m Then "it resized meanwhile, keeping how the keyboard opens"
    assertEquals(SOFT_INPUT_ADJUST_RESIZE or (found and SOFT_INPUT_MASK_STATE), during)
    m And "it is put back as it was found, resizing included"
    assertEquals(found, window.mode)
  }
}
