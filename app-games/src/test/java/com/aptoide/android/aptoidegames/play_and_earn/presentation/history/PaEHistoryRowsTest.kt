package com.aptoide.android.aptoidegames.play_and_earn.presentation.history

import cm.aptoide.pt.play_and_earn.sessions.domain.PaEEarned
import cm.aptoide.pt.play_and_earn.sessions.domain.PaEEarnedKind
import cm.aptoide.pt.play_and_earn.sessions.domain.PaERedeemStatus
import cm.aptoide.pt.play_and_earn.sessions.domain.PaERedeemed
import cm.aptoide.pt.test.gherkin.scenario
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

// AND-1012 (plan section 3.11): what each row of History says, before any text is drawn.
internal class PaEHistoryRowsTest {

  private fun earned(
    title: String?,
    appName: String?,
    kind: PaEEarnedKind = PaEEarnedKind.MISSION,
  ) = PaEEarned(title, appName, "com.x", 10, null, kind)

  @Test
  fun `A mission row names its game and its title`() = scenario {
    m Given "a mission reward with both"
    val row = earned(title = "Reach level 10", appName = "Blockamo")

    m When "its title is made"
    val title = earnedTitleOf(row)

    m Then "it is the game and the title"
    assertEquals(PaEEarnedTitle.Mission(game = "Blockamo", title = "Reach level 10"), title)
  }

  @Test
  fun `Without a game name the row shows the title alone, without a title it is a mission`() =
    scenario {
      m Given "rows missing the game, the title, or both"
      val rows = listOf(
        earned(title = "Reach level 10", appName = null),
        earned(title = null, appName = "Blockamo"),
        earned(title = " ", appName = null),
      )

      m When "their titles are made"
      val titles = rows.map(::earnedTitleOf)

      m Then "nothing is invented: a missing part is left out, a blank one too"
      assertEquals(
        listOf(
          PaEEarnedTitle.Mission(game = null, title = "Reach level 10"),
          PaEEarnedTitle.Mission(game = "Blockamo", title = null),
          PaEEarnedTitle.Mission(game = null, title = null),
        ),
        titles
      )
    }

  @Test
  fun `The bonus is the welcome bonus, whatever its mission is called`() = scenario {
    m Given "the sign-in bonus row, titled by its mission"
    val row = earned(title = "First sign in", appName = null, kind = PaEEarnedKind.SIGN_IN_BONUS)

    m When "its title is made"
    val title = earnedTitleOf(row)

    m Then "it reads as the welcome bonus"
    assertEquals(PaEEarnedTitle.WelcomeBonus, title)
  }

  @Test
  fun `A redeem is named by its reward, an unknown one generically`() = scenario {
    m Given "the backend's redeem types"
    val types = listOf("ROBLOX_ROBUX", "FREE_FIRE_DIAMOND", "STEAM_CARD", "")

    m When "they are named"
    val names = types.map(::redeemRewardOf)

    m Then "Robux, Free Fire, and a reward code for the rest"
    assertEquals(
      listOf(
        PaERewardName.ROBUX,
        PaERewardName.FREE_FIRE,
        PaERewardName.OTHER,
        PaERewardName.OTHER,
      ),
      names
    )
  }

  @Test
  fun `Units returned is said only of a refused redeem whose units came back`() = scenario {
    m Given "each status, with and without its units returned"
    val redeems = PaERedeemStatus.entries.flatMap { status ->
      listOf(true, false).map { PaERedeemed("ROBLOX_ROBUX", 500, null, status, unitsReturned = it) }
    }

    m When "the line is decided for each"
    val shown = redeems.filter(::showsUnitsReturned)

    m Then "only the refused redeem with its units back says it"
    assertEquals(
      listOf(PaERedeemed("ROBLOX_ROBUX", 500, null, PaERedeemStatus.NOT_APPROVED, true)),
      shown
    )
  }

  @Test
  fun `Each redeem status has its tone`() = scenario {
    m Given "each status"
    val statuses = PaERedeemStatus.entries

    m When "its chip is chosen"
    val tones = statuses.associateWith(::statusToneOf)

    m Then "sent is done, refused is refused, the rest wait"
    assertEquals(
      mapOf(
        PaERedeemStatus.REQUESTED to PaEStatusTone.WAITING,
        PaERedeemStatus.SENT to PaEStatusTone.DONE,
        PaERedeemStatus.BEING_CHECKED to PaEStatusTone.WAITING,
        PaERedeemStatus.NOT_APPROVED to PaEStatusTone.REFUSED,
      ),
      tones
    )
  }
}
