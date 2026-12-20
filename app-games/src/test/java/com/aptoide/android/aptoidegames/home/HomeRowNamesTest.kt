package com.aptoide.android.aptoidegames.home

import cm.aptoide.pt.test.gherkin.scenario
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.junit.jupiter.params.provider.ValueSource

// The name of a row of the home, the same whether the home came from v7 (`apps-group-<name>`)
// or from the new services (`home-<name>`): what the experiments, the install source and the
// row ends find a row by.
internal class HomeRowNamesTest {

  @ParameterizedTest
  @CsvSource(
    "apps-group-trending, trending",
    "home-trending, trending",
    "apps-group-editors-choice, editors-choice",
    "home-editors-choice, editors-choice",
    "apps-group-just-arrived, just-arrived",
    "home-just-arrived, just-arrived",
    "apps-group-action-games, action-games",
    "home-idle-and-clicker-games, idle-and-clicker-games",
    "home-christmas-time, christmas-time",
    "apps-group-card-and-board-games, card-and-board-games",
    "home-card-and-board-games, card-and-board-games",
    "home-top-10-games, top-10-games",
  )
  fun `A row of either home is named by its tag without the prefix`(tag: String, name: String) =
    scenario {
      m Given "a row tagged $tag"
      m When "its name is asked"
      val named = homeRowName(tag)

      m Then "it is $name"
      assertEquals(name, named)
    }

  @ParameterizedTest
  @ValueSource(
    strings = [
      // promo cards, named by kind and place
      "home-card-news-1", "home-card-new_app-2", "home-card-event", "home-card-games",
      // sections the new home named by kind and place, for want of a slug
      "home-app_collection-3", "home-top_chart-2", "home-my_games-4",
      // the row of ads, on both homes
      "home-rtb-promo", "rtb-promo",
      // the module of the genres experiment
      GENRES_TAG,
      // offers to see all of a row are not rows
      "apps-group-trending-more", "home-trending-more",
      // a tag nested in a tag
      "home-apps-group-action-games", "home-home-trending",
      // tags of neither home, and what is no name
      "my-games", "editorial", "categories", "trending", "", "apps-group-", "home-",
      "apps-group-Action-games", "apps-group-sci_fi-games", "home--games", "home-trending-",
      " home-trending", "home-trending ", "HOME-trending",
    ]
  )
  fun `What is no row of a name has none`(tag: String) = scenario {
    m Given "the tag '$tag'"
    m When "its name is asked"
    val named = homeRowName(tag)

    m Then "it has none"
    assertNull(named)
  }

  @ParameterizedTest
  @CsvSource(
    "apps-group-trending-more, trending",
    "home-trending-more, trending",
    "apps-group-featured-appcoins-more, featured-appcoins",
    "home-featured-appcoins-more, featured-appcoins",
  )
  fun `An offer to see all of a row is of the row of that name`(tag: String, name: String) =
    scenario {
      m Given "the offer to see all tagged $tag"
      m When "the name of its row is asked"
      val named = seeAllRowName(tag)

      m Then "it is $name"
      assertEquals(name, named)
    }

  @ParameterizedTest
  @ValueSource(strings = ["home-app_collection-3-more", "home-rtb-promo-more", "-more", "more"])
  fun `An offer of a row with no name is of no name`(tag: String) = scenario {
    m Given "the offer to see all tagged '$tag'"
    m When "the name of its row is asked"
    val named = seeAllRowName(tag)

    m Then "there is none"
    assertNull(named)
  }

  @Test
  fun `The charts are the trending, top apps and top games rows`() = scenario {
    m Given "the names of the rows"
    m When "the charts among them are asked"
    val charts = CHART_ROWS

    m Then "they are the three charts"
    assertEquals(setOf("trending", "top-apps", "top-games"), charts)
  }
}
