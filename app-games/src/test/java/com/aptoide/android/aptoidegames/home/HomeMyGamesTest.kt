package com.aptoide.android.aptoidegames.home

import cm.aptoide.pt.feature_apps.data.MyGamesApp
import cm.aptoide.pt.feature_apps.data.randomApp
import cm.aptoide.pt.feature_home.domain.Bundle
import cm.aptoide.pt.feature_home.domain.BundleContent
import cm.aptoide.pt.feature_home.domain.PromoDestination
import cm.aptoide.pt.feature_home.domain.Type
import cm.aptoide.pt.test.gherkin.scenario
import com.aptoide.android.aptoidegames.experiments.declaredExperiments
import com.aptoide.android.aptoidegames.experiments.homeMyGames
import com.aptoide.android.aptoidegames.feature_apps.presentation.MyGamesBundleUiState
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.EnumSource
import org.junit.jupiter.params.provider.EnumSource.Mode.EXCLUDE

// The My Games row of the home: which row it is, and what the thin strip draws in each state
// of the installed games.
internal class HomeMyGamesTest {

  private fun row(type: Type = Type.MY_GAMES) =
    Bundle(title = "My Games", actions = emptyList(), type = type, tag = "my-games")

  @Test
  fun `The experiment has today's block as control and the strip as the other arm`() =
    scenario {
      m Given "the experiments this build can run"
      m When "the My Games one is looked up"
      val experiment = declaredExperiments.firstOrNull { it.key == "home_my_games" }

      m Then "it is the declared one, with two arms and today's block as the control"
      assertEquals(homeMyGames, experiment)
      m And "its arms are tall and strip"
      assertEquals(listOf("tall", MY_GAMES_STRIP), experiment?.arms)
      m And "tall is the control, read from its config key"
      assertEquals("tall", experiment?.control)
      assertEquals("exp_home_my_games", experiment?.configKey)
    }

  @Test
  fun `The My Games row is caught`() = scenario {
    m Given "the My Games row of the home"
    val bundle = row()

    m When "it is asked whether it is the My Games row"
    val isRow = bundle.isMyGamesRow()

    m Then "it is"
    assertTrue(isRow)
  }

  @ParameterizedTest
  @EnumSource(Type::class, names = ["MY_GAMES"], mode = EXCLUDE)
  fun `A row of another type is not the My Games row`(type: Type) = scenario {
    m Given "a row drawn as $type"
    val bundle = row(type)

    m When "it is asked whether it is the My Games row"
    val isRow = bundle.isMyGamesRow()

    m Then "it is not"
    assertFalse(isRow)
  }

  @Test
  fun `A promo card of the My Games type is not the row`() = scenario {
    m Given "a card of a home answered whole, of the My Games type"
    val card = row().copy(
      content = BundleContent.Promo(
        headline = "Play now",
        subtitle = null,
        image = null,
        leadsTo = PromoDestination.ToApp(randomApp),
      )
    )

    m When "it is asked whether it is the My Games row"
    val isRow = card.isMyGamesRow()

    m Then "it is not"
    assertFalse(isRow)
  }

  @Test
  fun `With games installed the strip draws the band with the same games in the same order`() =
    scenario {
      m Given "three installed games, as today's list has them"
      val games = listOf(
        MyGamesApp("Zeta", "com.zeta", "1.0"),
        MyGamesApp("Alpha", "com.alpha", null),
        MyGamesApp("Mid", "com.mid", "2.0"),
      )

      m When "the strip is asked what it draws"
      val shows = stripShows(MyGamesBundleUiState.AppsList(games))

      m Then "it draws the band with those games, in that order, none left out"
      assertEquals(StripContent.Band(games), shows)
    }

  @Test
  fun `While the games are read the strip holds the band's place empty`() = scenario {
    m Given "the installed games not read yet"
    val state = MyGamesBundleUiState.Loading

    m When "the strip is asked what it draws"
    val shows = stripShows(state)

    m Then "it draws the empty placeholder of the band's height"
    assertEquals(StripContent.Placeholder, shows)
  }

  @Test
  fun `With no game installed the strip draws nothing`() = scenario {
    m Given "no installed game"
    val state = MyGamesBundleUiState.Empty

    m When "the strip is asked what it draws"
    val shows = stripShows(state)

    m Then "it draws nothing"
    assertEquals(StripContent.Hidden, shows)
  }

  @Test
  fun `The parts of the band add up to its height`() = scenario {
    m Given "the band's top space, title line, gap, icons and the space under them"
    val parts = listOf(
      MY_GAMES_STRIP_TOP_DP,
      MY_GAMES_STRIP_HEADER_DP,
      MY_GAMES_STRIP_GAP_DP,
      MY_GAMES_STRIP_ICON_DP,
      MY_GAMES_STRIP_BOTTOM_DP,
    )

    m When "they are added up"
    val total = parts.sum()

    m Then "they make the band's 96 dp"
    assertEquals(96, MY_GAMES_STRIP_HEIGHT_DP)
    assertEquals(MY_GAMES_STRIP_HEIGHT_DP, total)
    m And "the title line is 24 dp, the icons are a finger's 48 dp and do not touch the edge"
    assertEquals(24, MY_GAMES_STRIP_HEADER_DP)
    assertEquals(48, MY_GAMES_STRIP_ICON_DP)
    assertEquals(MY_GAMES_STRIP_TOP_DP, MY_GAMES_STRIP_BOTTOM_DP)
  }
}
