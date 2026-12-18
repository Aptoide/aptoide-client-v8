package com.aptoide.android.aptoidegames.home

import cm.aptoide.pt.feature_apps.data.randomApp
import cm.aptoide.pt.feature_apps.presentation.AppsListUiState
import cm.aptoide.pt.feature_home.domain.Bundle
import cm.aptoide.pt.feature_home.domain.BundleContent
import cm.aptoide.pt.feature_home.domain.PromoDestination
import cm.aptoide.pt.feature_home.domain.Type
import cm.aptoide.pt.test.gherkin.scenario
import com.aptoide.android.aptoidegames.R
import com.aptoide.android.aptoidegames.experiments.declaredExperiments
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.junit.jupiter.params.provider.EnumSource
import org.junit.jupiter.params.provider.EnumSource.Mode.EXCLUDE
import org.junit.jupiter.params.provider.ValueSource

// The genres of the home: which rows are genres, the home of each arm, and how a chip is named
// and chosen.
internal class HomeGenresTest {

  private fun row(tag: String, type: Type = Type.APP_GRID) =
    Bundle(title = tag, actions = emptyList(), type = type, tag = tag)

  private fun genre(key: String, type: Type = Type.APP_GRID) = row("apps-group-$key-games", type)

  @Test
  fun `The experiment has today's rows as control and the selector as the other arm`() =
    scenario {
      m Given "the experiments this build can run"
      m When "the genres one is looked up"
      val experiment = declaredExperiments.single { it.key == "home_genres" }

      m Then "it has two arms and today's rows are the control"
      assertEquals(listOf("rows", GENRES_SELECTOR), experiment.arms)
      assertEquals("rows", experiment.control)
      assertEquals("exp_home_genres", experiment.configKey)
    }

  @ParameterizedTest
  @ValueSource(
    strings = [
      "apps-group-simulation-games", "apps-group-idle-and-clicker-games",
      "apps-group-mmorpgs-games", "apps-group-action-games", "apps-group-card-and-board-games",
      "apps-group-fantasy-games", "apps-group-strategy-games", "apps-group-horror-games",
      "apps-group-anime-inspired-games", "apps-group-casual-games", "apps-group-rpg-games",
      "apps-group-battle-royale-games",
    ]
  )
  fun `Every genre row of the production home is a genre`(tag: String) = scenario {
    m Given "a row of the production home with the tag $tag"
    val bundle = row(tag)

    m When "its genre is read"
    val key = bundle.genreKey()

    m Then "it is what the tag names between the group and the games"
    assertEquals(tag.removePrefix("apps-group-").removeSuffix("-games"), key)
  }

  @Test
  fun `A genre row is one that shows a list of apps`() = scenario {
    m Given "an action row as a grid, a carousel, a large carousel and as editorial"
    val types = listOf(Type.APP_GRID, Type.CAROUSEL, Type.CAROUSEL_LARGE, Type.EDITORIAL)

    m When "the genre of each is read"
    val keys = types.map { genre("action", it).genreKey() }

    m Then "the three lists of apps are the action genre and the editorial row is none"
    assertEquals(listOf("action", "action", "action", null), keys)
  }

  @ParameterizedTest
  @EnumSource(Type::class, names = ["APP_GRID", "CAROUSEL", "CAROUSEL_LARGE"], mode = EXCLUDE)
  fun `A row of any other kind is no genre, whatever its tag`(type: Type) = scenario {
    m Given "an action row drawn as $type"
    val bundle = genre("action", type)

    m When "its genre is read"
    val key = bundle.genreKey()

    m Then "it has none"
    assertNull(key)
  }

  @Test
  fun `A promo card is no genre, whatever its tag`() = scenario {
    m Given "a card of a home answered whole, with a genre's tag"
    val card = genre("action").copy(
      content = BundleContent.Promo(
        headline = "Play now",
        subtitle = null,
        image = null,
        leadsTo = PromoDestination.ToApp(randomApp),
      )
    )

    m When "its genre is read"
    val key = card.genreKey()

    m Then "it has none"
    assertNull(key)
  }

  @ParameterizedTest
  @ValueSource(
    strings = [
      "apps-group-trending", "apps-group-just-arrived", "apps-group-editors-choice",
      "apps-group-looking-for-this", "apps-group-featured-appcoins",
      "apps-group-appcoins-group-for-banner", "apps-group--games", "home-carousel-3-games",
      "home-apps-group-action-games", "apps-group-action-games-more", "apps-group-games",
      "apps-group-Action-games", "apps-group-sci_fi-games",
    ]
  )
  fun `A row that names no genre is not one`(tag: String) = scenario {
    m Given "a grid with the tag $tag"
    val bundle = row(tag)

    m When "its genre is read"
    val key = bundle.genreKey()

    m Then "it has none"
    assertNull(key)
  }

  @Test
  fun `The selector's home has the module where the first genre was and no other genre`() =
    scenario {
      m Given "a home with two rows, three genres and a row after them"
      val home = listOf(
        row("apps-group-editors-choice", Type.CAROUSEL),
        row("apps-group-trending"),
        genre("simulation"),
        genre("idle-and-clicker", Type.CAROUSEL_LARGE),
        genre("action"),
        row("apps-group-appcoins-group-for-banner"),
      )

      m When "its genres are grouped"
      val grouped = home.groupGenres()!!

      m Then "the genres are the three rows in the home's order"
      assertEquals(
        listOf("simulation", "idle-and-clicker", "action"),
        grouped.genres.map { it.genreKey() }
      )
      m And "the selector's home keeps every other row in order with the module in third place"
      assertEquals(
        listOf(
          "apps-group-editors-choice", "apps-group-trending", "home-genres",
          "apps-group-appcoins-group-for-banner",
        ),
        grouped.selectorBundles.map { it.tag }
      )
      m And "the module is a plain list of apps to the rest of the home, with no See All"
      val module = grouped.selectorBundles[2]
      assertEquals(Type.APP_GRID, module.type)
      assertEquals(false, module.hasMoreAction)
      assertEquals(home[2].timestamp, module.timestamp)
    }

  @Test
  fun `A genre the home repeats is one genre`() = scenario {
    m Given "a home that has the action row twice among its genres, and a row between"
    val home = listOf(
      genre("action"),
      genre("rpg"),
      row("apps-group-trending"),
      genre("action", Type.CAROUSEL_LARGE),
      genre("casual"),
    )

    m When "its genres are grouped"
    val grouped = home.groupGenres()!!

    m Then "each genre is there once, the first of its rows"
    assertEquals(listOf("action", "rpg", "casual"), grouped.genres.map { it.genreKey() })
    assertEquals(Type.APP_GRID, grouped.genres.first().type)
    m And "the selector's home has one module and none of the genre rows"
    assertEquals(
      listOf("home-genres", "apps-group-trending"),
      grouped.selectorBundles.map { it.tag }
    )
  }

  @Test
  fun `Two genres and one of them repeated are too few for a module`() = scenario {
    m Given "a home with the action row twice and one other genre"
    val home = listOf(genre("action"), genre("rpg"), genre("action"))

    m When "its genres are grouped"
    val grouped = home.groupGenres()

    m Then "there is no module"
    assertNull(grouped)
  }

  @Test
  fun `A home that ends with its genres has the module last`() = scenario {
    m Given "a home whose last three rows are genres"
    val home = listOf(row("apps-group-trending"), genre("action"), genre("rpg"), genre("casual"))

    m When "its genres are grouped"
    val grouped = home.groupGenres()!!

    m Then "the module is the last row"
    assertEquals(
      listOf("apps-group-trending", "home-genres"),
      grouped.selectorBundles.map { it.tag }
    )
  }

  @Test
  fun `Genres apart from each other are gathered where the first one was`() = scenario {
    m Given "a home whose three genres have other rows between them"
    val home = listOf(
      row("apps-group-trending"),
      genre("rpg"),
      row("apps-group-just-arrived", Type.CAROUSEL_LARGE),
      genre("horror"),
      row("my-games", Type.MY_GAMES),
      genre("casual"),
    )

    m When "its genres are grouped"
    val grouped = home.groupGenres()!!

    m Then "the module is in second place and the rows between the genres stay in order"
    assertEquals(
      listOf("apps-group-trending", GENRES_TAG, "apps-group-just-arrived", "my-games"),
      grouped.selectorBundles.map { it.tag }
    )
    m And "the genres are the three, in the home's order"
    assertEquals(listOf("rpg", "horror", "casual"), grouped.genres.map { it.genreKey() })
  }

  @Test
  fun `A home with fewer than three genres has no module`() = scenario {
    m Given "a home with two genres, and one with none"
    val two = listOf(row("apps-group-trending"), genre("action"), genre("rpg"))
    val none = listOf(row("home-carousel-0"), row("home-grid-1"))

    m When "their genres are grouped"
    val groupedTwo = two.groupGenres()
    val groupedNone = none.groupGenres()

    m Then "neither has a grouping"
    assertNull(groupedTwo)
    assertNull(groupedNone)
  }

  @Test
  fun `A genre the app has a word for is named by it, another by its key`() = scenario {
    m Given "a genre the app names, one of two words and one the app does not know"
    val keys = listOf("card-and-board", "action", "tower-defense", "racing")

    m When "their names are chosen"
    val names = keys.map { genreName(it) }

    m Then "the known ones are their strings and the others their keys made readable"
    assertEquals(
      listOf(
        GenreName.Known(R.string.home_genre_card_and_board),
        GenreName.Known(R.string.home_genre_action),
        GenreName.Made("Tower Defense"),
        GenreName.Made("Racing"),
      ),
      names
    )
  }

  @ParameterizedTest
  @CsvSource(
    "simulation, home_genre_simulation", "idle-and-clicker, home_genre_idle_and_clicker",
    "mmorpgs, home_genre_mmorpgs", "action, home_genre_action",
    "card-and-board, home_genre_card_and_board", "fantasy, home_genre_fantasy",
    "strategy, home_genre_strategy", "horror, home_genre_horror",
    "anime-inspired, home_genre_anime_inspired", "casual, home_genre_casual",
    "rpg, home_genre_rpg", "battle-royale, home_genre_battle_royale",
  )
  fun `Each genre of the production home is named by its own string`(
    key: String,
    string: String,
  ) = scenario {
    m Given "the genre $key"
    m When "its name is chosen"
    val name = genreName(key)

    m Then "it is the string $string"
    val expected = R.string::class.java.getField(string).getInt(null)
    assertEquals(GenreName.Known(expected), name)
  }

  @ParameterizedTest
  @CsvSource("a, A", "sci-fi-2, Sci Fi 2", "video-games, Video Games")
  fun `A genre the app has no word for is named by its key made readable`(
    key: String,
    made: String,
  ) = scenario {
    m Given "the genre $key, which the app has no string for"
    m When "its name is chosen"
    val name = genreName(key)

    m Then "it is $made"
    assertEquals(GenreName.Made(made), name)
  }

  @Test
  fun `Every genre of the production home has a word of its own`() = scenario {
    m Given "the twelve genres of the production home"
    val keys = listOf(
      "simulation", "idle-and-clicker", "mmorpgs", "action", "card-and-board", "fantasy",
      "strategy", "horror", "anime-inspired", "casual", "rpg", "battle-royale",
    )

    m When "their names are chosen"
    val names = keys.map { genreName(it) }

    m Then "each is a string of the app, a different one each"
    assertEquals(12, names.filterIsInstance<GenreName.Known>().map { it.res }.distinct().size)
  }

  @Test
  fun `The chosen genre is kept, and a refresh that drops it falls back to the first`() =
    scenario {
      m Given "three genres, then a refreshed home without the one that was chosen"
      val genres = listOf(genre("action"), genre("rpg"), genre("horror"))
      val refreshed = listOf(genre("casual"), genre("action"), genre("horror"))

      m When "the chosen genre is looked up in each"
      val kept = genres.selectedGenre("rpg")
      val dropped = refreshed.selectedGenre("rpg")
      val none = genres.selectedGenre(null)

      m Then "the chosen one is kept while it is there"
      assertEquals("rpg", kept.genreKey())
      m And "the first genre is chosen when it is gone or nothing was chosen"
      assertEquals("casual", dropped.genreKey())
      assertEquals("action", none.genreKey())
    }

  @Test
  fun `A chip cut by an edge of its row is scrolled into view, a whole one is not`() = scenario {
    m Given "a row of chips that shows from 0 to 300"
    val start = 0
    val end = 300

    m When "a chip cut on the right, one cut on the left and a whole one are chosen"
    val right = chipScrollDelta(start = 260, end = 340, visibleStart = start, visibleEnd = end)
    val left = chipScrollDelta(start = -30, end = 50, visibleStart = start, visibleEnd = end)
    val whole = chipScrollDelta(start = 100, end = 180, visibleStart = start, visibleEnd = end)

    m Then "the row moves by what is cut, forward or back, and not for the whole one"
    assertEquals(40, right)
    assertEquals(-30, left)
    assertEquals(0, whole)
  }

  @Test
  fun `The module counts as seen while its apps are read and once they show, as a row does`() =
    scenario {
      m Given "the module on screen, as a genre row of today's home would be"
      m When "the chosen genre's apps are being read, and when they show"
      val whileRead = AppsListUiState.Loading.countsAsSeen()
      val whenShown = AppsListUiState.Idle(listOf(randomApp)).countsAsSeen()

      m Then "both count, as the row counts under its spinner and with its apps"
      assertTrue(whileRead)
      assertTrue(whenShown)
    }

  @Test
  fun `The module does not count as seen when its genre has no apps or cannot be read`() =
    scenario {
      m Given "the states in which a genre row of today's home draws nothing"
      val drawsNothing =
        listOf(AppsListUiState.Empty, AppsListUiState.Error, AppsListUiState.NoConnection)

      m When "the module is on screen in each of them"
      val counted = drawsNothing.filter { it.countsAsSeen() }

      m Then "none counts"
      assertEquals(emptyList<AppsListUiState>(), counted)
    }
}
