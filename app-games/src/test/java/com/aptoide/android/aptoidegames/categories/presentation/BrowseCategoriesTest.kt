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
import java.net.URLDecoder
import java.util.Locale

// The categories screen in two columns: which genre it shows, the count over its games, the
// route that opens it on a genre, where each entry leads per arm, and what a download reports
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
  fun `The screen opened from the tab shows the first genre`() = scenario {
    m Given "a list of genres, nothing picked and no genre in the route"

    m When "the genre to show is chosen"
    val selected = genres.selectedGenre(saved = null, openedWith = null)

    m Then "it is the first"
    assertEquals(action, selected)
  }

  @Test
  fun `The screen opened on a genre shows that genre`() = scenario {
    m Given "a route naming the third genre"

    m When "the genre to show is chosen"
    val selected = genres.selectedGenre(saved = null, openedWith = "racing")

    m Then "it is the one named"
    assertEquals(racing, selected)
  }

  @Test
  fun `A genre the user picked wins over the route, after rotation or a trip away`() =
    scenario {
      m Given "a screen opened on racing where the user then picked puzzle"

      m When "the genre to show is chosen again"
      val selected = genres.selectedGenre(saved = "puzzle", openedWith = "racing")

      m Then "it is the one picked"
      assertEquals(puzzle, selected)
    }

  @Test
  fun `A genre that does not exist falls back to the first`() = scenario {
    m Given "a route and a saved pick naming genres the list does not have"

    m When "the genre to show is chosen"
    val fromRoute = genres.selectedGenre(saved = null, openedWith = "strategy")
    val fromBoth = genres.selectedGenre(saved = "gone", openedWith = "strategy")

    m Then "the first genre is shown"
    assertEquals(action, fromRoute)
    assertEquals(action, fromBoth)
    m And "an empty list has no genre to show"
    assertNull(emptyList<Category>().selectedGenre(saved = null, openedWith = "action"))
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
  fun `The categories screen opened on a genre names it in its route`() = scenario {
    m Given "a genre slug, and one with characters a route gives a meaning to"

    m When "the route of the categories screen is built with each"
    val plain = buildAllCategoriesRoute(genre = "role-playing")
    val titled = buildAllCategoriesRoute(categoriesBundleTitle = "Categories", genre = "action")
    val odd = buildAllCategoriesRoute(categoriesBundleTitle = "Fun & Games", genre = "a&b=c?d")

    m Then "the genre travels as one argument and reads back whole"
    assertEquals("allCategories?genre=role-playing", plain)
    assertEquals("allCategories?title=Categories&genre=action", titled)
    val arguments = odd.substringAfter("?").split("&").associate {
      it.substringBefore("=") to URLDecoder.decode(it.substringAfter("="), "UTF-8")
    }
    assertEquals(mapOf("title" to "Fun & Games", "genre" to "a&b=c?d"), arguments)
    m And "without a genre the route is today's"
    assertEquals("allCategories", buildAllCategoriesRoute())
    assertEquals("allCategories?title=Categories", buildAllCategoriesRoute("Categories"))
  }

  @Test
  fun `In control every entry opens what it opens today`() = scenario {
    m Given "the entries of the home and of the grid"
    val all = CategoriesEntry.All(title = "Categories")
    val one = CategoriesEntry.One(title = "Action", name = "action", rowTitle = "Categories")

    m When "a user in control, or one whose arm is not decided yet, follows them"
    val routes = listOf("grid", null).map { arm -> all.route(arm) to one.route(arm) }

    m Then "See all opens the categories screen and a genre opens its own screen"
    routes.forEach { (allRoute, oneRoute) ->
      assertEquals("allCategories?title=Categories", allRoute)
      assertEquals("category/Action/action", oneRoute)
    }
  }

  @Test
  fun `In two columns a genre opens the categories screen with it picked`() = scenario {
    m Given "the entries of the home and of the grid"
    val all = CategoriesEntry.All(title = "Categories")
    val one = CategoriesEntry.One(title = "Action", name = "action", rowTitle = "Categories")

    m When "a user in two columns follows them"
    val allRoute = all.route(TWO_COLUMNS)
    val oneRoute = one.route(TWO_COLUMNS)

    m Then "See all opens the categories screen as in control"
    assertEquals("allCategories?title=Categories", allRoute)
    m And "a genre opens the categories screen on that genre, under the row's title"
    assertEquals("allCategories?title=Categories&genre=action", oneRoute)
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
      val list = categoriesTab.forGenreList(selectedIndex = 2, openedWith = false)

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
  fun `The genre a home tile opened reports as the category screen the tile opened`() =
    scenario {
      m Given "the categories screen opened from the fourth tile of a home row"
      val fromHome = categoriesTab.copy(
        previousScreen = "Home",
        bundleMeta = BundleMeta("categories-row", "v7"),
        itemPosition = 3,
        homeTab = "ForYou"
      )

      m When "the list of that genre, ninth in the rail, reports a download"
      val list = fromHome.forGenreList(selectedIndex = 8, openedWith = true)

      m Then "it reports what the tile's own category screen reported"
      assertEquals(fromHome.copy(currentScreen = "CategoryView"), list)
    }
}
