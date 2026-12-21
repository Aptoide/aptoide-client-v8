package com.aptoide.android.aptoidegames.search.presentation

import cm.aptoide.pt.feature_categories.domain.Category
import cm.aptoide.pt.test.gherkin.scenario
import com.aptoide.android.aptoidegames.analytics.AnalyticsSender
import com.aptoide.android.aptoidegames.analytics.GenericAnalytics
import com.aptoide.android.aptoidegames.analytics.dto.AnalyticsUIContext
import com.aptoide.android.aptoidegames.analytics.dto.SearchMeta
import com.aptoide.android.aptoidegames.analytics.presentation.withSearchMeta
import com.aptoide.android.aptoidegames.categories.analytics.CategoriesAnalytics
import com.aptoide.android.aptoidegames.experiments.declaredExperiments
import com.aptoide.android.aptoidegames.experiments.searchCategory
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.net.URLDecoder

// The results of a search for a genre: which genre a search means, which arm shows the
// shortcut to it, and what a tap on the shortcut reports and opens.
internal class SearchCategoryTest {

  // The categories of Aptoide Games in production, in the order the app lists them
  private val production = listOf(
    "action" to "Action",
    "adventure" to "Adventure",
    "arcade" to "Arcade",
    "board" to "Board",
    "card" to "Card",
    "cards-casino" to "Cards & Casino",
    "casino" to "Casino",
    "casual" to "Casual",
    "educational" to "Educational",
    "music" to "Music",
    "puzzle" to "Puzzle",
    "racing" to "Racing",
    "role-playing" to "Role Playing",
    "role-playing-games" to "Role playing Games",
    "simulation" to "Simulation",
    "sports-games" to "Sports Games",
    "strategy" to "Strategy",
    "trivia" to "Trivia",
    "word" to "Word",
  ).mapIndexed { index, (name, title) ->
    Category(id = index.toLong(), name = name, title = title)
  }

  private fun named(name: String): Category = production.single { it.name == name }

  private fun namesFor(vararg terms: String): List<String?> =
    terms.map { categoryFor(it, production)?.name }

  @Test
  fun `The experiment is declared with today's results as control and the shortcut as the other`() =
    scenario {
      m Given "the experiments this build can run"
      m When "the search category one is looked up"
      val experiment = declaredExperiments.singleOrNull { it.key == "search_category" }

      m Then "it is the one declared, with two arms and today's results as the control"
      assertEquals(searchCategory, experiment)
      assertEquals(listOf("none", SEARCH_CATEGORY_SHORTCUT), searchCategory.arms)
      assertEquals("none", searchCategory.control)
      assertEquals("exp_search_category", searchCategory.configKey)
    }

  @Test
  fun `Only the shortcut arm shows the shortcut, and an arm this build does not know is control`() =
    scenario {
      m Given "the arms a slot can be handed"
      val arms = listOf("shortcut", "none", "chips", "")

      m When "each is asked whether it shows the shortcut"
      val shows = arms.map(::showsCategoryShortcut)

      m Then "only the shortcut arm does"
      assertEquals(listOf(true, false, false, false), shows)
    }

  @Test
  fun `A search matches a genre whatever its case, accents, hyphens, ampersands and spaces`() =
    scenario {
      m Given "searches for genres written in many ways"
      val terms = arrayOf(
        "RACING",
        "  Racing  ",
        "árcade",
        "Puzzlé",
        "role-playing",
        "role_playing",
        "Role   Playing",
        "cards & casino",
        "cards&casino",
        "Cards-Casino",
      )

      m When "the genre each means is looked up"
      val names = namesFor(*terms)

      m Then "each means its genre"
      assertEquals(
        listOf(
          "racing",
          "racing",
          "arcade",
          "puzzle",
          "role-playing",
          "role-playing",
          "role-playing",
          "cards-casino",
          "cards-casino",
          "cards-casino",
        ),
        names,
      )
    }

  @Test
  fun `A generic word for games is left out at the end of a search`() = scenario {
    m Given "a genre followed by each of the generic words"
    val terms = arrayOf("racing games", "racing game", "puzzle apps", "puzzle app")

    m When "the genre each means is looked up"
    val names = namesFor(*terms)

    m Then "each means the genre"
    assertEquals(listOf("racing", "racing", "puzzle", "puzzle"), names)
  }

  @Test
  fun `A generic word for games is left out at the start of a search`() = scenario {
    m Given "a genre after each of the generic words, in Spanish, Portuguese and French"
    val terms = arrayOf(
      "juegos de puzzle",
      "juego de puzzle",
      "juegos puzzle",
      "jogos de puzzle",
      "jogo de puzzle",
      "jogos puzzle",
      "jeux de puzzle",
      "jeu de puzzle",
      "jeux puzzle",
    )

    m When "the genre each means is looked up"
    val names = namesFor(*terms)

    m Then "each means the genre"
    assertEquals(List(terms.size) { "puzzle" }, names)
  }

  @Test
  fun `The Arabic word for games is left out in both its spellings`() = scenario {
    m Given "a genre after the Arabic word for games, without and with the hamza"
    val terms = arrayOf("العاب puzzle", "ألعاب puzzle")

    m When "the genre each means is looked up"
    val names = namesFor(*terms)

    m Then "both mean the genre"
    assertEquals(listOf("puzzle", "puzzle"), names)
  }

  @Test
  fun `A generic word alone, or a genre with a generic word in its middle, means no genre`() =
    scenario {
      m Given "searches that are a generic word only, or hold one inside"
      val terms = arrayOf(
        "games", "game", "apps", "juegos", "jeux", "jogos", "juegos de", "العاب",
      )

      m When "the genre each means is looked up"
      val names = namesFor(*terms)

      m Then "none means a genre"
      assertEquals(List(terms.size) { null }, names)
      m And "a generic word is only left out at an end"
      assertNull(categoryFor("racing games puzzle", production))
    }

  @Test
  fun `Only one generic word is left out`() = scenario {
    m Given "a genre between two generic words"
    val term = "jeux de racing games"

    m When "the genre it means is looked up"
    val category = categoryFor(term, production)

    m Then "it means none: one word is left out, and the other stays"
    assertNull(category)
  }

  @Test
  fun `A genre is found by its title or by its name`() = scenario {
    m Given "genres whose title and name differ"
    val genres = listOf(
      Category(id = 1, name = "sports-games", title = "Desportos"),
      Category(id = 2, name = "role-playing", title = "RPG"),
    )

    m When "they are searched by their title and by their name"
    val found = listOf("desportos", "sports games", "rpg", "role playing")
      .map { categoryFor(it, genres)?.id }

    m Then "each search finds its genre"
    assertEquals(listOf(1L, 1L, 2L, 2L), found)
  }

  @Test
  fun `The two role playing genres are told apart`() = scenario {
    m Given "the production genres, Role Playing first, then Role playing Games"
    m When "role playing and role playing games are searched"
    val names = namesFor("role playing", "role playing games", "role-playing-games")

    m Then "the first means Role Playing, the others Role playing Games, before games is dropped"
    assertEquals(listOf("role-playing", "role-playing-games", "role-playing-games"), names)
  }

  @Test
  fun `A search is first matched as it is, then without its generic word`() = scenario {
    m Given "a search that is a genre's name with its generic word"
    m When "sports games is searched"
    val category = categoryFor("sports games", production)

    m Then "it means the genre named sports-games"
    assertEquals(named("sports-games"), category)
  }

  @Test
  fun `The words of the table mean their genre when the app lists it`() = scenario {
    m Given "each word of the table"
    val words = arrayOf(
      "chess", "ludo", "slot", "slots", "poker", "cards", "football", "soccer", "sports",
      "simulator", "bus simulator", "rpg",
    )

    m When "the genre each means is looked up among the production genres"
    val names = namesFor(*words)

    m Then "each means its genre"
    assertEquals(
      listOf(
        "board", "board", "casino", "casino", "card", "card", "sports-games", "sports-games",
        "sports-games", "simulation", "simulation", "role-playing",
      ),
      names,
    )
    m And "a word is tried without its generic word as well"
    assertEquals(named("board"), categoryFor("chess games", production))
    assertEquals(named("sports-games"), categoryFor("jogos de football", production))
  }

  @Test
  fun `The words of the table mean nothing when the app does not list their genre`() =
    scenario {
      m Given "each word of the table, and the genres without the one it means"
      val words = mapOf(
        "chess" to "board",
        "ludo" to "board",
        "slot" to "casino",
        "slots" to "casino",
        "poker" to "card",
        "cards" to "card",
        "football" to "sports-games",
        "soccer" to "sports-games",
        "sports" to "sports-games",
        "simulator" to "simulation",
        "bus simulator" to "simulation",
        "rpg" to "role-playing",
      )

      m When "the genre each means is looked up without its own"
      val found = words.map { (word, name) ->
        categoryFor(word, production.filterNot { it.name == name })
      }

      m Then "none means a genre"
      assertEquals(List(words.size) { null }, found)
    }

  @Test
  fun `A genre whose title is two characters long is matched`() = scenario {
    m Given "the genres as a phone in Chinese lists them, Racing being two characters"
    val listed = listOf(
      Category(id = 1, name = "action", title = "\u52a8\u4f5c"),
      Category(id = 2, name = "racing", title = "\u8d5b\u8f66"),
    )

    m When "those two characters are searched"
    val found = categoryFor("\u8d5b\u8f66", listed)

    m Then "the search means Racing"
    assertEquals("racing", found?.name)
  }

  @Test
  fun `Marks that are not seen and spaces of other kinds do not hide a genre`() = scenario {
    m Given "searches with a right-to-left mark, a left-to-right mark, a zero-width space, " +
      "a no-break space and an ideographic space"
    val terms = arrayOf(
      "racing\u200f",
      "\u200eracing",
      "rac\u200bing",
      "racing\u00a0games",
      "cards\u3000casino",
    )

    m When "the genre each means is looked up"
    val names = namesFor(*terms)

    m Then "each means its genre"
    assertEquals(listOf("racing", "racing", "racing", "racing", "cards-casino"), names)
  }

  @Test
  fun `A search of nothing but marks and separators means no genre`() = scenario {
    m Given "searches that are empty once read"
    val terms = arrayOf("\u200f", " - ", "&", "\u00a0")

    m When "the genre each means is looked up"
    val names = namesFor(*terms)

    m Then "none means a genre"
    assertEquals(List(terms.size) { null }, names)
    m And "none means a genre whose title is empty once read either"
    val untitled = listOf(Category(id = 1, name = "x", title = "-"))
    assertEquals(List(terms.size) { null }, terms.map { categoryFor(it, untitled) })
  }

  @Test
  fun `Only a whole search equal to a genre means it`() = scenario {
    m Given "searches that hold a genre, are part of one or are empty"
    val terms = arrayOf("racing rivals", "car racing", "rac", "ra", "", "   ", "minecraft")

    m When "the genre each means is looked up"
    val names = namesFor(*terms)

    m Then "none means a genre"
    assertEquals(List(terms.size) { null }, names)
  }

  @Test
  fun `A search for a genre listed twice means the first of the list`() = scenario {
    m Given "two genres with the same title"
    val genres = listOf(
      Category(id = 1, name = "racing", title = "Racing"),
      Category(id = 2, name = "racing-2", title = "Racing"),
    )

    m When "racing is searched"
    val category = categoryFor("racing", genres)

    m Then "it means the first"
    assertEquals(1L, category?.id)
  }

  @Test
  fun `No genre is matched when there is none to match`() = scenario {
    m Given "genres that have not arrived"
    val none = emptyList<Category>()

    m When "racing is searched"
    val category = categoryFor("racing", none)

    m Then "it means no genre"
    assertNull(category)
  }

  @Test
  fun `A genre of the new services is found by its slug, though its name has its half`() =
    scenario {
      m Given "genres named by the half of the catalog and the slug, as the new services list"
      val genres = listOf(
        Category(id = 1, name = "games/strategy", title = "Estrategia"),
        Category(id = 2, name = "games/board", title = "Tabuleiro"),
      )

      m When "a search for the slug and one for a word of the table are matched"
      val bySlug = categoryFor("strategy games", genres)
      val byWord = categoryFor("chess", genres)

      m Then "each means its genre, as when the name was the slug"
      assertEquals(1L, bySlug?.id)
      assertEquals(2L, byWord?.id)
    }

  @Test
  fun `The genre's page opened from the shortcut keeps the search`() = scenario {
    m Given "the route of the page of the genre opened from the shortcut"
    val route = searchCategoryRoute(named("racing"))
    val searched = SearchMeta(
      insertedKeyword = "racing games",
      searchKeyword = "racing games",
      searchType = "manual",
    )

    m When "the screen adds the term it searched"
    val opened = route.withSearchMeta(searched)

    m Then "the route names the genre and the first place"
    assertTrue("itemPosition=0" in opened)
    assertTrue("Racing" in route && "racing" in route)
    m And "it carries the search, read back as it was once the navigation decodes it"
    val carried = opened.substringAfter("searchMeta=").substringBefore('&')
    assertEquals(searched, SearchMeta.fromString(URLDecoder.decode(carried, "UTF-8")))
  }

  @Test
  fun `A tap on the shortcut reports the genre at the first place and opens its page`() =
    scenario {
      m Given "the results screen of a search for racing"
      val events = mutableListOf<Pair<String, Map<String, Any?>?>>()
      val analytics = CategoriesAnalytics(
        GenericAnalytics(
          object : AnalyticsSender {
            override fun logEvent(name: String, params: Map<String, Any?>?) {
              events += name to params
            }
          }
        )
      )
      val context = AnalyticsUIContext.Empty.copy(
        currentScreen = "Search",
        bundleMeta = SEARCH_CATEGORY_META,
        itemPosition = 7,
      )
      val opened = mutableListOf<String>()

      m When "the shortcut is tapped"
      openSearchCategory(
        category = named("racing"),
        analyticsContext = context,
        categoriesAnalytics = analytics,
        navigate = { opened += it },
      )

      m Then "one category click is sent, for racing at the first place"
      assertEquals(listOf("category_clicked"), events.map { it.first })
      val params = events.single().second.orEmpty()
      assertEquals("racing", params["category"])
      assertEquals(0, params["item_position"])
      m And "the genre's page is opened"
      assertEquals(listOf(searchCategoryRoute(named("racing"))), opened)
    }
}
