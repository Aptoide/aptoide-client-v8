package com.aptoide.android.aptoidegames.experiments

import cm.aptoide.pt.test.gherkin.scenario
import com.aptoide.android.aptoidegames.analytics.AnalyticsSender
import com.aptoide.android.aptoidegames.analytics.BIAnalytics
import com.aptoide.android.aptoidegames.analytics.MultipleAnalyticsSender
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

// The exposure event is what a test's users are counted by: one per enrolled user and
// session, and none for a user who is in no arm.
internal class ExperimentExposuresTest {

  private class Sent : AnalyticsSender {
    val events = mutableListOf<Pair<String, Map<String, Any?>?>>()

    override fun logEvent(name: String, params: Map<String, Any?>?) {
      events += name to params
    }
  }

  // Wired as the app wires it: the BI stream writes to Firebase and to Indicative
  private val firebase = Sent()
  private val indicative = Sent()
  private val exposures = ExperimentExposures(
    biAnalytics = BIAnalytics(MultipleAnalyticsSender(listOf(firebase, indicative)))
  )

  private val suggested = Experiment(
    key = "home_suggested",
    arms = listOf("control", "columns"),
    control = "control"
  )
  private val categories = Experiment(
    key = "browse_categories",
    arms = listOf("control", "two_columns"),
    control = "control"
  )

  @Test
  fun `An enrolled user who sees the tested screen is counted once in each store`() = scenario {
    m Given "a user enrolled in an arm"
    val assignment = Assignment(suggested, arm = "columns", enrolled = true)

    m When "the tested row is drawn on the home"
    exposures.seen(assignment, surface = "home")

    m Then "one exposure names the arm, as a download does, and the surface, in each store"
    val expected = "experiment_exposure" to mapOf<String, Any?>(
      "experiment" to "home_suggested:columns",
      "arm" to "columns",
      "surface" to "home"
    )
    assertEquals(listOf(expected), firebase.events)
    assertEquals(listOf(expected), indicative.events)
  }

  @Test
  fun `A user in control is counted the same way`() = scenario {
    m Given "a user enrolled in the control arm"
    val assignment = Assignment(suggested, arm = "control", enrolled = true)

    m When "the tested row is drawn"
    exposures.seen(assignment, surface = "home")

    m Then "an exposure is sent for control"
    assertEquals("home_suggested:control", firebase.events.single().second?.get("experiment"))
  }

  @Test
  fun `The same experiment is counted once in a session`() = scenario {
    m Given "a user enrolled in an arm"
    val assignment = Assignment(suggested, arm = "columns", enrolled = true)

    m When "the tested row is drawn again and again, and on another screen"
    repeat(3) { exposures.seen(assignment, surface = "home") }
    exposures.seen(assignment, surface = "see_all")

    m Then "one exposure was sent, for where it was first seen"
    assertEquals(1, firebase.events.size)
    assertEquals(1, indicative.events.size)
    assertEquals("home", firebase.events.single().second?.get("surface"))
  }

  @Test
  fun `Two experiments are counted each on its own`() = scenario {
    m Given "a user enrolled in two experiments"
    val home = Assignment(suggested, arm = "columns", enrolled = true)
    val browse = Assignment(categories, arm = "two_columns", enrolled = true)

    m When "both tested screens are drawn"
    exposures.seen(home, surface = "home")
    exposures.seen(browse, surface = "categories")

    m Then "each sent its exposure"
    assertEquals(
      listOf("home_suggested:columns", "browse_categories:two_columns"),
      indicative.events.map { it.second?.get("experiment") }
    )
  }

  @Test
  fun `A user outside the test, or shown a shipped arm, is not counted`() = scenario {
    m Given "a user who is in no arm, and one shown an arm that was shipped to everyone"
    val outside = Assignment(suggested, arm = "control", enrolled = false)
    val shipped = Assignment(categories, arm = "two_columns", enrolled = false)

    m When "their screens are drawn"
    exposures.seen(outside, surface = "home")
    exposures.seen(shipped, surface = "categories")

    m Then "no exposure is sent"
    assertTrue(firebase.events.isEmpty())
    assertTrue(indicative.events.isEmpty())
  }
}
