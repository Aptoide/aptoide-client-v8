package com.aptoide.android.aptoidegames.play_and_earn.presentation.analytics

import cm.aptoide.pt.test.gherkin.scenario
import com.aptoide.android.aptoidegames.analytics.AnalyticsSender
import com.aptoide.android.aptoidegames.analytics.GenericAnalytics
import com.aptoide.android.aptoidegames.play_and_earn.data.PaEInstallFact
import com.aptoide.android.aptoidegames.play_and_earn.data.PaEInstallFact.Entry
import com.aptoide.android.aptoidegames.play_and_earn.domain.mmp.PaEMmpClickOutcome
import com.aptoide.android.aptoidegames.play_and_earn.presentation.app_view.PaERewardsShown
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

// AND-1000: the names and parameters of the funnel events, as the reports will read them.
internal class PaEFunnelAnalyticsTest {

  private val logged = mutableListOf<Pair<String, Map<String, Any?>?>>()
  private val analytics = PaEAnalytics(
    GenericAnalytics(object : AnalyticsSender {
      override fun logEvent(name: String, params: Map<String, Any?>?) {
        logged += name to params
      }
    })
  )
  private val events = PaEInstallAnalyticsEvents(analytics)

  private fun fact(entry: Entry, mmpClick: PaEMmpClickOutcome?) =
    PaEInstallFact("com.game", "0xWallet", entry, mmpClick, 1L, 2L, false)

  @Test
  fun `An install start says where it started`() = scenario {
    m Given "analytics that keep what they are sent"

    m When "an install from a Play & Earn view and one from another screen start"
    events.installStarted("com.game", Entry.PAE_VIEW)
    events.installStarted("com.other", Entry.OTHER)

    m Then "each is logged with its entry"
    assertEquals(
      listOf(
        "pae_install_started" to mapOf("package_name" to "com.game", "entry" to "pae_view"),
        "pae_install_started" to mapOf("package_name" to "com.other", "entry" to "other"),
      ),
      logged,
    )
  }

  @Test
  fun `An MMP click says what became of it`() = scenario {
    m Given "analytics that keep what they are sent"

    m When "an MMP click fails for the network"
    events.mmpClick("com.game", PaEMmpClickOutcome.NETWORK_ERROR)

    m Then "it is logged with that outcome"
    assertEquals(
      listOf(
        "pae_mmp_click" to mapOf("package_name" to "com.game", "mmp_click" to "network_error")
      ),
      logged,
    )
  }

  @Test
  fun `A refused install says why`() = scenario {
    m Given "analytics that keep what they are sent"

    m When "the backend refuses an install for the day's limit"
    events.installRefused("com.game", "install_limit")

    m Then "it is logged with that reason"
    assertEquals(
      listOf(
        "pae_install_refused" to mapOf("package_name" to "com.game", "reason" to "install_limit")
      ),
      logged,
    )
  }

  @Test
  fun `A finished install says where it started and what became of its click`() = scenario {
    m Given "analytics that keep what they are sent"

    m When "an install from search, which sends no MMP click, finishes"
    events.installFinished(fact(Entry.OTHER, mmpClick = null))

    m Then "it is logged as from another screen, with no click sent"
    assertEquals(
      listOf(
        "pae_install_finished" to mapOf(
          "package_name" to "com.game",
          "entry" to "other",
          "mmp_click" to "not_sent",
        )
      ),
      logged,
    )
  }

  @Test
  fun `What the Rewards tab shows is logged in full, without what is not known`() = scenario {
    m Given "analytics that keep what they are sent"

    m When "a paused install and a refused session are shown"
    analytics.sendPaERewardsStateShown(
      "com.game",
      PaERewardsShown("paused", null, "pae_view", "ok", "lt_1h"),
    )
    analytics.sendPaERewardsStateShown(
      "com.game",
      PaERewardsShown("refused", "vpn_not_allowed", "unknown", "unknown", "unknown"),
    )

    m Then "each is logged with its state, and a reason only when there is one"
    assertEquals(
      listOf(
        "pae_rewards_state_shown" to mapOf(
          "package_name" to "com.game",
          "state" to "paused",
          "entry" to "pae_view",
          "mmp_click" to "ok",
          "wait" to "lt_1h",
        ),
        "pae_rewards_state_shown" to mapOf(
          "package_name" to "com.game",
          "state" to "refused",
          "reason" to "vpn_not_allowed",
          "entry" to "unknown",
          "mmp_click" to "unknown",
          "wait" to "unknown",
        ),
      ),
      logged,
    )
  }

  @Test
  fun `A confirmed install says how long it waited`() = scenario {
    m Given "analytics that keep what they are sent"

    m When "an install is seen confirmed"
    analytics.sendPaEInstallConfirmed(
      "com.game",
      PaERewardsShown("after_paused", null, "pae_view", "ok", "lt_10m"),
    )

    m Then "it is logged with how it came, its entry, its click and its wait"
    assertEquals(
      listOf(
        "pae_install_confirmed" to mapOf(
          "package_name" to "com.game",
          "state" to "after_paused",
          "entry" to "pae_view",
          "mmp_click" to "ok",
          "wait" to "lt_10m",
        )
      ),
      logged,
    )
  }

  @Test
  fun `The blocked screens are logged`() = scenario {
    m Given "analytics that keep what they are sent"

    m When "Learn more is tapped on a paused game, and the restricted screen is shown"
    analytics.sendPaERewardsBlockedLearnMoreClick("com.game", "paused")
    analytics.sendPaERestrictedShown()

    m Then "both are logged"
    assertEquals(
      listOf(
        "pae_rewards_blocked_click_learnmore" to
          mapOf("package_name" to "com.game", "state" to "paused"),
        "pae_restricted_shown" to null,
      ),
      logged,
    )
  }

  @Test
  fun `Every event name fits the analytics limit`() = scenario {
    m Given "analytics that keep what they are sent"

    m When "every funnel event is logged"
    events.installStarted("com.game", Entry.PAE_VIEW)
    events.mmpClick("com.game", PaEMmpClickOutcome.OK)
    events.installRefused("com.game", "install_limit")
    events.installFinished(fact(Entry.PAE_VIEW, PaEMmpClickOutcome.OK))
    val shown = PaERewardsShown("paused", null, "pae_view", "ok", "lt_1h")
    analytics.sendPaERewardsStateShown("com.game", shown)
    analytics.sendPaEInstallConfirmed("com.game", shown)
    analytics.sendPaERewardsBlockedLearnMoreClick("com.game", "paused")
    analytics.sendPaERestrictedShown()

    m Then "no name is longer than 40 characters"
    assertEquals(8, logged.size)
    assertTrue(logged.all { it.first.length <= 40 })
  }
}
