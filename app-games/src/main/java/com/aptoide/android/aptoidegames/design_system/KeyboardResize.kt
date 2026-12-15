package com.aptoide.android.aptoidegames.design_system

import android.view.Window
import android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_PAN
import android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
import android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_UNSPECIFIED
import android.view.WindowManager.LayoutParams.SOFT_INPUT_MASK_ADJUST
import android.view.WindowManager.LayoutParams.SOFT_INPUT_MASK_STATE
import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import java.util.WeakHashMap

/**
 * Which screens of one window want it to make room for the keyboard instead of being covered
 * by it. The window resizes from the first that asks to the last that leaves, and is then put
 * back as the first found it: covered by the keyboard, where it had not been told what to do.
 *
 * Counted, because screens overlap: while one gives way to another both are composed, and a
 * screen that put back what it had found would undo the one arriving.
 */
internal class KeyboardResize {
  private var asking = 0
  private var before = 0

  /** [mode] is the window's soft input mode now; [set] puts it in another. */
  fun ask(mode: Int, set: (Int) -> Unit) {
    if (asking++ > 0) return
    before = mode
    // How the keyboard opens is not ours to change, only what the window does about it
    set(SOFT_INPUT_ADJUST_RESIZE or (mode and SOFT_INPUT_MASK_STATE))
  }

  fun leave(set: (Int) -> Unit) {
    if (asking == 0) return
    if (--asking > 0) return
    // A window that said nothing of the keyboard cannot be given that nothing back: once told
    // to resize it goes on resizing until it is told otherwise. Left to itself a window of
    // Compose alone is covered by the keyboard, so that is what it is told.
    val told = (before and SOFT_INPUT_MASK_ADJUST) != SOFT_INPUT_ADJUST_UNSPECIFIED
    set(if (told) before else before or SOFT_INPUT_ADJUST_PAN)
  }
}

// Only ever touched from the main thread, by composition
private val resizes = WeakHashMap<Window, KeyboardResize>()

/**
 * While this is in the composition, the window makes room for the keyboard: what is on the
 * screen is laid out in the room left above it. Without it the keyboard covers the window,
 * as the screens with the bottom bar need.
 *
 * Only below Android 16 is there anything to switch: from there on the app draws edge to edge
 * and pads for the keyboard itself.
 */
@Composable
fun ResizeForKeyboard() {
  val window = LocalActivity.current?.window
  DisposableEffect(window) {
    if (window == null) return@DisposableEffect onDispose {}
    val resize = resizes.getOrPut(window) { KeyboardResize() }
    resize.ask(mode = window.attributes.softInputMode, set = window::setSoftInputMode)
    onDispose { resize.leave(window::setSoftInputMode) }
  }
}
