package com.aptoide.android.aptoidegames.experiments

import cm.aptoide.pt.test.gherkin.scenario
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource

// An experiment's key and arms end up in a config key, in a route and in the BI, so what they
// may be called is pinned here, with what a local build may be told to show.
internal class ExperimentTest {

  private val suggested = Experiment(
    key = "home_suggested",
    arms = listOf("control", "columns", "columns_labelled"),
    control = "control"
  )

  @Test
  fun `An experiment reads its arm from its own config key`() = scenario {
    m Given "an experiment called home_suggested"

    m When "its config key and the tag of one of its arms are asked for"
    val key = suggested.configKey
    val tag = suggested.tag("columns")

    m Then "the key carries the prefix all experiments share, and the tag names both"
    assertEquals("exp_home_suggested", key)
    assertEquals("home_suggested:columns", tag)
  }

  @ParameterizedTest
  @ValueSource(strings = ["", "Home", "home-suggested", "home suggested", "1home", "home:a", "a~b"])
  fun `A key that would not travel as it is written is refused`(key: String) = scenario {
    m Given "a key with a character a config key, a route or the BI would change"

    m When "an experiment is declared with it"
    val declared = runCatching { Experiment(key, listOf("control", "new"), "control") }

    m Then "it is refused"
    assertTrue(declared.exceptionOrNull() is IllegalArgumentException)
  }

  @Test
  fun `An experiment needs two arms with different names, one of them its control`() = scenario {
    m Given "declarations with one arm, a repeated arm, and a control that is no arm"

    m When "each is declared"
    val oneArm = runCatching { Experiment("one", listOf("control"), "control") }
    val repeated = runCatching { Experiment("two", listOf("control", "new", "new"), "control") }
    val noControl = runCatching { Experiment("three", listOf("a", "b"), "control") }

    m Then "each is refused"
    listOf(oneArm, repeated, noControl).forEach {
      assertTrue(it.exceptionOrNull() is IllegalArgumentException)
    }
  }

  @ParameterizedTest
  @ValueSource(strings = ["off", "ship", "Columns", "two words", "a:b", "a,b"])
  fun `An arm cannot take a word the config gives a meaning to`(arm: String) = scenario {
    m Given "an arm named as a config command, or with a character a tag would change"

    m When "an experiment is declared with it"
    val declared = runCatching { Experiment("some_test", listOf("control", arm), "control") }

    m Then "it is refused"
    assertTrue(declared.exceptionOrNull() is IllegalArgumentException)
  }

  @Test
  fun `The experiments this build declares have keys of their own`() = scenario {
    m Given "the experiments the build declares"
    val declared = declaredExperiments

    m When "their keys are read"
    val keys = declared.map { it.key }

    m Then "no key is declared twice"
    assertEquals(keys.distinct(), keys)
  }

  @Test
  fun `What a guest reads in Play and Earn is tested with units as control`() = scenario {
    m Given "the experiments the build declares"
    val declared = declaredExperiments

    m When "the one on money for guests is looked for"
    val experiment = declared.single { it.key == "pae_money_first" }

    m Then "it shows today's texts as control, or the money, from its own config key"
    assertEquals(listOf("units", "money"), experiment.arms)
    assertEquals("units", experiment.control)
    assertEquals("exp_pae_money_first", experiment.configKey)

    m And "Firebase takes that key as the name of a user property"
    assertTrue(experiment.configKey.length <= 24)
  }

  @Test
  fun `The sign-in screen is tested with today's screen as control`() = scenario {
    m Given "the experiments the build declares"
    val declared = declaredExperiments

    m When "the one on the sign-in screen is looked for"
    val experiment = declared.single { it.key == "pae_sign_in_info" }

    m Then "it shows today's screen as control, or the rewards, from its own config key"
    assertEquals(listOf("plain", "prizes"), experiment.arms)
    assertEquals("plain", experiment.control)
    assertEquals("exp_pae_sign_in_info", experiment.configKey)

    m And "Firebase takes that key as the name of a user property"
    assertTrue(experiment.configKey.length <= 24)
  }

  @Test
  fun `A build told nothing forces no arm`() = scenario {
    m Given "a build that was not told which arms to show"

    m When "what it was told is read"
    val forced = forcedExperiments(told = "", declared = listOf(suggested))
    val blank = forcedExperiments(told = " , ", declared = listOf(suggested))

    m Then "nothing is forced and the config decides"
    assertNull(forced)
    assertNull(blank)
  }

  @Test
  fun `A build can be told which arm of an experiment to show`() = scenario {
    m Given "two declared experiments"
    val categories = Experiment("browse_categories", listOf("control", "two_columns"), "control")

    m When "a build is told an arm for each"
    val forced = forcedExperiments(
      told = "home_suggested:columns, browse_categories:two_columns",
      declared = listOf(suggested, categories)
    )

    m Then "it shows those arms"
    assertEquals(mapOf(suggested to "columns", categories to "two_columns"), forced)
  }

  @ParameterizedTest
  @ValueSource(
    strings = [
      "home_sugested:columns",
      "home_suggested:colums",
      "home_suggested",
      "home_suggested:",
      "home_suggested:columns:extra",
      "home_suggested:columns,home_suggested:control",
    ]
  )
  fun `A build told an experiment or an arm that does not exist fails`(told: String) = scenario {
    m Given "a build told a name with a typo, half a name, or the same experiment twice"

    m When "what it was told is read"
    val read = { forcedExperiments(told = told, declared = listOf(suggested)) }

    m Then "it fails, so that a typo does not pass as control"
    assertThrows(IllegalArgumentException::class.java) { read() }
  }

  @Test
  fun `Two tests on one path fit in what Firebase keeps of a value`() = scenario {
    m Given "two experiments with the longest key and arm an experiment may have"
    val longest = "a".repeat(24)
    val outer = Experiment(longest, listOf(longest, "control"), "control").tag(longest)
    val inner = Experiment("b".repeat(24), listOf(longest, "control"), "control").tag(longest)

    m When "both are reported on one event"
    val reported = outer.withExperimentTag(inner)

    m Then "the value is within the 100 characters Firebase keeps, and a longer name is refused"
    assertTrue(reported.length <= 100)
    assertThrows(IllegalArgumentException::class.java) {
      Experiment("a".repeat(25), listOf("control", "columns"), "control")
    }
  }

  @Test
  fun `An arm that came with a route is kept only if this build declares it`() = scenario {
    m Given "what a route may carry: the app's own arms, and what was written from outside"
    val declared = listOf(suggested)
    val own = "home_suggested:columns"
    val forged = listOf(
      "home_suggested:carousel",
      "home_order:columns",
      "home_suggested",
      "anything at all",
      "x".repeat(5_000),
      "",
    )

    m When "each is read as the arms a screen reports"
    val kept = own.knownExperimentTags(declared)
    val dropped = forged.map { it.knownExperimentTags(declared) }
    val mixed = "home_order:columns,$own,$own,nonsense".knownExperimentTags(declared)

    m Then "the app's own arm stays, once, and nothing else is reported"
    assertEquals(own, kept)
    assertEquals(forged.map { null }, dropped)
    assertEquals(own, mixed)
  }
}
