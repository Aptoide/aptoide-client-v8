package com.aptoide.android.aptoidegames.play_and_earn.presentation.rewards.hub

import cm.aptoide.pt.test.gherkin.scenario
import com.aptoide.android.aptoidegames.play_and_earn.presentation.analytics.PaEHubEntry
import com.aptoide.android.aptoidegames.play_and_earn.presentation.rewards.buildPlayAndEarnRewardsRoute
import com.aptoide.android.aptoidegames.play_and_earn.presentation.rewards.paEHubEntryOf
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.EnumSource

// AND-1011: the hub's route says where it was opened from, for pae_hub_shown's entry. The bottom
// bar opens the bare route: no entry is the bottom bar's.
internal class PaEHubEntryTest {

  @ParameterizedTest(name = "{0}")
  @EnumSource(PaEHubEntry::class)
  fun `An entry put in the route is read back`(entry: PaEHubEntry) = scenario {
    m Given "the hub's route built for $entry"
    val route = buildPlayAndEarnRewardsRoute(entry)

    m When "the screen reads the route's entry"
    val read = paEHubEntryOf(route.substringAfter("entry="))

    m Then "it is $entry"
    assertEquals(entry, read)
  }

  @Test
  fun `The route names the entry in lower case`() = scenario {
    m Given "the chip's entry"
    val entry = PaEHubEntry.CHIP

    m When "the route is built"
    val route = buildPlayAndEarnRewardsRoute(entry)

    m Then "it is the hub's route with entry=chip"
    assertEquals("playAndEarnRewards?entry=chip", route)
  }

  @Test
  fun `No entry or an unknown one is the bottom bar's`() = scenario {
    m Given "a route without an entry, and one with an entry this app does not know"
    val arguments = listOf(null, "", "widget")

    m When "the screen reads them"
    val read = arguments.map(::paEHubEntryOf)

    m Then "each is the bottom bar's"
    assertEquals(List(3) { PaEHubEntry.NAV }, read)
  }
}
