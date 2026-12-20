package com.aptoide.android.aptoidegames.home

import cm.aptoide.pt.test.gherkin.scenario
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

// AND-1010: the Rewards tab follows Play & Earn's visibility in the default list too, not only in
// the list sent by Remote Config.
internal class HomeTabRowStateTest {

  @Test
  fun `The default list holds a Rewards tab`() = scenario {
    m Given "the default home tabs"
    m When "they are read"
    val tabs = defaultHomeTabs

    m Then "they hold Rewards, so the cases below test its removal and not an absent tab"
    assertTrue(tabs.any { it is HomeTab.Rewards })
  }

  @Test
  fun `No Rewards tab in the default list without Play & Earn`() = scenario {
    m Given "no tab list from Remote Config and Play & Earn hidden"
    m When "the home tabs are resolved"
    val tabs = resolveHomeTabs(remoteTabs = null, showPlayAndEarn = false)

    m Then "they are the default tabs without Rewards"
    assertEquals(defaultHomeTabs.filterNot { it is HomeTab.Rewards }, tabs)
    assertTrue(tabs.none { it is HomeTab.Rewards })
  }

  @Test
  fun `The default list keeps Rewards with Play & Earn`() = scenario {
    m Given "no tab list from Remote Config and Play & Earn shown"
    m When "the home tabs are resolved"
    val tabs = resolveHomeTabs(remoteTabs = null, showPlayAndEarn = true)

    m Then "they are the default tabs"
    assertEquals(defaultHomeTabs, tabs)
  }

  @Test
  fun `An empty remote list falls back to the filtered default`() = scenario {
    m Given "an empty tab list from Remote Config and Play & Earn hidden"
    m When "the home tabs are resolved"
    val tabs = resolveHomeTabs(remoteTabs = emptyList(), showPlayAndEarn = false)

    m Then "they are the default tabs without Rewards"
    assertEquals(defaultHomeTabs.filterNot { it is HomeTab.Rewards }, tabs)
  }

  @Test
  fun `The remote list loses Rewards without Play & Earn`() = scenario {
    m Given "a remote list with Rewards and Play & Earn hidden"
    val remote = listOf(HomeTab.ForYou, HomeTab.Rewards, HomeTab.Bonus)

    m When "the home tabs are resolved"
    val tabs = resolveHomeTabs(remote, showPlayAndEarn = false)

    m Then "Rewards is removed and the order kept"
    assertEquals(listOf(HomeTab.ForYou, HomeTab.Bonus), tabs)
  }

  @Test
  fun `The remote list is kept as sent with Play & Earn`() = scenario {
    m Given "a remote list with Rewards and Play & Earn shown"
    val remote = listOf(HomeTab.Rewards, HomeTab.ForYou)

    m When "the home tabs are resolved"
    val tabs = resolveHomeTabs(remote, showPlayAndEarn = true)

    m Then "it is unchanged"
    assertEquals(remote, tabs)
  }

  @Test
  fun `A remote list of only Rewards without Play & Earn falls back to the filtered default`() =
    scenario {
      m Given "a remote list holding only Rewards and Play & Earn hidden"
      m When "the home tabs are resolved"
      val tabs = resolveHomeTabs(listOf(HomeTab.Rewards), showPlayAndEarn = false)

      m Then "they are the default tabs without Rewards"
      assertEquals(defaultHomeTabs.filterNot { it is HomeTab.Rewards }, tabs)
    }
}
