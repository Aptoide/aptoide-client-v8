package com.aptoide.android.aptoidegames.experiments

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import cm.aptoide.pt.extensions.runPreviewable
import com.aptoide.android.aptoidegames.analytics.presentation.OverrideAnalyticsExperiment
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

@HiltViewModel
internal class ExperimentsProvider @Inject constructor(
  val assignments: ExperimentAssignments,
  val exposures: ExperimentExposures,
) : ViewModel()

/**
 * What [experiment] shows this user, for a screen whose shape the arm decides beyond the slot
 * (a list that is shorter in one arm): null until it is decided, as a slot's [placeholder
 * ][ExperimentSlot] is drawn, and in a preview. It is read as the slots read it,
 * so a slot on that screen draws the same arm. It counts nobody and tags nothing: the slots
 * do.
 */
@Composable
internal fun rememberAssignment(experiment: Experiment): Assignment? = runPreviewable(
  preview = { null },
  real = {
    val provider = hiltViewModel<ExperimentsProvider>()
    val assignment by produceState(provider.assignments.decided(experiment), experiment) {
      value = provider.assignments.of(experiment)
    }
    assignment
  }
)

/**
 * The place of [experiment] on a screen: draws the arm this user sees.
 *
 * [content] gets the arm to draw, the navigation to use and a modifier. It must:
 * - draw the control exactly as the screen was before the test;
 * - navigate only through the function it is given: that is what carries the arm to the
 *   screens opened from here, and so to what is installed on them;
 * - put the modifier on the outermost thing each arm draws: that is how the slot knows it is
 *   on screen. An arm that leaves it out counts nobody.
 *
 * For a user who is in the test, the slot reports the arm on everything installed from it
 * and counts the user as exposed the first time any part of it is on screen: when it is
 * drawn, not when the arm is decided, so that a row far down a page does not count users who
 * never reached it. For a user who is not, [content] is called as if the slot were not
 * there. The slot adds nothing of its own to the layout for either.
 *
 * The arm travels with every screen opened from the slot and from those screens in turn, so
 * a download names the arm when the user reached it through the slot, however many screens
 * later.
 *
 * The arm is decided when the app starts, so the slot has it when it is first drawn. On a
 * first launch it may not: until the config arrives, a few seconds at most, [placeholder] is
 * drawn: nothing by default.
 *
 * @param surface where the slot is, as the exposure reports it.
 */
@Composable
internal fun ExperimentSlot(
  experiment: Experiment,
  surface: String,
  navigate: (String) -> Unit,
  placeholder: @Composable () -> Unit = {},
  content: @Composable (arm: String, navigate: (String) -> Unit, seen: Modifier) -> Unit,
) = runPreviewable(
  preview = { content(experiment.control, navigate, Modifier) },
  real = {
    val provider = hiltViewModel<ExperimentsProvider>()
    val assignment by produceState(provider.assignments.decided(experiment), experiment) {
      value = provider.assignments.of(experiment)
    }
    val shown = assignment
    val tag = shown?.reportedTag
    when {
      shown == null -> placeholder()

      tag == null -> content(shown.arm, navigate, Modifier)

      else -> OverrideAnalyticsExperiment(tag = tag, navigate = navigate) { tagged ->
        val seen = remember(shown, surface) {
          Modifier.onGloballyPositioned {
            val onScreen = it.isAttached && it.boundsInWindow().run { width > 0f && height > 0f }
            if (onScreen) provider.exposures.seen(shown, surface)
          }
        }
        content(shown.arm, tagged, seen)
      }
    }
  }
)
