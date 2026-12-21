package com.aptoide.android.aptoidegames.categories.analytics

import cm.aptoide.pt.test.gherkin.scenario
import com.aptoide.android.aptoidegames.analytics.AnalyticsSender
import com.aptoide.android.aptoidegames.analytics.GenericAnalytics
import com.aptoide.android.aptoidegames.analytics.dto.AnalyticsUIContext
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

// What the arm with sort chips tells Firebase when the order of a category's list is changed.
internal class CategoriesAnalyticsTest {

  private class Sent : AnalyticsSender {
    val events = mutableListOf<Pair<String, Map<String, Any?>?>>()
    override fun logEvent(name: String, params: Map<String, Any?>?) {
      events += name to params
    }
  }

  private val firebase = Sent()
  private val analytics = CategoriesAnalytics(GenericAnalytics(firebase))

  private val onCategory = AnalyticsUIContext.Empty.copy(
    currentScreen = "CategoryView",
    itemPosition = 4,
    experiment = "category_sort:chips",
  )

  @Test
  fun `A sort picked is told with the category, the order, its place and the arm`() = scenario {
    m Given "a user in the chips arm on the list of Action, opened from its fifth tile"
    m When "the third chip, A to Z, is picked"
    analytics.sendCategorySortClick(
      categoryName = "action",
      sort = "az",
      position = 2,
      analyticsContext = onCategory,
    )

    m Then "Firebase gets one event with the category, the order, the chip's place and the arm"
    val (name, params) = firebase.events.single()
    assertEquals("category_sort_clicked", name)
    assertEquals("action", params?.get("category"))
    assertEquals("az", params?.get("sort"))
    assertEquals(2, params?.get("item_position"))
    assertEquals("CategoryView", params?.get("context"))
    assertEquals("category_sort:chips", params?.get("experiment"))
  }

  @Test
  fun `A category named with its half is reported by its slug, as before`() = scenario {
    // Reports kept naming categories by their slug when the half joined the name. The two
    // sports of a catalog that lists both are then reported alike
    m Given "a user on the games' sports"
    m When "the category is tapped and its order changed"
    analytics.sendCategoryClick(categoryName = "games/sports", analyticsContext = onCategory)
    analytics.sendCategorySortClick("games/sports", "az", 2, onCategory)

    m Then "both events name the category by its slug"
    assertEquals(listOf("sports", "sports"), firebase.events.map { it.second?.get("category") })
  }

  @Test
  fun `The names of the event fit what Firebase takes`() = scenario {
    m Given "the event sent once"
    analytics.sendCategorySortClick("action", "new", 1, onCategory)

    m When "its name and parameter names are measured"
    val (name, params) = firebase.events.single()

    m Then "none is longer than 40 characters"
    assertTrue(name.length <= 40)
    assertTrue(params.orEmpty().keys.all { it.length <= 40 })
  }
}
