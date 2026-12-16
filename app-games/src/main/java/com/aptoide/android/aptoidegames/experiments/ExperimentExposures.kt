package com.aptoide.android.aptoidegames.experiments

import com.aptoide.android.aptoidegames.analytics.BIAnalytics
import com.aptoide.android.aptoidegames.analytics.GenericAnalytics
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Counts the users of a test: one `experiment_exposure` per experiment and session, sent
 * when an enrolled user first has the tested slot on screen. The slot sends it, not the arm
 * it shows, so every arm is counted by the same rule. A user who is not in the test is not
 * counted.
 */
@Singleton
internal class ExperimentExposures @Inject constructor(
  private val biAnalytics: BIAnalytics,
  private val genericAnalytics: GenericAnalytics,
) {

  private val sent = ConcurrentHashMap.newKeySet<String>()

  /** The slot of [assignment]'s experiment is on screen, on [surface]. */
  fun seen(assignment: Assignment, surface: String) {
    if (!assignment.enrolled) return
    if (!sent.add(assignment.experiment.key)) return
    val params = mapOf<String, Any>(
      P_EXPERIMENT to assignment.experiment.key,
      P_ARM to assignment.arm,
      P_SURFACE to surface
    )
    biAnalytics.logEvent(name = EXPOSURE, params = params)
    genericAnalytics.logEvent(name = EXPOSURE, params = params)
  }

  private companion object {
    const val EXPOSURE = "experiment_exposure"
    const val P_EXPERIMENT = "experiment"
    const val P_ARM = "arm"
    const val P_SURFACE = "surface"
  }
}
