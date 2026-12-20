package com.aptoide.android.aptoidegames.bottom_bar

import cm.aptoide.pt.test.gherkin.scenario
import com.aptoide.android.aptoidegames.gamegenie.presentation.genieRoute
import com.aptoide.android.aptoidegames.home.BottomBarMenus
import com.aptoide.android.aptoidegames.play_and_earn.presentation.rewards.playAndEarnRewardsRoute
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource

// APT-247: GameGenie is no longer a bottom bar destination, whatever the remote flags say.
// AND-1010: Rewards is a fifth item, between Search and Categories, for users who see Play & Earn
// once the pae_rewards_nav_enabled switch is on.
internal class BottomBarItemsTest {

  @Test
  fun `The bar holds the four plain tabs`() = scenario {
    m Given "the search tab not replaced by GameGenie search and no Rewards item"
    m When "the bar items are computed"
    val items = bottomNavigationItems.filter(shouldSearchGameGenie = false, showRewards = false)

    m Then "they are Games, Search, Categories and Updates"
    assertEquals(
      listOf(
        BottomBarMenus.Games,
        BottomBarMenus.Search,
        BottomBarMenus.Categories,
        BottomBarMenus.Updates,
      ),
      items,
    )
  }

  @Test
  fun `The chat is never a bar destination`() = scenario {
    m Given "every value of the search flag and of the Rewards item"
    m When "the bar items are computed"
    val items = listOf(true, false).flatMap { genie ->
      listOf(true, false).flatMap { rewards -> bottomNavigationItems.filter(genie, rewards) }
    }

    m Then "none of them opens the chat route"
    assertTrue(items.none { it.route.substringBefore("?") == genieRoute })
  }

  @ParameterizedTest(name = "Play & Earn shown={0}, switch on={1} gives the item: {2}")
  @CsvSource(
    "true,true,true",
    "true,false,false",
    "false,true,false",
    "false,false,false",
  )
  fun `The Rewards item needs Play & Earn shown and the switch on`(
    showPlayAndEarn: Boolean,
    navEnabled: Boolean,
    expected: Boolean,
  ) = scenario {
    m Given "Play & Earn shown=$showPlayAndEarn and the switch on=$navEnabled"
    m When "the item's visibility is decided"
    val showRewards = shouldShowRewardsItem(showPlayAndEarn, navEnabled)

    m Then "it is shown only when both are true"
    assertEquals(expected, showRewards)
  }

  @ParameterizedTest(name = "Play & Earn shown={0}, switch on={1}, GameGenie search={2}")
  @CsvSource(
    "true,true,false",
    "true,false,false",
    "false,true,false",
    "false,false,false",
    "true,true,true",
    "true,false,true",
    "false,true,true",
    "false,false,true",
  )
  fun `The bar keeps its order with and without Rewards`(
    showPlayAndEarn: Boolean,
    navEnabled: Boolean,
    shouldSearchGameGenie: Boolean,
  ) = scenario {
    m Given "Play & Earn shown=$showPlayAndEarn, switch=$navEnabled, genie=$shouldSearchGameGenie"
    val showRewards = shouldShowRewardsItem(showPlayAndEarn, navEnabled)

    m When "the bar items are computed"
    val items = bottomNavigationItems.filter(shouldSearchGameGenie, showRewards)

    m Then "Rewards sits between the search item and Categories only when both conditions hold"
    val search = if (shouldSearchGameGenie) BottomBarMenus.GenieSearch else BottomBarMenus.Search
    val expected = listOfNotNull(
      BottomBarMenus.Games,
      search,
      BottomBarMenus.Rewards.takeIf { showPlayAndEarn && navEnabled },
      BottomBarMenus.Categories,
      BottomBarMenus.Updates,
    )
    assertEquals(expected, items)
  }

  @Test
  fun `The Rewards item opens the Rewards route`() = scenario {
    m Given "the Rewards item"
    m When "its route is read"
    val route = BottomBarMenus.Rewards.route

    m Then "it is the Rewards route, so the bar selects it there"
    assertEquals(playAndEarnRewardsRoute, route)
  }
}
