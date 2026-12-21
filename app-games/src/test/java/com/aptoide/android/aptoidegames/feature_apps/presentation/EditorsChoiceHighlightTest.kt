package com.aptoide.android.aptoidegames.feature_apps.presentation

import cm.aptoide.pt.feature_apps.data.File
import cm.aptoide.pt.feature_apps.data.randomApp
import cm.aptoide.pt.feature_apps.domain.AppOrigin
import cm.aptoide.pt.feature_apps.domain.Rating
import cm.aptoide.pt.test.gherkin.scenario
import com.aptoide.android.aptoidegames.experiments.declaredExperiments
import com.aptoide.android.aptoidegames.experiments.homeEditorsChoice
import com.aptoide.android.aptoidegames.feature_apps.presentation.EditorsChoiceFact.Bonus
import com.aptoide.android.aptoidegames.feature_apps.presentation.EditorsChoiceFact.Size
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

// The rules of the home_editors_choice test: which arm draws the highlight, which pick is
// shown and when it changes by itself, and what the line under the pick's name says.
internal class EditorsChoiceHighlightTest {

  // An app read from the device API that has none of the optional facts
  private val bare = randomApp.copy(
    origin = AppOrigin.DEVICE_API,
    pRating = Rating(0.0, 0, null),
    file = File(md5 = "", size = 0, path = "", path_alt = ""),
    aab = null,
    obb = null,
    isAppCoins = false,
  )

  @Test
  fun `The Editor's Choice row is tested with today's carousel as control`() = scenario {
    m Given "the experiments this build declares"
    val declared = declaredExperiments

    m When "the home_editors_choice test is looked up"
    val test = declared.find { it.key == "home_editors_choice" }

    m Then "it is declared, with the carousel and the highlight as arms"
    assertEquals("home_editors_choice", homeEditorsChoice.key)
    assertEquals(listOf("carousel", "highlight"), test?.arms)
    m And "today's carousel is control"
    assertEquals("carousel", test?.control)
  }

  @Test
  fun `Only the highlight arm draws the highlight, any other name is control`() = scenario {
    m Given "the arms of the test and a name no arm has"
    val names = homeEditorsChoice.arms + "podium"

    m When "which of them draws the highlight is asked"
    val drawn = names.associateWith(::drawsEditorsChoiceHighlight)

    m Then "the highlight arm draws it"
    assertEquals(true, drawn["highlight"])
    m And "the carousel and the unknown name draw today's carousel"
    assertEquals(false, drawn["carousel"])
    assertEquals(false, drawn["podium"])
  }

  @Test
  fun `The test is on the row of the editors' picks, whatever layout the store gives it`() =
    scenario {
      m Given "the tags of three rows of a home"
      val tags = listOf("apps-group-editors-choice", "apps-group-trending", "editorial")

      m When "which of them is the Editor's Choice row is asked"
      val rows = tags.filter(::isEditorsChoiceRow)

      m Then "only the editors' picks are: the layout is not asked"
      assertEquals(listOf("apps-group-editors-choice"), rows)
    }

  @Test
  fun `The highlight advances by one pick`() = scenario {
    m Given "the second of five picks highlighted, and nobody has touched the row"
    val shown = 1

    m When "the highlight advances by itself"
    val next = nextEditorsChoicePick(shown = shown, count = 5, stopped = false)

    m Then "the third pick is highlighted"
    assertEquals(2, next)
  }

  @Test
  fun `After the last pick the first one is highlighted again`() = scenario {
    m Given "the last of five picks highlighted"
    val shown = 4

    m When "the highlight advances by itself"
    val next = nextEditorsChoicePick(shown = shown, count = 5, stopped = false)

    m Then "the first pick is highlighted"
    assertEquals(0, next)
  }

  @Test
  fun `A highlight stopped by a touch does not advance`() = scenario {
    m Given "the third of five picks, chosen by the user, so the rotation is stopped"
    val shown = 2

    m When "the time to advance comes"
    val next = nextEditorsChoicePick(shown = shown, count = 5, stopped = true)

    m Then "the same pick stays highlighted"
    assertEquals(2, next)
  }

  @Test
  fun `A single pick never advances and has no strip`() = scenario {
    m Given "a row of one pick"
    val count = 1

    m When "the time to advance comes"
    val next = nextEditorsChoicePick(shown = 0, count = count, stopped = false)

    m Then "it stays highlighted"
    assertEquals(0, next)
    m And "no strip of icons is drawn for it"
    assertFalse(showsEditorsChoiceStrip(count))
    m And "two picks get a strip"
    assertTrue(showsEditorsChoiceStrip(2))
  }

  @Test
  fun `A pick saved beyond a shorter list falls back to the first`() = scenario {
    m Given "the seventh pick was highlighted, and the list came back with five"
    val saved = 6

    m When "the pick to show is decided"
    val shown = shownEditorsChoicePick(saved = saved, count = 5)

    m Then "the first pick is shown"
    assertEquals(0, shown)
    m And "a pick still in the list is kept"
    assertEquals(3, shownEditorsChoicePick(saved = 3, count = 5))
    m And "advancing from a pick beyond the list starts from the first"
    assertEquals(1, nextEditorsChoicePick(shown = saved, count = 5, stopped = false))
  }

  @Test
  fun `A pick saved as less than the first is the first`() = scenario {
    m Given "three picks and a saved pick of minus one"
    val saved = -1

    m When "the pick to show is asked"
    val shown = shownEditorsChoicePick(saved = saved, count = 3)

    m Then "the first pick is shown"
    assertEquals(0, shown)
  }

  @Test
  fun `A row with no pick has nothing to advance to`() = scenario {
    m Given "a list that came back with no pick"
    val count = 0

    m When "the highlight would advance by itself"
    val next = nextEditorsChoicePick(shown = 0, count = count, stopped = false)

    m Then "it stays at the start"
    assertEquals(0, next)
    m And "there is no strip"
    assertFalse(showsEditorsChoiceStrip(count))
  }

  @Test
  fun `The facts line keeps only what exists, as rating, size and bonus`() = scenario {
    m Given "a game with a rating, a size and the bonus, and one with only a size"
    val full = bare.copy(
      pRating = Rating(4.2, 300, null),
      file = File(md5 = "x", size = 148_000_000, path = "https://dl/app.apk", path_alt = ""),
      isAppCoins = true,
    )
    val sizeOnly = bare.copy(
      file = File(md5 = "x", size = 10_000, path = "https://dl/app.apk", path_alt = ""),
    )

    m When "their facts are listed"
    val fullFacts = editorsChoiceFacts(full)
    val sizeOnlyFacts = editorsChoiceFacts(sizeOnly)

    m Then "the full game says its rating, then its size, then the bonus"
    assertEquals(
      listOf(EditorsChoiceFact.Rating(4.2), Size(148_000_000), Bonus),
      fullFacts
    )
    m And "the other says only its size"
    assertEquals(listOf(Size(10_000)), sizeOnlyFacts)
  }

  @Test
  fun `A game with no facts gets an empty line`() = scenario {
    m Given "a game from the device API with no rating, no size and no bonus"
    val app = bare

    m When "its facts are listed"
    val facts = editorsChoiceFacts(app)

    m Then "there are none"
    assertTrue(facts.isEmpty())
  }

  @Test
  fun `A v7 game always says its rating and size, even when they are zero`() = scenario {
    m Given "a game read from v7 with no votes yet"
    val app = bare.copy(origin = AppOrigin.V7)

    m When "its facts are listed"
    val facts = editorsChoiceFacts(app)

    m Then "it says the rating and the size, as every v7 row does"
    assertEquals(listOf(EditorsChoiceFact.Rating(0.0), Size(0)), facts)
  }
}
