package com.aptoide.android.aptoidegames.home

import cm.aptoide.pt.feature_apps.data.App
import cm.aptoide.pt.feature_apps.data.emptyApp
import cm.aptoide.pt.feature_home.domain.Bundle
import cm.aptoide.pt.feature_home.domain.BundleContent
import cm.aptoide.pt.feature_home.domain.Type
import cm.aptoide.pt.feature_home.domain.WidgetAction
import cm.aptoide.pt.feature_home.domain.WidgetActionType
import cm.aptoide.pt.test.gherkin.scenario
import com.aptoide.android.aptoidegames.feature_apps.presentation.isEditorsChoiceRow
import java.time.Instant
import java.time.LocalDate
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.junit.jupiter.params.provider.ValueSource

// The home experiments find their rows on a home of the new services as on one of v7: a row
// is found by its name, which is the same on both, and drawn as today's home draws it.
internal class NewServicesHomeRowsTest {

  private val apps = List(6) { emptyApp.copy(packageName = "app.$it") }

  // A row of v7: its tag, the type its layout gives, the apps read by its tag
  private fun oldRow(name: String, type: Type = Type.APP_GRID) =
    Bundle(title = name, actions = emptyList(), type = type, tag = "apps-group-$name")

  // A row of the new services, as their home is mapped: the section's name after `home-`,
  // the type its name or its kind gives, and the apps it holds
  private fun newRow(name: String, type: Type = Type.APP_GRID) = Bundle(
    title = name,
    actions = emptyList(),
    type = type,
    tag = "home-$name",
    content = BundleContent.Apps(apps),
  )

  @ParameterizedTest
  @ValueSource(strings = ["trending", "top-apps", "top-games"])
  fun `A chart is a chart row on both homes`(name: String) = scenario {
    m Given "the $name grid of a home of v7 and of one of the new services"
    val rows = listOf(oldRow(name), newRow(name))

    m When "each is asked whether it is a chart row"
    val charts = rows.map { it.isChartRow() }

    m Then "both are"
    assertEquals(listOf(true, true), charts)
  }

  @ParameterizedTest
  @ValueSource(
    strings = [
      "editors-choice", "just-arrived", "action-games", "christmas-time", "app_collection-3",
    ]
  )
  fun `A grid of another name is no chart row on a home of the new services`(name: String) =
    scenario {
      m Given "the $name grid of a home of the new services"
      val row = newRow(name)

      m When "it is asked whether it is a chart row"
      val chart = row.isChartRow()

      m Then "it is not"
      assertFalse(chart)
    }

  @Test
  fun `A chart the new services draw as a carousel is no chart row`() = scenario {
    m Given "a trending row of the new services drawn as a carousel"
    val row = newRow(TRENDING_ROW, Type.CAROUSEL)

    m When "it is asked whether it is a chart row"
    val chart = row.isChartRow()

    m Then "it is not: the ranked columns replace a grid"
    assertFalse(chart)
  }

  @Test
  fun `Just Arrived is the row on both homes`() = scenario {
    m Given "the Just Arrived large carousel of a home of v7 and of one of the new services"
    val rows = listOf(
      oldRow(JUST_ARRIVED_ROW, Type.CAROUSEL_LARGE),
      newRow(JUST_ARRIVED_ROW, Type.CAROUSEL_LARGE),
    )

    m When "each is asked whether it is the Just Arrived row"
    val found = rows.map { it.isJustArrivedRow() }

    m Then "both are"
    assertEquals(listOf(true, true), found)
  }

  @ParameterizedTest
  @CsvSource(
    "editors-choice, CAROUSEL_LARGE",
    "trending, CAROUSEL_LARGE",
    "just-arrived, APP_GRID",
    "just-arrived-more, CAROUSEL_LARGE",
  )
  fun `Another row of the new services is not Just Arrived`(name: String, type: Type) =
    scenario {
      m Given "the row $name of the new services drawn as $type"
      val row = newRow(name, type)

      m When "it is asked whether it is the Just Arrived row"
      val found = row.isJustArrivedRow()

      m Then "it is not"
      assertFalse(found)
    }

  @ParameterizedTest
  @ValueSource(strings = ["apps-group-editors-choice", "home-editors-choice"])
  fun `Editors' Choice is the row on both homes`(tag: String) = scenario {
    m Given "the row tagged $tag"
    m When "it is asked whether it is the Editor's Choice row"
    val found = isEditorsChoiceRow(tag)

    m Then "it is"
    assertTrue(found)
  }

  @ParameterizedTest
  @ValueSource(
    strings = [
      "home-trending", "home-editors-choice-more", "home-app_collection-1", "home-editorial",
      "apps-group-editors-choice-more",
    ]
  )
  fun `Another row is not Editors' Choice`(tag: String) = scenario {
    m Given "the row tagged $tag"
    m When "it is asked whether it is the Editor's Choice row"
    val found = isEditorsChoiceRow(tag)

    m Then "it is not"
    assertFalse(found)
  }

  @Test
  fun `The genres of a home of the new services are its curated genre rows`() = scenario {
    m Given "a home of the new services with the curated genres between other rows"
    val home = listOf(
      newRow(EDITORS_CHOICE_ROW, Type.CAROUSEL),
      newRow(TRENDING_ROW),
      newRow("simulation-games"),
      newRow("idle-and-clicker-games"),
      newRow("christmas-time"),
      newRow("mmorpgs-games"),
      newRow("action-games"),
      newRow("card-and-board-games"),
      newRow(FEATURED_APPCOINS_ROW),
    )

    m When "its genres are grouped"
    val grouped = home.groupGenres()

    m Then "the genres are the five genre rows, in the home's order"
    assertEquals(
      listOf("simulation", "idle-and-clicker", "mmorpgs", "action", "card-and-board"),
      grouped?.genres?.map { it.genreKey() },
    )
    m And "the selector's home has the module where the first genre was and keeps the others"
    assertEquals(
      listOf(
        "home-editors-choice", "home-trending", GENRES_TAG, "home-christmas-time",
        "home-featured-appcoins",
      ),
      grouped?.selectorBundles?.map { it.tag },
    )
  }

  @ParameterizedTest
  @ValueSource(strings = ["trending", "editors-choice", "app_collection-2-games", "card-games-1"])
  fun `A row with no genre name is no genre on a home of the new services`(
    name: String,
  ) = scenario {
    m Given "the row $name of the new services"
    val row = newRow(name)

    m When "its genre is read"
    val key = row.genreKey()

    m Then "it has none"
    assertNull(key)
  }

  @ParameterizedTest
  @CsvSource("2048-games, 2048", "match-3-games, match-3", "top-10-games, top-10")
  fun `A genre named with a number is one on both homes, as it was on v7`(
    name: String,
    genre: String,
  ) = scenario {
    m Given "the row $name of a home of v7 and of one of the new services"
    val rows = listOf(oldRow(name), newRow(name))

    m When "the genre of each is read"
    val keys = rows.map { it.genreKey() }

    m Then "both read $genre"
    assertEquals(listOf(genre, genre), keys)
  }

  @Test
  fun `The top games chart reads as a genre on both homes, as it does on v7`() = scenario {
    m Given "the top games grid of a home of v7 and of one of the new services"
    val rows = listOf(oldRow(TOP_GAMES_ROW), newRow(TOP_GAMES_ROW))

    m When "the genre of each is read"
    val keys = rows.map { it.genreKey() }

    m Then "both read as top, the genre today's home takes them for"
    assertEquals(listOf("top", "top"), keys)
  }

  @Test
  fun `The genres module is not a row named genres`() = scenario {
    m Given "the module the genres experiment puts in the list"
    val module = listOf(newRow("a-games"), newRow("b-games"), newRow("c-games"))
      .groupGenres()!!
      .selectorBundles
      .single()

    m When "it is asked what it is"
    val name = module.rowName
    val isModule = module.isGenresModule()

    m Then "it has no name, and it is the module"
    assertNull(name)
    assertTrue(isModule)
  }

  @Test
  fun `A section the curators named genres is a row and not the module`() = scenario {
    m Given "a section of the new services named genres, holding its apps"
    val row = newRow("genres")

    m When "it is asked whether it is the genres module"
    val isModule = row.isGenresModule()

    m Then "it is not"
    assertFalse(isModule)
  }

  @ParameterizedTest
  @ValueSource(
    strings = ["christmas-time", "looking-for-this", "featured-appcoins", "app_collection-3"]
  )
  fun `A themed grid of the new services is a collection row`(name: String) = scenario {
    m Given "the grid $name of a home of the new services"
    val row = newRow(name)

    m When "it is asked whether it is a collection row"
    val collection = row.isCollectionRow()

    m Then "it is"
    assertTrue(collection)
  }

  @ParameterizedTest
  @CsvSource(
    "trending, APP_GRID",
    "top-games, APP_GRID",
    "top-apps, APP_GRID",
    "editors-choice, APP_GRID",
    "editors-choice, CAROUSEL",
    "action-games, APP_GRID",
    "just-arrived, CAROUSEL_LARGE",
  )
  fun `A chart, Editors' Choice, a genre or Just Arrived of the new services is no collection`(
    name: String,
    type: Type,
  ) = scenario {
    m Given "the row $name of a home of the new services, drawn as $type"
    val row = newRow(name, type)

    m When "it is asked whether it is a collection row"
    val collection = row.isCollectionRow()

    m Then "it is not"
    assertFalse(collection)
  }

  @Test
  fun `A row ends on the day the config gives its name or either of its tags`() = scenario {
    m Given "row ends named by the old tag, by the new tag and by the name"
    val ends = mapOf(
      "apps-group-christmas-time" to LocalDate.parse("2026-12-31"),
      "home-holiday-events" to LocalDate.parse("2027-01-06"),
      "winter-sale" to LocalDate.parse("2027-01-15"),
    )

    m When "the rows of either home with those names are asked their last day"
    val christmas = listOf(oldRow("christmas-time"), newRow("christmas-time"))
      .map { it.seasonalEnd(ends) }
    val holidays = listOf(oldRow("holiday-events"), newRow("holiday-events"))
      .map { it.seasonalEnd(ends) }
    val winter = listOf(oldRow("winter-sale"), newRow("winter-sale"))
      .map { it.seasonalEnd(ends) }

    m Then "each row has its day on both homes"
    assertEquals(List(2) { LocalDate.parse("2026-12-31") }, christmas)
    assertEquals(List(2) { LocalDate.parse("2027-01-06") }, holidays)
    assertEquals(List(2) { LocalDate.parse("2027-01-15") }, winter)
  }

  @Test
  fun `The tag of a row wins over another entry for its name`() = scenario {
    m Given "row ends that give a row's name one day and its own tag another"
    val ends = mapOf(
      "christmas-time" to LocalDate.parse("2026-12-24"),
      "home-christmas-time" to LocalDate.parse("2026-12-31"),
    )

    m When "the row of the new services and the one of v7 are asked their last day"
    val ofNew = newRow("christmas-time").seasonalEnd(ends)
    val ofOld = oldRow("christmas-time").seasonalEnd(ends)

    m Then "the new row has the day of its tag, the old one that of its name"
    assertEquals(LocalDate.parse("2026-12-31"), ofNew)
    assertEquals(LocalDate.parse("2026-12-24"), ofOld)
  }

  @ParameterizedTest
  @ValueSource(strings = ["home-app_collection-3", "home-card-news-1", GENRES_TAG])
  fun `A row with no name ends only by its full tag`(tag: String) = scenario {
    m Given "a row tagged $tag, with an end given for its tag"
    val row = newRow("x").copy(tag = tag)
    val ends = mapOf(tag to LocalDate.parse("2026-12-31"))

    m When "its last day is asked"
    val end = row.seasonalEnd(ends)

    m Then "it is the day of its tag"
    assertEquals(LocalDate.parse("2026-12-31"), end)
  }

  @Test
  fun `A row of no name is not dated by a bare word`() = scenario {
    m Given "an end given for the word genres"
    val ends = mapOf("genres" to LocalDate.parse("2026-12-31"))
    val module = listOf(newRow("a-games"), newRow("b-games"), newRow("c-games"))
      .groupGenres()!!
      .selectorBundles
      .single()

    m When "the genres module is asked its last day"
    val end = module.seasonalEnd(ends)

    m Then "it has none"
    assertNull(end)
  }

  @ParameterizedTest
  @ValueSource(strings = ["apps-group-hmd-controller", "home-hmd-controller"])
  fun `The HMD controller row is found on both homes`(tag: String) = scenario {
    m Given "the row tagged $tag"
    val row = newRow("x").copy(tag = tag)

    m When "it is asked whether it is the HMD controller row"
    val found = row.isHmdControllerRow()

    m Then "it is"
    assertTrue(found)
  }

  @Test
  fun `An app of the new services is dated by the day it was first released`() = scenario {
    m Given "an app of a row of the new services: no v7 date added, a day of first release"
    val app: App = emptyApp.copy(releaseDate = null, firstReleasedAt = "2026-12-15")

    m When "its label in the dated arm is asked on the 18th at noon"
    val label = newLabel(addedDaysAgo(app.addedDate(), Instant.parse("2026-12-18T12:00:00Z")))

    m Then "it is new three days ago"
    assertEquals(NewLabel.DaysAgo(3), label)
  }

  @Test
  fun `An app of v7 is dated by its date added`() = scenario {
    m Given "an app of v7 with its date added"
    val app = emptyApp.copy(releaseDate = "2026-12-17 10:00:00", firstReleasedAt = null)

    m When "its date added is asked"
    val added = app.addedDate()

    m Then "it is the v7 date"
    assertEquals("2026-12-17 10:00:00", added)
  }

  @Test
  fun `An app with no date of either kind has no label`() = scenario {
    m Given "an app with no date added and no day of first release"
    val app = emptyApp.copy(releaseDate = null, firstReleasedAt = null)

    m When "its label is asked"
    val label = newLabel(addedDaysAgo(app.addedDate(), Instant.parse("2026-12-18T12:00:00Z")))

    m Then "there is none"
    assertNull(label)
  }

  @Test
  fun `See All of a genre of v7 reads the row's own list`() = scenario {
    m Given "a genre row of v7, which reads its apps by its tag"
    val row = oldRow("action-games")

    m When "where its See All leads is asked"
    val seeAll = row.genreSeeAllTag()

    m Then "it is the row's tag, as today"
    assertEquals("apps-group-action-games", seeAll)
  }

  @Test
  fun `See All of a genre of the new services reads the rest of its list`() = scenario {
    m Given "a genre row of the new services that offers the rest of its collection"
    val row = newRow("action-games").copy(
      actions = listOf(
        WidgetAction(
          type = WidgetActionType.BUTTON,
          tag = "home-action-games-more",
          url = "newservices/listApps/collection=action-games",
        )
      )
    )

    m When "where its See All leads is asked"
    val seeAll = row.genreSeeAllTag()

    m Then "it is the offer of the row, whose list the new services keep"
    assertEquals("home-action-games-more", seeAll)
  }

  @Test
  fun `A genre of the new services with no more to show has no See All`() = scenario {
    m Given "a genre row of the new services that offers nothing more"
    val row = newRow("action-games")

    m When "where its See All leads is asked"
    val seeAll = row.genreSeeAllTag()

    m Then "nowhere: there is no list to read by its tag"
    assertNull(seeAll)
  }
}
