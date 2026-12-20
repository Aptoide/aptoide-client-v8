package com.aptoide.android.aptoidegames.play_and_earn.presentation.analytics

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable

/**
 * Whether an impression was already told (AND-1003). Kept with the screen's saved state, so it
 * outlives a recomposition and a rotation (the activity is recreated), while a new visit to the
 * screen, a new navigation entry, starts from untold.
 */
class ShownOnce(told: Boolean = false) {

  var told: Boolean = told
    private set

  /** Runs [tell] the first time only. */
  fun tell(tell: () -> Unit) {
    if (told) return
    told = true
    tell()
  }
}

/**
 * Tells an impression once while the composable calling it stays on screen (plan section 4.1):
 * not again on a recomposition or after a rotation, again on a new visit. Called from a branch
 * that leaves the composition and comes back (a gate that hides and shows again), it is told
 * again: that is a new time the impression comes up. A different [key] is a different
 * impression, told once too.
 */
@Composable
fun rememberShownOnce(key: Any = Unit, tell: () -> Unit) {
  val shown = rememberSaveable(key, saver = ShownOnceSaver) { ShownOnce() }
  LaunchedEffect(shown) { shown.tell(tell) }
}

private val ShownOnceSaver = Saver<ShownOnce, Boolean>(
  save = { it.told },
  restore = { ShownOnce(told = it) },
)
