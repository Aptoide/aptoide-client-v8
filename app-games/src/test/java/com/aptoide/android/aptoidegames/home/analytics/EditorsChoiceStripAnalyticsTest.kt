package com.aptoide.android.aptoidegames.home.analytics

import cm.aptoide.pt.test.gherkin.scenario
import com.aptoide.android.aptoidegames.analytics.AnalyticsSender
import com.aptoide.android.aptoidegames.analytics.BIAnalytics
import com.aptoide.android.aptoidegames.analytics.GenericAnalytics
import com.aptoide.android.aptoidegames.analytics.dto.AnalyticsUIContext
import com.aptoide.android.aptoidegames.analytics.dto.BundleMeta
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

// What the highlight arm of the Editor's Choice row tells Firebase when its strip is used.
internal class EditorsChoiceStripAnalyticsTest {

  private class Sent : AnalyticsSender {
    val events = mutableListOf<Pair<String, Map<String, Any?>?>>()
    override fun logEvent(name: String, params: Map<String, Any?>?) {
      events += name to params
    }
  }

  private val firebase = Sent()
  private val bi = Sent()
  private val analytics = HomeAnalytics(GenericAnalytics(firebase), BIAnalytics(bi))

  private val onEditorsChoice = AnalyticsUIContext.Empty.copy(
    currentScreen = "Home",
    homeTab = "ForYou",
    bundleMeta = BundleMeta(tag = "apps-group-editors-choice", bundleSource = "carousel"),
    experiment = "home_editors_choice:highlight",
  )

  @Test
  fun `A strip icon tapped is told with its place, the row and the arm`() = scenario {
    m Given "a user in the highlight arm on the home"
    m When "the fourth icon of the strip is tapped"
    analytics.sendEditorsChoiceStripClick(position = 3, analyticsContext = onEditorsChoice)

    m Then "Firebase gets one event with the place of the pick, the row, the screen and the arm"
    val (name, params) = firebase.events.single()
    assertEquals("editors_choice_strip_clicked", name)
    assertEquals(3, params?.get("item_position"))
    assertEquals("apps-group-editors-choice", params?.get("section_id"))
    assertEquals("carousel", params?.get("section_type"))
    assertEquals("Home", params?.get("context"))
    assertEquals("home_editors_choice:highlight", params?.get("experiment"))
    m And "nothing goes to the BI stream"
    assertTrue(bi.events.isEmpty())
  }

  @Test
  fun `The place told is the tapped pick's, not the one the context carried`() = scenario {
    m Given "a context that already carries a place, as one opened from a list does"
    val context = onEditorsChoice.copy(itemPosition = 7)

    m When "the first icon of the strip is tapped"
    analytics.sendEditorsChoiceStripClick(position = 0, analyticsContext = context)

    m Then "the event says the first pick"
    assertEquals(0, firebase.events.single().second?.get("item_position"))
  }

  @Test
  fun `The name of the event fits what Firebase takes`() = scenario {
    m Given "the event sent once"
    analytics.sendEditorsChoiceStripClick(position = 1, analyticsContext = onEditorsChoice)

    m When "its name and parameter names are measured"
    val (name, params) = firebase.events.single()

    m Then "none is longer than 40 characters"
    assertTrue(name.length <= 40)
    assertTrue(params.orEmpty().keys.all { it.length <= 40 })
  }
}
