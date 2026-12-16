package com.aptoide.android.aptoidegames.installer.autoopen

import cm.aptoide.pt.feature_flags.domain.FeatureFlags
import cm.aptoide.pt.test.gherkin.coScenario
import com.aptoide.android.aptoidegames.ads.native_ads.RecordingAnalytics
import kotlinx.coroutines.awaitCancellation
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

// APT-300: the experiment tells "the config answered off" apart from "no answer".
internal class AutoOpenAfterInstallExperimentTest {

  @Test
  fun `An answered flag is the user's answer`() = coScenario { _ ->
    m Given "the config answers the auto-open flag with on for one user and off for another"
    val on = experiment(flags { true })
    val off = experiment(flags { false })

    m When "each experiment is asked for the answer"
    val answers = on.answer() to off.answer()

    m Then "each user gets the answer the config gave"
    assertEquals(true to false, answers)
  }

  @Test
  fun `An absent flag is no answer, not off`() = coScenario { _ ->
    m Given "a config without the auto-open key, or with a value that is not a boolean"
    val experiment = experiment(flags { null })

    m When "the experiment is asked for the answer"
    val answer = experiment.answer()

    m Then "there is no answer"
    assertNull(answer)
  }

  @Test
  fun `A config that is not loaded in time is no answer, not off`() = coScenario { _ ->
    m Given "a config that never answers within the fetch timeout"
    val analytics = RecordingAnalytics()
    val experiment = experiment(flags { awaitCancellation() }, analytics)

    m When "the experiment is asked for the answer and the user starts a download"
    val answer = experiment.answer()
    experiment.sendActivationEvent()

    m Then "there is no answer"
    assertNull(answer)
    m And "no activation event places the user in an arm"
    assertTrue(analytics.events.isEmpty())
  }

  private fun flags(flag: suspend () -> Boolean?) = object : FeatureFlags {
    override suspend fun getFlag(key: String): Boolean? =
      if (key == "exp_auto_open_after_install") flag() else null
  }

  private fun experiment(
    featureFlags: FeatureFlags,
    analytics: RecordingAnalytics = RecordingAnalytics(),
  ) = AutoOpenAfterInstallExperiment(featureFlags, analytics.generic())
}
