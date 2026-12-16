package com.aptoide.android.aptoidegames.experiments

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import com.aptoide.android.aptoidegames.analytics.presentation.OverrideAnalyticsExperiment
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

@HiltViewModel
internal class ExperimentsProvider @Inject constructor(
  val assignments: ExperimentAssignments,
  val exposures: ExperimentExposures,
) : ViewModel()

/**
 * The place of [experiment] on a screen: draws the arm this user sees.
 *
 * [content] gets the arm to draw and the navigation to use. It must draw the control exactly
 * as the screen was before the test, and navigate only through the function it is given:
 * that is what carries the arm to the screens opened from here, and so to what is installed
 * on them.
 *
 * For a user who is in the test, the slot reports the arm on everything installed from it
 * and counts the user as exposed the first time any part of it is on screen: when it is
 * drawn, not when the arm is decided, so that a row far down a page does not count users who
 * never reached it. For a user who is not, [content] is called as if the slot were not there.
 *
 * Until the arm is decided [placeholder] is drawn: nothing by default. That is at most a few
 * seconds on a first launch, and no time on any other.
 *
 * @param surface where the slot is, as the exposure reports it.
 */
@Composable
internal fun ExperimentSlot(
  experiment: Experiment,
  surface: String,
  navigate: (String) -> Unit,
  placeholder: @Composable () -> Unit = {},
  content: @Composable (arm: String, navigate: (String) -> Unit) -> Unit,
) {
  val provider = hiltViewModel<ExperimentsProvider>()
  val assignment by produceState(provider.assignments.decided(experiment), experiment) {
    value = provider.assignments.of(experiment)
  }
  val shown = assignment
  val tag = shown?.tag
  when {
    shown == null -> placeholder()

    tag == null -> content(shown.arm, navigate)

    else -> OverrideAnalyticsExperiment(experiment = tag, navigate = navigate) { tagged ->
      Box(
        modifier = Modifier.onGloballyPositioned {
          val onScreen = it.isAttached && it.boundsInWindow().run { width > 0f && height > 0f }
          if (onScreen) provider.exposures.seen(shown, surface)
        },
        propagateMinConstraints = true
      ) {
        content(shown.arm, tagged)
      }
    }
  }
}
