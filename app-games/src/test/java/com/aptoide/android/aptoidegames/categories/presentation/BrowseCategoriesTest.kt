package com.aptoide.android.aptoidegames.categories.presentation

import cm.aptoide.pt.feature_categories.domain.Category
import cm.aptoide.pt.test.gherkin.scenario
import com.aptoide.android.aptoidegames.analytics.dto.AnalyticsUIContext
import com.aptoide.android.aptoidegames.analytics.dto.BundleMeta
import com.aptoide.android.aptoidegames.experiments.browseCategories
import com.aptoide.android.aptoidegames.experiments.declaredExperiments
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import java.util.Locale

// The categories screen in two columns: which genre it shows, the count over its games, and
// what a download from its list reports
internal class BrowseCategoriesTest {

  private val action = Category(id = 1, name = "action", title = "Action")
  private val puzzle = Category(id = 2, name = "puzzle", title = "Puzzle")
  private val racing = Category(id = 3, name = "racing", title = "Racing")
  private val genres = listOf(action, puzzle, racing)

  @Test
  fun `The experiment is declared with its key and its two arms`() = scenario {
    m Given "the experiments this build declares"
    val declared = declaredExperiments

    m When "the categories experiment is looked up"
    val experiment = declared.single { it.key == "browse_categories" }

    m Then "it has today's grid as control and the two columns as the other arm"
    assertEquals(browseCategories, experiment)
    assertEquals(listOf("grid", TWO_COLUMNS), experiment.arms)
    assertEquals("grid", experiment.control)
  }

  @Test
  fun `The screen shows the first genre until one is picked`() = scenario {
    m Given "a list of genres and nothing picked"

    m When "the genre to show is chosen"
    val selected = genres.selectedGenre(picked = null)

    m Then "it is the first"
    assertEquals(action, selected)
  }

  @Test
  fun `The genre the user picked is the one shown, after rotation or a trip away`() = scenario {
    m Given "the third genre, picked before the screen was drawn again"

    m When "the genre to show is chosen"
    val selected = genres.selectedGenre(picked = "racing")

    m Then "it is the one picked"
    assertEquals(racing, selected)
  }

  @Test
  fun `A picked genre that is gone falls back to the first, and no genre shows none`() =
    scenario {
      m Given "a pick the list read again no longer has, and a list with no genre"

      m When "the genre to show is chosen"
      val gone = genres.selectedGenre(picked = "sports")
      val none = emptyList<Category>().selectedGenre(picked = "racing")

      m Then "the first is shown, and nothing where there is nothing"
      assertEquals(action, gone)
      assertNull(none)
    }

  @Test
  fun `An unknown or empty count shows nothing`() = scenario {
    m Given "a genre whose count the backend does not know, and one that says zero"

    m When "the header's count is worked out"
    val unknown = gamesCount(appCount = null, locale = Locale.US)
    val zero = gamesCount(appCount = 0, locale = Locale.US)

    m Then "neither shows a count"
    assertNull(unknown)
    assertNull(zero)
  }

  @Test
  fun `One game is counted in the singular`() = scenario {
    m Given "a genre with one game"

    m When "the header's count is worked out"
    val count = gamesCount(appCount = 1, locale = Locale.US)

    m Then "the plural is picked for one"
    assertEquals(GamesCount(quantity = 1, formatted = "1"), count)
  }

  @Test
  fun `A large count is grouped as the locale writes numbers`() = scenario {
    m Given "a genre with 1234 games"

    m When "the header's count is worked out in English and in German"
    val english = gamesCount(appCount = 1234, locale = Locale.US)
    val german = gamesCount(appCount = 1234, locale = Locale.GERMANY)

    m Then "each groups the thousands its own way"
    assertEquals(GamesCount(quantity = 1234, formatted = "1,234"), english)
    assertEquals(GamesCount(quantity = 1234, formatted = "1.234"), german)
  }

  @Test
  fun `The categories screen is opened by the route it has today`() = scenario {
    m Given "the entries that open the categories screen: the bottom bar and a row's See all"

    m When "their routes are built"
    val bottomBar = buildAllCategoriesRoute()
    val seeAll = buildAllCategoriesRoute("Categories")

    m Then "they are today's, whatever the arm: the screen draws its own arm"
    assertEquals("allCategories", bottomBar)
    assertEquals("allCategories?title=Categories", seeAll)
  }

  private val categoriesTab = AnalyticsUIContext(
    currentScreen = "SeeAll",
    previousScreen = null,
    bundleMeta = BundleMeta("categories-more", "app"),
    searchMeta = null,
    itemPosition = null,
    isApkfy = false,
    experiment = "browse_categories:two_columns",
  )

  @Test
  fun `A genre picked on the screen reports as the category screen opened from the grid`() =
    scenario {
      m Given "the categories screen as the bottom bar opens it"

      m When "the third genre is picked and its list reports a download"
      val list = categoriesTab.forGenreList(selectedIndex = 2)

      m Then "it reports what a tap on the third tile of the grid led to"
      assertEquals(
        categoriesTab.copy(
          currentScreen = "CategoryView",
          previousScreen = "SeeAll",
          itemPosition = 2
        ),
        list
      )
      m And "the bundle meta and the arm stay those of the screen"
      assertEquals(BundleMeta("categories-more", "app"), list.bundleMeta)
      assertEquals("browse_categories:two_columns", list.experiment)
    }

  @Test
  fun `The genre shown before any is picked reports as the first tile of the grid`() =
    scenario {
      m Given "the categories tab of the home, where the screen before is the home"
      val homeTab = categoriesTab.copy(currentScreen = "Home", homeTab = "Categories")

      m When "the list of the first genre reports a download"
      val list = homeTab.forGenreList(selectedIndex = 0)

      m Then "it reports the category screen the first tile of that grid opens"
      assertEquals(
        homeTab.copy(currentScreen = "CategoryView", previousScreen = "Home", itemPosition = 0),
        list
      )
    }
}
