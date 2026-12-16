package com.aptoide.android.aptoidegames.experiments

import cm.aptoide.pt.feature_flags.domain.FeatureFlags
import cm.aptoide.pt.test.gherkin.coScenario
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import java.io.IOException

// Who is in a test and in which arm. Every rule here is a promise made to whoever reads the
// result: today's screen for a user outside the test, one arm per user while the test runs,
// and a test that the config can stop.
@ExperimentalCoroutinesApi
internal class ExperimentAssignmentsTest {

  private val suggested = Experiment(
    key = "home_suggested",
    arms = listOf("control", "columns", "columns_labelled"),
    control = "control"
  )

  /** The config as the service last answered it. A key marked slow never answers. */
  private class Config(vararg values: Pair<String, String?>) : FeatureFlags {
    val values = mutableMapOf(*values)
    val slow = mutableMapOf<String, CompletableDeferred<Unit>>()
    val reads = mutableListOf<String>()

    override suspend fun getFlagAsString(key: String): String? {
      reads += key
      slow[key]?.await()
      return values[key]
    }
  }

  /** The arms kept on the device. */
  private class Pins(vararg kept: Pair<String, String>) : ExperimentPins {
    val kept = mutableMapOf(*kept)
    var broken = false

    override suspend fun get(experiment: Experiment): String? {
      if (broken) throw IOException("The store cannot be read")
      return kept[experiment.key]
    }

    override suspend fun set(experiment: Experiment, arm: String) {
      if (broken) throw IOException("The store cannot be written")
      kept[experiment.key] = arm
    }

    override suspend fun clear(experiment: Experiment) {
      if (broken) throw IOException("The store cannot be written")
      kept.remove(experiment.key)
    }
  }

  private fun assignments(config: Config, pins: Pins = Pins()) =
    ExperimentAssignments(featureFlags = config, pins = pins, forced = null)

  @Test
  fun `A user the config says nothing about sees today's screen and is in no arm`() =
    coScenario {
      m Given "a config with no key for the experiment"
      val pins = Pins()
      val assignments = assignments(Config(), pins)

      m When "the experiment's arm is asked for"
      val assignment = assignments.of(suggested)

      m Then "the user sees control, is not enrolled, and nothing is kept"
      assertEquals("control", assignment.arm)
      assertFalse(assignment.enrolled)
      assertNull(assignment.tag)
      assertTrue(pins.kept.isEmpty())
    }

  @Test
  fun `A user the config puts in an arm is enrolled in it, and the arm is kept`() = coScenario {
    m Given "a config that answers an arm for this user"
    val pins = Pins()
    val assignments = assignments(Config("exp_home_suggested" to "columns"), pins)

    m When "the experiment's arm is asked for"
    val assignment = assignments.of(suggested)

    m Then "the user is enrolled in that arm, tagged with it, and the device keeps it"
    assertEquals("columns", assignment.arm)
    assertTrue(assignment.enrolled)
    assertEquals("home_suggested:columns", assignment.tag)
    assertEquals(mapOf("home_suggested" to "columns"), pins.kept)
  }

  @Test
  fun `Control is an arm like the others`() = coScenario {
    m Given "a config that answers the control arm for this user"
    val assignments = assignments(Config("exp_home_suggested" to "control"))

    m When "the experiment's arm is asked for"
    val assignment = assignments.of(suggested)

    m Then "the user is enrolled in control, so both sides are measured the same way"
    assertEquals("control", assignment.arm)
    assertTrue(assignment.enrolled)
    assertEquals("home_suggested:control", assignment.tag)
  }

  @Test
  fun `A user stays in the first arm when the config later answers another`() = coScenario {
    m Given "a device that kept an arm in an earlier session, and a config that now answers another"
    val pins = Pins("home_suggested" to "columns")
    val assignments = assignments(Config("exp_home_suggested" to "columns_labelled"), pins)

    m When "the experiment's arm is asked for"
    val assignment = assignments.of(suggested)

    m Then "the kept arm wins and stays kept"
    assertEquals("columns", assignment.arm)
    assertTrue(assignment.enrolled)
    assertEquals(mapOf("home_suggested" to "columns"), pins.kept)
  }

  @ParameterizedTest
  @ValueSource(strings = ["off", "OFF", " off ", ""])
  fun `Turning the test off sends everyone back to today's screen`(value: String) = coScenario {
    m Given "a device that kept an arm, and a config that turns the test off"
    val pins = Pins("home_suggested" to "columns")
    val assignments = assignments(Config("exp_home_suggested" to value), pins)

    m When "the experiment's arm is asked for"
    val assignment = assignments.of(suggested)

    m Then "the user sees control, is not enrolled, and the kept arm is forgotten"
    assertEquals("control", assignment.arm)
    assertFalse(assignment.enrolled)
    assertTrue(pins.kept.isEmpty())
  }

  @Test
  fun `Removing the key forgets the arm, so a later test starts clean`() = coScenario {
    m Given "a device that kept an arm, and a config that no longer has the key"
    val pins = Pins("home_suggested" to "columns")
    val assignments = assignments(Config(), pins)

    m When "the experiment's arm is asked for"
    val assignment = assignments.of(suggested)

    m Then "the user is not enrolled and the kept arm is forgotten"
    assertFalse(assignment.enrolled)
    assertTrue(pins.kept.isEmpty())
  }

  @Test
  fun `An arm this build does not know enrolls nobody`() = coScenario {
    m Given "a config that answers an arm added for a newer version"
    val pins = Pins()
    val assignments = assignments(Config("exp_home_suggested" to "carousel"), pins)

    m When "the experiment's arm is asked for"
    val assignment = assignments.of(suggested)

    m Then "the user sees control, is not enrolled, and nothing is kept"
    assertEquals("control", assignment.arm)
    assertFalse(assignment.enrolled)
    assertTrue(pins.kept.isEmpty())
  }

  @Test
  fun `A kept arm the build no longer has gives way to the config's`() = coScenario {
    m Given "a device that kept an arm a later version removed, and a config answering a known one"
    val pins = Pins("home_suggested" to "carousel")
    val assignments = assignments(Config("exp_home_suggested" to "columns"), pins)

    m When "the experiment's arm is asked for"
    val assignment = assignments.of(suggested)

    m Then "the user is enrolled in the config's arm, which replaces the kept one"
    assertEquals("columns", assignment.arm)
    assertTrue(assignment.enrolled)
    assertEquals(mapOf("home_suggested" to "columns"), pins.kept)
  }

  @Test
  fun `Shipping an arm shows it to everyone, and nobody is in the test any more`() = coScenario {
    m Given "a device that kept control, and a config that ships the winning arm"
    val pins = Pins("home_suggested" to "control")
    val assignments = assignments(Config("exp_home_suggested" to "ship:columns"), pins)

    m When "the experiment's arm is asked for"
    val assignment = assignments.of(suggested)

    m Then "the user sees the shipped arm, untagged, and the kept arm is forgotten"
    assertEquals("columns", assignment.arm)
    assertFalse(assignment.enrolled)
    assertNull(assignment.tag)
    assertTrue(pins.kept.isEmpty())
  }

  @Test
  fun `Shipping an arm this build does not know shows today's screen`() = coScenario {
    m Given "a config that ships an arm this build does not have"
    val assignments = assignments(Config("exp_home_suggested" to "ship:carousel"))

    m When "the experiment's arm is asked for"
    val assignment = assignments.of(suggested)

    m Then "the user sees control and is not enrolled"
    assertEquals("control", assignment.arm)
    assertFalse(assignment.enrolled)
  }

  @Test
  fun `A config that changes during the session does not switch the screen`() = coScenario {
    m Given "a user enrolled in an arm when the screen first asked"
    val config = Config("exp_home_suggested" to "columns")
    val assignments = assignments(config)
    val first = assignments.of(suggested)

    m When "a config fetch lands that turns the test off, and the screen asks again"
    config.values["exp_home_suggested"] = "off"
    val second = assignments.of(suggested)

    m Then "the answer is the first one, and the config was read once"
    assertEquals(first, second)
    assertEquals(listOf("exp_home_suggested"), config.reads)
    assertEquals(first, assignments.decided(suggested))
  }

  @Test
  fun `Nothing is decided before a screen asks`() = coScenario {
    m Given "a config with an arm for this user, and no screen that asked yet"
    val assignments = assignments(Config("exp_home_suggested" to "columns"))

    m When "what is decided is read without waiting"
    val decided = assignments.decided(suggested)

    m Then "there is no answer to draw with"
    assertNull(decided)
  }

  @Test
  fun `A first launch whose config takes too long is not enrolled for the session`() =
    coScenario { scope ->
      m Given "a first launch: the config has not arrived"
      val config = Config("exp_home_suggested" to "columns")
      val arrival = CompletableDeferred<Unit>().also { config.slow["exp_home_suggested"] = it }
      val pins = Pins()
      val assignments = assignments(config, pins)

      m When "the screen asks, and three seconds pass without the config"
      val asked = scope.async { assignments.of(suggested) }
      scope.advanceTimeBy(2_999)
      scope.runCurrent()
      val beforeTheLimit = asked.isCompleted
      scope.advanceTimeBy(2)
      val assignment = asked.await()

      m Then "the screen waited up to the limit, then drew control with the user in no arm"
      assertFalse(beforeTheLimit)
      assertEquals("control", assignment.arm)
      assertFalse(assignment.enrolled)
      assertTrue(pins.kept.isEmpty())

      m And "the config arriving later does not enroll the user in this session"
      arrival.complete(Unit)
      config.slow.clear()
      assertEquals(assignment, assignments.of(suggested))
    }

  @Test
  fun `A config that arrives within the limit enrolls the user`() = coScenario { scope ->
    m Given "a first launch: the config has not arrived"
    val config = Config("exp_home_suggested" to "columns")
    val arrival = CompletableDeferred<Unit>().also { config.slow["exp_home_suggested"] = it }
    val assignments = assignments(config)

    m When "the screen asks, and the config arrives two seconds later"
    val asked = scope.async { assignments.of(suggested) }
    scope.advanceTimeBy(2_000)
    arrival.complete(Unit)
    val assignment = asked.await()

    m Then "the user is enrolled in the arm the config answered"
    assertEquals("columns", assignment.arm)
    assertTrue(assignment.enrolled)
  }

  @Test
  fun `One slow experiment does not hold another back`() = coScenario { scope ->
    m Given "two experiments, the config slow to answer for the first only"
    val categories = Experiment("browse_categories", listOf("control", "two_columns"), "control")
    val config = Config("exp_browse_categories" to "two_columns")
    config.slow["exp_home_suggested"] = CompletableDeferred()
    val assignments = assignments(config)

    m When "both are asked for at once"
    val slow = scope.async { assignments.of(suggested) }
    val quick = scope.async { assignments.of(categories) }
    scope.runCurrent()

    m Then "the second is answered while the first still waits"
    assertTrue(quick.isCompleted)
    assertFalse(slow.isCompleted)
    assertEquals("two_columns", quick.await().arm)
    slow.cancel()
  }

  @Test
  fun `A device that cannot keep the arm still shows it for the session`() = coScenario {
    m Given "a config that answers an arm, and a store that fails"
    val pins = Pins().apply { broken = true }
    val assignments = assignments(Config("exp_home_suggested" to "columns"), pins)

    m When "the experiment's arm is asked for"
    val assignment = assignments.of(suggested)

    m Then "the user is enrolled in the config's arm"
    assertEquals("columns", assignment.arm)
    assertTrue(assignment.enrolled)
  }

  @Test
  fun `A build told which arm to show does not ask the config`() = coScenario {
    m Given "a local build told to show an arm, and a config that turns the test off"
    val config = Config("exp_home_suggested" to "off")
    val pins = Pins("home_suggested" to "control")
    val assignments = ExperimentAssignments(
      featureFlags = config,
      pins = pins,
      forced = mapOf(suggested to "columns_labelled")
    )

    m When "the experiment's arm is asked for"
    val assignment = assignments.of(suggested)

    m Then "it is the arm the build was told, enrolled, with the config and the kept arm untouched"
    assertEquals("columns_labelled", assignment.arm)
    assertTrue(assignment.enrolled)
    assertEquals(assignment, assignments.decided(suggested))
    assertTrue(config.reads.isEmpty())
    assertEquals(mapOf("home_suggested" to "control"), pins.kept)
  }

  @Test
  fun `A build told some arms shows today's screen for the other experiments`() = coScenario {
    m Given "a local build told an arm for one experiment, and a config with an arm for another"
    val categories = Experiment("browse_categories", listOf("control", "two_columns"), "control")
    val config = Config("exp_browse_categories" to "two_columns")
    val assignments = ExperimentAssignments(
      featureFlags = config,
      pins = Pins(),
      forced = mapOf(suggested to "columns")
    )

    m When "the other experiment's arm is asked for"
    val assignment = assignments.of(categories)

    m Then "it is control, not enrolled, and the config was not asked"
    assertEquals("control", assignment.arm)
    assertFalse(assignment.enrolled)
    assertTrue(config.reads.isEmpty())
  }
}
