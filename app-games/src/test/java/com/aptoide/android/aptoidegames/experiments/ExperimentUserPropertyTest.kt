package com.aptoide.android.aptoidegames.experiments

import cm.aptoide.pt.feature_flags.domain.FeatureFlags
import cm.aptoide.pt.test.gherkin.coScenario
import com.aptoide.android.aptoidegames.analytics.AnalyticsSender
import com.aptoide.android.aptoidegames.analytics.UserProperty
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import java.io.IOException

// AND-1035: the arm of the money test is a user property too, so that any event can be split by
// it. It follows the arm kept on the device: set with it, cleared with it, else left alone.
@ExperimentalCoroutinesApi
internal class ExperimentUserPropertyTest {

  private class Sender : AnalyticsSender {
    val sent = mutableListOf<UserProperty>()

    override fun setUserProperties(vararg props: UserProperty) {
      sent += props
    }
  }

  private class Pins(var kept: String? = null) : ExperimentPins {
    override suspend fun get(experiment: Experiment): String? = kept
    override suspend fun set(experiment: Experiment, arm: String) {
      kept = arm
    }

    override suspend fun clear(experiment: Experiment) {
      kept = null
    }
  }

  private val sender = Sender()

  private fun assignments(
    pins: Pins = Pins(),
    runs: Boolean = true,
    config: suspend (String) -> String?,
  ) = ExperimentAssignments(
    featureFlags = object : FeatureFlags {
      override suspend fun getFlagAsString(key: String): String? = config(key)
    },
    pins = pins,
    forced = null,
    runs = runs,
    tellArm = sender::tellArm,
  )

  @ParameterizedTest
  @ValueSource(strings = ["units", "money"])
  fun `An enrolled user has the arm as a user property`(arm: String) = coScenario {
    m Given "a config that puts this user in an arm"
    val assignments = assignments { arm }

    m When "the arms are decided as the app starts"
    assignments.decideAhead(listOf(paeMoneyFirst))

    m Then "the property is that arm"
    assertEquals(listOf(UserProperty("exp_pae_money_first", arm)), sender.sent)
  }

  // AND-1039: the sign-in screen test is read from the same sign-in events.
  @ParameterizedTest
  @ValueSource(strings = ["plain", "prizes"])
  fun `The sign-in screen test has its arm as a user property too`(arm: String) = coScenario {
    m Given "a config that puts this user in an arm of the sign-in screen test"
    val assignments = assignments { arm }

    m When "the arms are decided as the app starts"
    assignments.decideAhead(listOf(paeSignInInfo))

    m Then "the property is that arm, under the test's own name"
    assertEquals(listOf(UserProperty("exp_pae_sign_in_info", arm)), sender.sent)
  }

  @Test
  fun `The property is the arm the user sees, not another the config answers later`() =
    coScenario {
      m Given "a device that kept the money arm, and a config that now answers units"
      val assignments = assignments(Pins("money")) { "units" }

      m When "the arms are decided as the app starts"
      assignments.decideAhead(listOf(paeMoneyFirst))

      m Then "the property is the kept arm"
      assertEquals(listOf(UserProperty("exp_pae_money_first", "money")), sender.sent)
    }

  @ParameterizedTest
  @ValueSource(strings = ["off", "ship:money", "ship:units", ""])
  fun `A test that ended clears the property`(value: String) = coScenario {
    m Given "a device that kept an arm, and a config that ends the test (none: no key)"
    val assignments = assignments(Pins("money")) { value.ifEmpty { null } }

    m When "the arms are decided as the app starts"
    assignments.decideAhead(listOf(paeMoneyFirst))

    m Then "the property is cleared"
    assertEquals(listOf(UserProperty("exp_pae_money_first", null)), sender.sent)
  }

  @Test
  fun `A config that does not answer in time leaves the property as it is`() = coScenario {
    m Given "a device that kept an arm, and a config that never answers"
    val assignments = assignments(Pins("money")) { awaitCancellation() }

    m When "the arms are decided, past the three seconds the app waits"
    assignments.decideAhead(listOf(paeMoneyFirst))

    m Then "the property is not touched"
    assertTrue(sender.sent.isEmpty())
  }

  @Test
  fun `An answer that keeps the arm leaves the property as it is`() = coScenario {
    m Given "a config that cannot be read, and one that answers what is no arm"
    val unreadable = assignments(Pins("money")) { throw IOException("The config cannot be read") }
    val mistyped = assignments(Pins("money")) { "mony" }

    m When "the arms are decided as the app starts"
    unreadable.decideAhead(listOf(paeMoneyFirst))
    mistyped.decideAhead(listOf(paeMoneyFirst))

    m Then "the property is not touched"
    assertTrue(sender.sent.isEmpty())
  }

  @Test
  fun `The other experiments and a build that runs none set no property`() = coScenario {
    m Given "a config that answers arms, and a build that runs no experiment"
    val running = assignments { "podium" }
    val gplay = assignments(runs = false) { "money" }

    m When "another experiment is decided, and the money test in the build that runs none"
    running.decideAhead(listOf(topCharts))
    gplay.decideAhead(listOf(paeMoneyFirst))

    m Then "no property is set"
    assertTrue(sender.sent.isEmpty())
  }
}
