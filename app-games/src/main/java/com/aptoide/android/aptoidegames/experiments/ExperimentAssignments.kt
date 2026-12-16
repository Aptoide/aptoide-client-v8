package com.aptoide.android.aptoidegames.experiments

import cm.aptoide.pt.feature_flags.domain.FeatureFlags
import com.aptoide.android.aptoidegames.BuildConfig
import kotlinx.coroutines.CancellationException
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
 * The first arm a user gets is kept on the device and wins over a later answer for as long as
 * the test runs, so that changing the split does not move anyone between arms. `off`, or
 * removing the key, ends the test and forgets the arm. `ship:<arm>` ends it too and shows
 * that arm to everyone, until a release makes it the only screen.
 *
 * An experiment is decided the first time its slot asks and stays so until the app restarts:
 * a config fetch that lands during the session does not switch a screen under the user. On a
 * first launch the config is not on the device yet. The slot waits for it up to
 * [CONFIG_WAIT_MS]; past that the user sees the control for that session, in no arm.
 *
 * A local build can be told which arms to show ([forced], from `-Pexperiments`), to check an
 * arm on a device whatever the config says. Such a build does not ask the config: the
 * experiments it names show the arm named, as an enrolled user sees it, and the others the
 * control. CI and the releases are told nothing.
 */
@Singleton
internal class ExperimentAssignments(
  private val featureFlags: FeatureFlags,
  private val pins: ExperimentPins,
  private val forced: Map<Experiment, String>?,
) {

  @Inject
  constructor(featureFlags: FeatureFlags, pins: StoredExperimentPins) :
    this(featureFlags, pins, forcedExperiments(BuildConfig.EXPERIMENTS, declaredExperiments))

  private val decided = ConcurrentHashMap<String, Assignment>()

  // One per experiment, so that an experiment waiting for the config holds no other back
  private val deciding = ConcurrentHashMap<String, Mutex>()

  /**
   * What is already decided for [experiment], or null while no slot has asked: for a caller
   * that cannot wait, and only needs to when there is no answer yet.
   */
  fun decided(experiment: Experiment): Assignment? =
    forced?.tells(experiment) ?: decided[experiment.key]

  /** The arm [experiment]'s slot shows to this user. */
  suspend fun of(experiment: Experiment): Assignment {
    forced?.let { return it.tells(experiment) }
    return deciding.getOrPut(experiment.key) { Mutex() }.withLock {
      decided[experiment.key] ?: decide(experiment).also { decided[experiment.key] = it }
    }
  }

  private suspend fun decide(experiment: Experiment): Assignment {
    val told = withTimeoutOrNull(CONFIG_WAIT_MS) {
      Told(featureFlags.getFlagAsString(experiment.configKey))
    } ?: return experiment.unenrolled()
    val value = told.value?.trim()?.lowercase().orEmpty()
    return when {
      value.isEmpty() || value == OFF -> experiment.unenrolled().also { forget(experiment) }

      value.startsWith(SHIP) -> {
        forget(experiment)
        value.removePrefix(SHIP).takeIf { it in experiment.arms }
          ?.let { Assignment(experiment, arm = it, enrolled = false) }
          ?: experiment.unenrolled()
      }

      else -> {
        val kept = kept(experiment)?.takeIf { it in experiment.arms }
        val arm = kept ?: value.takeIf { it in experiment.arms }
        if (arm != null && kept == null) keep(experiment, arm)
        arm?.let { Assignment(experiment, arm = it, enrolled = true) }
          ?: experiment.unenrolled()
      }
    }
  }

  // A store that fails costs the user the arm's permanence, not the screen

  private suspend fun kept(experiment: Experiment): String? =
    quietly { pins.get(experiment) }

  private suspend fun keep(experiment: Experiment, arm: String) {
    quietly { pins.set(experiment, arm) }
  }

  private suspend fun forget(experiment: Experiment) {
    quietly { pins.clear(experiment) }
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
