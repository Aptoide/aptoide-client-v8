package com.aptoide.android.aptoidegames.home

import cm.aptoide.pt.test.gherkin.scenario
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource

// AND-1010 (plan section 3.6): with the pae_rewards_nav_enabled switch on and Play & Earn shown,
// every "go to Rewards" goes to the Rewards route, the bottom bar item's destination. Otherwise the
// answer is today's: the Home Rewards tab when the tab row shows it, else the route.
internal class RewardsDestinationTest {

  private val tabsWithRewards = listOf(HomeTab.ForYou, HomeTab.Rewards)
  private val tabsWithoutRewards = listOf(HomeTab.ForYou, HomeTab.Bonus)
  private val homeRewardsTab = "games?initialHomeTab=Rewards"

  // AND-1011: a link into the hub says so, for pae_hub_shown's entry.
  private val rewardsLink = "playAndEarnRewards?entry=link"

  @ParameterizedTest(name = "tab row shown={0}, Rewards tab={1}")
  @CsvSource("true,true", "true,false", "false,true", "false,false")
  fun `With the switch on and Play & Earn shown it is the route`(
    showHomeTabRow: Boolean,
    hasRewardsTab: Boolean,
  ) = scenario {
    m Given "the switch on, Play & Earn shown, tab row=$showHomeTabRow, tab=$hasRewardsTab"
    val tabs = if (hasRewardsTab) tabsWithRewards else tabsWithoutRewards

    m When "the Rewards destination is resolved"
    val destination = rewardsDestination(
      navEnabled = true,
      showPlayAndEarn = true,
      showHomeTabRow = showHomeTabRow,
      tabs = tabs,
    )

    m Then "it is the Rewards route, as a link"
    assertEquals(rewardsLink, destination)
  }

  @ParameterizedTest(name = "switch on={0}, Play & Earn shown={1}")
  @CsvSource("false,true", "false,false", "true,false")
  fun `Otherwise the Home Rewards tab when the row shows it`(
    navEnabled: Boolean,
    showPlayAndEarn: Boolean,
  ) = scenario {
    m Given "switch=$navEnabled, Play & Earn=$showPlayAndEarn, the row shown with a Rewards tab"
    m When "the Rewards destination is resolved"
    val destination = rewardsDestination(navEnabled, showPlayAndEarn, true, tabsWithRewards)

    m Then "it is today's answer: the Home Rewards tab"
    assertEquals(homeRewardsTab, destination)
  }

  @ParameterizedTest(name = "switch on={0}, Play & Earn shown={1}, row={2}, tab={3}")
  @CsvSource(
    "false,true,false,true",
    "false,true,true,false",
    "false,false,false,false",
    "true,false,true,false",
  )
  fun `Otherwise the route when the row has no Rewards tab`(
    navEnabled: Boolean,
    showPlayAndEarn: Boolean,
    showHomeTabRow: Boolean,
    hasRewardsTab: Boolean,
  ) = scenario {
    m Given "switch=$navEnabled, Play & Earn=$showPlayAndEarn, no Rewards tab on show"
    val tabs = if (hasRewardsTab) tabsWithRewards else tabsWithoutRewards

    m When "the Rewards destination is resolved"
    val destination = rewardsDestination(navEnabled, showPlayAndEarn, showHomeTabRow, tabs)

    m Then "it is today's answer: the Rewards route, as a link"
    assertEquals(rewardsLink, destination)
  }
}
