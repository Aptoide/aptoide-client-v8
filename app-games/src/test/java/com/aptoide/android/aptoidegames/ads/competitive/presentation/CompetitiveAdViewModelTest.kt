package com.aptoide.android.aptoidegames.ads.competitive.presentation

import cm.aptoide.pt.feature_campaigns.AptoideMMPCampaign
import cm.aptoide.pt.test.gherkin.coScenario
import com.aptoide.android.aptoidegames.ads.competitive.CompetitiveAd
import com.aptoide.android.aptoidegames.ads.competitive.CompetitiveAdsHarness
import com.aptoide.android.aptoidegames.ads.competitive.CompetitiveTrigger
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
internal class CompetitiveAdViewModelTest {

  private val harness = CompetitiveAdsHarness()

  // What the screen decides on, so that a test sees all of it done
  private val onMain = Dispatchers.Main

  @BeforeEach
  fun setUp() {
    Dispatchers.setMain(UnconfinedTestDispatcher())
    AptoideMMPCampaign.init("oem-1")
  }

  @AfterEach
  fun tearDown() {
    Dispatchers.resetMain()
  }

  private suspend fun CompetitiveAdViewModel.decided() =
    place.first { it != CompetitivePlace.DECIDING }

  private suspend fun CompetitiveAdViewModel.looked() =
    card.first { it != CompetitiveCard.Looking }

  private suspend fun TestScope.found(): Pair<CompetitiveAdViewModel, CompetitiveAd> {
    val screen = CompetitiveAdViewModel(harness.search, harness.ads(this))
    screen.lookForCard()
    return screen to (screen.looked() as CompetitiveCard.Found).ad
  }

  @Test
  fun `A place is in the test when a rule applies, and ordinary when none does`() =
    coScenario { scope ->
      m Given "a competitor's search and another one"
      val ads = harness.ads(scope)
      val searches = listOf(harness.search, CompetitiveTrigger.Search("chess"))

      m When "each screen is decided"
      val places = searches.map { CompetitiveAdViewModel(it, ads).decided() }

      m Then "only the first has a place, and neither looked for the game"
      assertEquals(listOf(CompetitivePlace.IN_TEST, CompetitivePlace.ORDINARY), places)
      assertEquals(emptyList<String>(), harness.lookups)
    }

  @Test
  fun `The game is looked for once for as long as the screen lives`() = coScenario { scope ->
    m Given "a screen in the arm of the card"
    val screen = CompetitiveAdViewModel(harness.search, harness.ads(scope), onMain)

    m When "it is drawn three times"
    repeat(3) {
      screen.lookForCard()
      scope.runCurrent()
    }

    m Then "the catalogue was asked once"
    assertEquals(1, harness.lookups.size)
  }

  @Test
  fun `With no game there is no card, and the wait ends`() = coScenario { scope ->
    m Given "a catalogue that fails"
    val ads = harness.ads(scope, findApp = { throw IOException() })
    val screen = CompetitiveAdViewModel(harness.search, ads)

    m When "the card is looked for"
    screen.lookForCard()

    m Then "there is none"
    assertEquals(CompetitiveCard.None, screen.looked())
  }

  @Test
  fun `A card scrolled past again and again is one impression`() = coScenario { scope ->
    m Given "a card"
    val (screen, ad) = scope.found()

    m When "it is seen three times"
    repeat(3) { screen.onShown(ad) }
    scope.runCurrent()

    m Then "it counts as one"
    assertEquals(listOf("search impression 1"), harness.counted())
  }
}
