package cm.aptoide.pt.feature_categories.data

import cm.aptoide.pt.feature_categories.data.model.CategoryJson
import cm.aptoide.pt.feature_categories.data.model.Parent
import cm.aptoide.pt.feature_categories.data.model.Stats
import cm.aptoide.pt.feature_categories.domain.Category
import cm.aptoide.pt.test.gherkin.scenario
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

// A v7 group says which group it sits under and how many apps it lists, as the device API
// does: both reach the category, so a screen reads them alike whichever backend answered.
internal class CategoryJsonMapperTest {

  private val action = CategoryJson(
    id = 12,
    name = "action",
    title = "Action",
    icon = "https://img/icon",
    graphic = "https://img/graphic",
    background = "https://img/background",
    parent = Parent(id = 2, name = "games", title = "Games"),
    stats = Stats(groups = 0, items = 1_234),
  )

  @Test
  fun `A v7 group keeps its parent and the apps it counts`() = scenario {
    m Given "the action group, under games, listing 1 234 apps"

    m When "it is mapped"
    val category = action.toDomainModel()

    m Then "the parent is named and the apps are counted"
    assertEquals("games", category.parent)
    assertEquals(1_234, category.appCount)
  }

  @Test
  fun `A v7 group keeps what it showed before`() = scenario {
    m Given "the action group"

    m When "it is mapped"
    val category = action.toDomainModel()

    m Then "id, name, title and images are as they were"
    assertEquals(
      Category(
        id = 12,
        name = "action",
        title = "Action",
        icon = "https://img/icon",
        graphic = "https://img/graphic",
        background = "https://img/background",
        parent = "games",
        appCount = 1_234,
      ),
      category,
    )
  }

  @Test
  fun `A top-level v7 group without stats has neither parent nor count`() = scenario {
    m Given "the games group itself, answered without stats"
    val games = CategoryJson(id = 2, name = "games", title = "Games", parent = null, stats = null)

    m When "it is mapped"
    val category = games.toDomainModel()

    m Then "both are unknown, not a zero a screen would print"
    assertNull(category.parent)
    assertNull(category.appCount)
  }
}
