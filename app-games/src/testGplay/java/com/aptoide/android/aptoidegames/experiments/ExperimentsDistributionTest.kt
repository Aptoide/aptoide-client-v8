package com.aptoide.android.aptoidegames.experiments

import cm.aptoide.pt.feature_flags.domain.FeatureFlags
import cm.aptoide.pt.test.gherkin.coScenario
import kotlinx.coroutines.ExperimentalCoroutinesApi
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

// Which builds a test can reach is decided by the build and not by the config alone: a key
// served to the wrong app by mistake must not start a test there.
@ExperimentalCoroutinesApi
internal class ExperimentsDistributionTest {

  private val suggested = Experiment(
    key = "home_suggested",
    arms = listOf("control", "columns"),
    control = "control"
  )

  private class Config : FeatureFlags {
    var reads = 0

    override suspend fun getFlagAsString(key: String): String? {
      reads++
      return "columns"
    }
  }

  private object NoPins : ExperimentPins {
    override suspend fun get(experiment: Experiment): String? = null
    override suspend fun set(experiment: Experiment, arm: String) = Unit
    override suspend fun clear(experiment: Experiment) = Unit
  }

  @Test
  fun `The Google Play build runs no experiment`() = coScenario {
    m Given "this build, and a config that answers an arm for the experiment"
    val config = Config()
    val assignments = ExperimentAssignments(
      featureFlags = config,
      pins = NoPins,
      forced = null,
      runs = EXPERIMENTS_RUN
    )

    m When "the experiment's arm is asked for"
    val assignment = assignments.of(suggested)

    m Then "the user sees control, in no arm, and the config was not asked"
    assertEquals(false, assignment.enrolled)
    assertEquals(0, config.reads)
  }
}
