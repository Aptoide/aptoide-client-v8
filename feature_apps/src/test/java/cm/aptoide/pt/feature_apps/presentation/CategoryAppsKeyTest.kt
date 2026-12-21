package cm.aptoide.pt.feature_apps.presentation

import cm.aptoide.pt.test.gherkin.scenario
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Test

// The list of a category a screen keeps: the one of today when no order is picked, and one of
// its own for each order, so that changing the order does not throw away the list of today.
internal class CategoryAppsKeyTest {

  @Test
  fun `With no order picked a category keeps the list of today`() = scenario {
    m Given "a category read with and without a salt"
    m When "their keys are made with no order"
    val plain = categoryAppsKey(categoryName = "action", salt = null, sort = null)
    val salted = categoryAppsKey(categoryName = "action", salt = "home", sort = null)

    m Then "they are the keys of today"
    assertEquals("categoryApps/action/null", plain)
    assertEquals("categoryApps/action/home", salted)
  }

  @Test
  fun `Each order of a category is a list of its own`() = scenario {
    m Given "a category"
    m When "its keys are made for today, for the newest and for A to Z"
    val today = categoryAppsKey(categoryName = "action", salt = null, sort = null)
    val latest = categoryAppsKey(categoryName = "action", salt = null, sort = "latest")
    val alpha = categoryAppsKey(categoryName = "action", salt = null, sort = "alpha")

    m Then "all three differ"
    assertEquals(3, setOf(today, latest, alpha).size)
    m And "an order is not mistaken for a salt"
    assertNotEquals(categoryAppsKey("action", salt = "latest", sort = null), latest)
  }
}
