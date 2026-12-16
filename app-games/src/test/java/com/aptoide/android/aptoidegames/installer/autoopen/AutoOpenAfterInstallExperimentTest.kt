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
    m Given "a config that has no boolean for the auto-open key"
    val experiment = experiment(flags { null })

    m When "the experiment is asked for the answer"
    val answer = experiment.answer()

    m Then "there is no answer"
    assertNull(answer)
  }

  @Test
  fun `A config that is not loaded in time is no answer, not off`() = coScenario { scope ->
    m Given "a config that never answers within the fetch timeout"
    val analytics = RecordingAnalytics()
    val experiment = experiment(flags { awaitCancellation() }, analytics)

    m When "the experiment is asked for the answer and the user starts a download"
    val answer = experiment.answer()
    experiment.sendActivationEvent()

    m Then "there is no answer, after the three seconds the screen waits for one"
    assertNull(answer)
    assertEquals(3_000L, scope.testScheduler.currentTime)
    m And "no activation event places the user in an arm"
    assertTrue(analytics.events.isEmpty())
  }

  @Test
  fun `An answer is kept for the session, whatever the config says later`() = coScenario { _ ->
    m Given "a config that answers on, then off after a fetch lands"
    val answers = mutableListOf(true, false)
    var asked = 0
    val experiment = experiment(flags { asked++; answers.removeAt(0) })

    m When "two app views ask for the answer"
    val both = experiment.answer() to experiment.answer()

    m Then "the user stays in the first arm, and the config was asked once"
    assertEquals(true to true, both)
    assertEquals(1, asked)
  }

  @Test
  fun `A user with no answer is asked for again on the next app view`() = coScenario { _ ->
    m Given "a config that has no answer at first, and has one after a fetch lands"
    val answers = mutableListOf<Boolean?>(null, false)
    val experiment = experiment(flags { answers.removeAt(0) })

    m When "two app views ask for the answer"
    val both = experiment.answer() to experiment.answer()

    m Then "the first gets none and the second gets the config's"
    assertEquals(null to false, both)
  }

  @Test
  fun `A user in an arm is reported in it once, when a download starts`() = coScenario { _ ->
    m Given "a user the config answered on and one it answered off"
    val onAnalytics = RecordingAnalytics()
    val offAnalytics = RecordingAnalytics()
    val on = experiment(flags { true }, onAnalytics)
    val off = experiment(flags { false }, offAnalytics)
    on.answer()
    off.answer()

    m When "each starts two downloads"
    repeat(2) { on.sendActivationEvent() }
    repeat(2) { off.sendActivationEvent() }

    m Then "each is reported once, in the arm of the answer"
    val event = "exp_auto_open_after_install_activated"
    assertEquals(listOf(event to mapOf<String, Any?>("variant" to "on")), onAnalytics.events)
    assertEquals(listOf(event to mapOf<String, Any?>("variant" to "off")), offAnalytics.events)
  }

  @Test
  fun `A download started before the answer reports no arm`() = coScenario { _ ->
    m Given "a user the config would answer, who has opened no app view yet"
    val analytics = RecordingAnalytics()
    val experiment = experiment(flags { true }, analytics)

    m When "a download starts before the answer was asked for"
    experiment.sendActivationEvent()

    m Then "no arm is reported"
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
