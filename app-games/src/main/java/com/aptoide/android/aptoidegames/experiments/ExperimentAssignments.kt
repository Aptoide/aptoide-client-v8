package com.aptoide.android.aptoidegames.experiments

import cm.aptoide.pt.feature_flags.domain.FeatureFlags
import com.aptoide.android.aptoidegames.BuildConfig
import com.aptoide.android.aptoidegames.analytics.FirebaseAnalyticsSender
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Which arm of each [Experiment] this user sees, and whether the user is in the test.
 *
 * The config service decides: the experiment's [key][Experiment.configKey] answers an arm for
 * the users, countries and versions the test runs on, and nothing (or `off`) for everyone
 * else. Without an arm the user sees the control and is in no arm.
 *
 * The first arm a user gets is kept on the device and wins over another arm answered later,
 * for as long as the test runs, so that changing the split does not move anyone between arms.
 * `off`, or removing the key, ends the test and forgets the arm: a config that loses the key
 * by accident does the same, and users are split anew when it returns. `ship:<arm>` ends the
 * test too and shows that arm to everyone, until a release makes it the only screen. Any
 * other answer (a typo, an arm of a newer version) enrolls nobody and leaves the kept arm
 * for when the answer is corrected, so that a mistyped stop still stops the test.
 *
 * An experiment is decided once, when the app starts or when its slot first asks, and stays
 * so until the app restarts: a config fetch that lands during the session does not switch a
 * screen under the user. The config read at start is the one the last session fetched, so a
 * change in the config, a stop included, reaches a user on the launch after the one that
 * fetched it. On a first launch the config is not on the device yet. The slot waits for it
 * up to [CONFIG_WAIT_MS]; past that, or if the config cannot be read, the user sees the
 * control for that session, in no arm.
 *
 * Not every build runs experiments ([runs]): the Google Play build shows the control to
 * everyone whatever the config answers, and does not ask it.
 *
 * A local build can be told which arms to show ([forced], from `-Pexperiments`), to check an
 * arm on a device whatever the config says. Such a build does not ask the config: the
 * experiments it names show the arm named, as an enrolled user sees it, and the others the
 * control. CI and the releases are told nothing.
 *
 * [tellArm] hears the arm of each enrolled user when it is decided, and null when the test ended
 * and the arm is forgotten. It hears nothing when the kept arm is left alone, nor in a build that
 * does not ask the config.
 */
@Singleton
internal class ExperimentAssignments(
  private val featureFlags: FeatureFlags,
  private val pins: ExperimentPins,
  private val forced: Map<Experiment, String>?,
  private val runs: Boolean,
  private val tellArm: (Experiment, String?) -> Unit = { _, _ -> },
) {

  @Inject
  constructor(
    featureFlags: FeatureFlags,
    pins: StoredExperimentPins,
    // Firebase alone: the BI's other stream may not be launched yet when the arms are decided
    firebase: FirebaseAnalyticsSender,
  ) :
    this(
      featureFlags = featureFlags,
      pins = pins,
      forced = forcedExperiments(BuildConfig.EXPERIMENTS, declaredExperiments),
      runs = EXPERIMENTS_RUN,
      tellArm = firebase::tellArm
    )

  private val decided = ConcurrentHashMap<String, Assignment>()

  // One per experiment, so that an experiment waiting for the config holds no other back
  private val deciding = ConcurrentHashMap<String, Mutex>()

  /**
   * What is already decided for [experiment], or null while no slot has asked: for a caller
   * that cannot wait, and only needs to when there is no answer yet.
   */
  fun decided(experiment: Experiment): Assignment? = when {
    forced != null -> forced.tells(experiment)
    !runs -> experiment.unenrolled()
    else -> decided[experiment.key]
  }

  /**
   * Decides [experiments] before any screen asks, so that a slot has its arm when it is first
   * drawn and shows no placeholder, except on a first launch.
   */
  suspend fun decideAhead(experiments: List<Experiment> = declaredExperiments): Unit =
    coroutineScope {
      experiments.forEach { launch { of(it) } }
    }

  /** The arm [experiment]'s slot shows to this user. */
  suspend fun of(experiment: Experiment): Assignment {
    decided(experiment)?.let { return it }
    return deciding.getOrPut(experiment.key) { Mutex() }.withLock {
      decided[experiment.key] ?: decide(experiment).also { decided[experiment.key] = it }
    }
  }

  private suspend fun decide(experiment: Experiment): Assignment {
    val told = withTimeoutOrNull(CONFIG_WAIT_MS) {
      quietly { Told(featureFlags.getFlagAsString(experiment.configKey)) }
    } ?: return experiment.unenrolled()
    val value = told.value?.trim()?.lowercase().orEmpty()
    return when {
      value.isEmpty() || value == OFF -> experiment.unenrolled().also { forget(experiment) }

      value.startsWith(SHIP) -> {
        forget(experiment)
        value.removePrefix(SHIP).trim().takeIf { it in experiment.arms }
          ?.let { Assignment(experiment, arm = it, enrolled = false) }
          ?: experiment.unenrolled()
      }

      value !in experiment.arms -> experiment.unenrolled()

      else -> {
        val kept = kept(experiment)?.takeIf { it in experiment.arms }
        if (kept == null) keep(experiment, value)
        Assignment(experiment, arm = kept ?: value, enrolled = true)
          .also { tellArm(experiment, it.arm) }
      }
    }
  }

  // A store that fails costs the user the arm's permanence, and a config that fails the
  // test for a session: neither costs the screen

  private suspend fun kept(experiment: Experiment): String? =
    quietly { pins.get(experiment) }

  private suspend fun keep(experiment: Experiment, arm: String) {
    quietly { pins.set(experiment, arm) }
  }

  private suspend fun forget(experiment: Experiment) {
    quietly { pins.clear(experiment) }
    tellArm(experiment, null)
  }

  private suspend fun <T> quietly(block: suspend () -> T): T? = try {
    block()
  } catch (e: CancellationException) {
    throw e
  } catch (_: Throwable) {
    null
  }

  private fun Map<Experiment, String>.tells(experiment: Experiment): Assignment =
    this[experiment]?.let { Assignment(experiment, arm = it, enrolled = true) }
      ?: experiment.unenrolled()

  private fun Experiment.unenrolled() = Assignment(this, arm = control, enrolled = false)

  // What the config answered, apart from no answer in time
  private class Told(val value: String?)

  private companion object {
    const val CONFIG_WAIT_MS = 3_000L
    const val OFF = "off"
    const val SHIP = "ship:"
  }
}
