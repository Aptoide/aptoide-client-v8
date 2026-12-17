package com.aptoide.android.aptoidegames.play_and_earn.presentation.app_view

import cm.aptoide.pt.campaigns.domain.PaEAttribution
import cm.aptoide.pt.campaigns.domain.PaEAttributionStatus
import cm.aptoide.pt.test.gherkin.coScenario
import com.aptoide.android.aptoidegames.play_and_earn.data.InMemoryPreferencesDataStore
import com.aptoide.android.aptoidegames.play_and_earn.data.PaEInstallFacts
import com.aptoide.android.aptoidegames.play_and_earn.domain.mmp.PaEMmpClickOutcome
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.EnumSource
import java.util.concurrent.TimeUnit

// AND-1000: the Rewards tab tells the analytics what it shows, and the first time it sees an
// install the MMP confirmed.
internal class PaERewardsFunnelTest {

  private var now = TimeUnit.DAYS.toMillis(100)
  private var wallet: String? = OWNER
  private val facts = PaEInstallFacts(InMemoryPreferencesDataStore(), nowMillis = { now })
  private val told = mutableListOf<String>()

  private fun funnel() = PaERewardsFunnel(
    facts = facts,
    walletAddress = { wallet },
    nowMillis = { now },
    stateShown = { packageName, shown -> told += "shown $packageName $shown" },
    installConfirmed = { packageName, shown -> told += "confirmed $packageName $shown" },
  )

  private suspend fun finishedInstall() {
    facts.started("com.game", OWNER, fromPaEView = true)
    facts.setMmpClick("com.game", OWNER, PaEMmpClickOutcome.OK)
    facts.finished("com.game", OWNER)
  }

  @Test
  fun `A paused install is told with what the app knows of it`() = coScenario {
    m Given "an install from a Play & Earn view, finished five minutes ago, still waiting"
    finishedInstall()
    now += TimeUnit.MINUTES.toMillis(5)

    m When "the Rewards tab shows it"
    funnel().shown("com.game", PaEAttribution(PaEAttributionStatus.NOT_STARTED), true, null)

    m Then "paused is told, with its entry, its click and its wait, and nothing is confirmed"
    assertEquals(
      listOf(
        "shown com.game " + PaERewardsShown("paused", null, "pae_view", "ok", "lt_10m")
      ),
      told,
    )
  }

  @ParameterizedTest(name = "{0}")
  @EnumSource(PaEAttributionStatus::class, names = ["ACTIVE", "COMPLETED"])
  fun `A confirmed install is told confirmed once`(status: PaEAttributionStatus) = coScenario {
    m Given "an install that finished two hours ago, which the MMP has now confirmed"
    finishedInstall()
    now += TimeUnit.HOURS.toMillis(2)
    val attribution = PaEAttribution(status)

    m When "the Rewards tab shows it twice"
    funnel().shown("com.game", attribution, true, null)
    funnel().shown("com.game", attribution, true, null)

    m Then "it is told confirmed the first time only, with how long it waited"
    val shown = PaERewardsShown("missions", null, "pae_view", "ok", "lt_24h")
    val confirmed = shown.copy(state = "direct")
    assertEquals(
      listOf("shown com.game $shown", "confirmed com.game $confirmed", "shown com.game $shown"),
      told,
    )
  }

  @Test
  fun `An install confirmed after it was shown paused says so`() = coScenario {
    m Given "an install the Rewards tab showed as paused"
    finishedInstall()
    val funnel = funnel()
    funnel.shown("com.game", PaEAttribution(PaEAttributionStatus.NOT_STARTED), true, null)
    told.clear()

    m When "the MMP confirms it, and the tab shows its missions"
    funnel.shown("com.game", PaEAttribution(PaEAttributionStatus.ACTIVE), true, null)

    m Then "it is told confirmed after paused"
    val shown = PaERewardsShown("missions", null, "pae_view", "ok", "lt_10m")
    assertEquals(
      listOf(
        "shown com.game $shown",
        "confirmed com.game " + shown.copy(state = "after_paused"),
      ),
      told,
    )
  }

  @Test
  fun `The same state is told once per visit`() = coScenario {
    m Given "a paused install the tab already told"
    finishedInstall()
    val funnel = funnel()
    val paused = PaEAttribution(PaEAttributionStatus.NOT_STARTED)
    funnel.shown("com.game", paused, true, null)

    m When "the tab shows it again, after a rotation or a reload, and then another game"
    funnel.shown("com.game", paused, true, null)
    funnel.shown("com.other", paused, true, null)

    m Then "the first game is told once, and the other game too"
    assertEquals(
      listOf("shown com.game", "shown com.other"),
      told.map { it.split(" ").take(2).joinToString(" ") },
    )
  }

  @Test
  fun `A confirmed game this app never installed is not told confirmed`() = coScenario {
    m Given "a confirmed game the app has no install of"
    val attribution = PaEAttribution(PaEAttributionStatus.ACTIVE)

    m When "the Rewards tab shows it"
    funnel().shown("com.game", attribution, true, null)

    m Then "only what is shown is told"
    assertEquals(
      listOf(
        "shown com.game " + PaERewardsShown("missions", null, "unknown", "unknown", "unknown")
      ),
      told,
    )
  }

  @Test
  fun `A game that is not on the phone is not told confirmed`() = coScenario {
    m Given "an install on record whose game is no longer on the phone"
    finishedInstall()

    m When "the Rewards tab shows it as confirmed"
    funnel().shown("com.game", PaEAttribution(PaEAttributionStatus.ACTIVE), false, null)

    m Then "nothing is confirmed"
    assertEquals(1, told.size)
    assertEquals(false, facts.get("com.game", OWNER)?.confirmed)
  }

  @Test
  fun `Another account's install is not this account's`() = coScenario {
    m Given "an install one account finished, and another account signed in since"
    finishedInstall()
    wallet = "0xOther"

    m When "the Rewards tab shows the game as paused"
    funnel().shown("com.game", PaEAttribution(PaEAttributionStatus.NOT_STARTED), true, null)

    m Then "nothing is known of an install for this account"
    assertEquals(
      listOf(
        "shown com.game " + PaERewardsShown("paused", null, "unknown", "unknown", "unknown")
      ),
      told,
    )
  }

  @Test
  fun `A signed-out user is told as shown, with nothing known`() = coScenario {
    m Given "no signed-in account"
    finishedInstall()
    wallet = null

    m When "the Rewards tab shows the game"
    funnel().shown("com.game", null, true, null)

    m Then "what is shown is told, with nothing of any install"
    assertEquals(
      listOf(
        "shown com.game " + PaERewardsShown("missions", null, "unknown", "unknown", "unknown")
      ),
      told,
    )
  }

  private companion object {
    const val OWNER = "0xWallet"
  }
}
