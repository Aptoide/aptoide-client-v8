package com.aptoide.android.aptoidegames.home

import cm.aptoide.pt.feature_home.domain.Bundle
import cm.aptoide.pt.feature_home.domain.Type
import cm.aptoide.pt.test.gherkin.scenario
import com.aptoide.android.aptoidegames.ads.native_ads.HomeNativeAdLayout
import com.aptoide.android.aptoidegames.ads.native_ads.NativeAdConfig
import com.aptoide.android.aptoidegames.ads.native_ads.NativeAdPlacement
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

// Where the two home native ads land in each arm of the genres experiment, with the rows of
// the production home of Aptoide Games (ag/getWidgets, 2026-12-18) as the app draws them.
internal class HomeGenresAdsTest {

  private fun row(tag: String, type: Type) =
    Bundle(title = tag, actions = emptyList(), type = type, tag = tag)

  private val production = listOf(
    row("apps-group-editors-choice", Type.CAROUSEL),
    row("editorial", Type.EDITORIAL),
    row("apps-group-just-arrived", Type.CAROUSEL_LARGE),
    row("categories", Type.CATEGORIES),
    row("apps-group-trending", Type.APP_GRID),
    row("my-games", Type.MY_GAMES),
    row("apps-group-looking-for-this", Type.CAROUSEL_LARGE),
    row("apps-group-featured-appcoins", Type.APP_GRID),
    row("apps-group-simulation-games", Type.APP_GRID),
    row("apps-group-idle-and-clicker-games", Type.CAROUSEL_LARGE),
    row("apps-group-mmorpgs-games", Type.APP_GRID),
    row("apps-group-action-games", Type.APP_GRID),
    row("apps-group-card-and-board-games", Type.CAROUSEL_LARGE),
    row("apps-group-fantasy-games", Type.APP_GRID),
    row("apps-group-strategy-games", Type.APP_GRID),
    row("apps-group-horror-games", Type.CAROUSEL_LARGE),
    row("apps-group-anime-inspired-games", Type.APP_GRID),
    row("apps-group-casual-games", Type.APP_GRID),
    row("apps-group-rpg-games", Type.CAROUSEL_LARGE),
    row("apps-group-battle-royale-games", Type.APP_GRID),
    row("apps-group-appcoins-group-for-banner", Type.APP_GRID),
  )

  // The two ads at their default places, as the home computes them from the list it draws
  private fun adsOf(bundles: List<Bundle>, deepPosition: Int = HOME_DEEP): Pair<Int?, Int?> {
    val types = bundles.map { it.type }
    val first = HomeNativeAdLayout.firstIndex(types, HOME_BUNDLE)
    val deep = HomeNativeAdLayout.deepIndex(
      bundleTypes = types,
      firstIndex = first,
      requestedIndex = deepPosition,
      minGap = NativeAdConfig.DEFAULT_MIN_GAP,
    )
    return first to deep
  }

  @Test
  fun `With the production home both ads are above the genres, at the same rows in both arms`() =
    scenario {
      m Given "the production home and the selector's shorter home"
      val selector = production.groupGenres()!!.selectorBundles

      m When "the two ads are placed in each"
      val rows = adsOf(production)
      val grouped = adsOf(selector)

      m Then "the first is before Just Arrived and the deep one before Looking for this, in both"
      assertEquals(2 to 6, rows)
      assertEquals(2 to 6, grouped)
      assertEquals("apps-group-looking-for-this", selector[6].tag)
      m And "the selector's home has ten rows, the module ninth"
      assertEquals(10, selector.size)
      assertEquals(GENRES_TAG, selector[8].tag)
    }

  @Test
  fun `With Play and Earn on the home the ads move down alike in both arms`() = scenario {
    m Given "the production home with Play and Earn in third place, as the app puts it"
    val playAndEarn = row("play-and-earn-injected-bundle", Type.PLAY_AND_EARN)
    val home = production.toMutableList().apply { add(2, playAndEarn) }

    m When "the two ads are placed in each arm"
    val rows = adsOf(home)
    val grouped = adsOf(home.groupGenres()!!.selectorBundles)

    m Then "neither touches Play and Earn, and both arms place them at the same rows"
    assertEquals(4 to 7, rows)
    assertEquals(4 to 7, grouped)
  }

  @Test
  fun `A deep ad asked for among the genres has no place in the selector's shorter home`() =
    scenario {
      m Given "a config that asks for the deep ad at the fifteenth row"
      val position = 14

      m When "the two ads are placed in each arm"
      val rows = adsOf(production, deepPosition = position)
      val grouped = adsOf(production.groupGenres()!!.selectorBundles, deepPosition = position)

      m Then "the rows arm shows it among the genres and the selector arm shows none"
      assertEquals(2 to 14, rows)
      assertEquals(2, grouped.first)
      assertNull(grouped.second)
    }

  private companion object {
    val HOME_BUNDLE = NativeAdPlacement.HOME_BUNDLE.defaultPosition
    val HOME_DEEP = NativeAdPlacement.HOME_DEEP.defaultPosition
  }
}
