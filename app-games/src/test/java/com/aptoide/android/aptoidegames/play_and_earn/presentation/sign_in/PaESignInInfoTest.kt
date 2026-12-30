package com.aptoide.android.aptoidegames.play_and_earn.presentation.sign_in

import cm.aptoide.pt.campaigns.domain.PaEApp
import cm.aptoide.pt.play_and_earn.exchange.domain.ExchangeRate
import cm.aptoide.pt.test.gherkin.scenario
import com.aptoide.android.aptoidegames.play_and_earn.domain.PaEPendingInstallHolder.PendingInstall
import com.aptoide.android.aptoidegames.play_and_earn.presentation.units.PaEUnitsPerMoney
import com.aptoide.android.aptoidegames.play_and_earn.presentation.units.PaEValue
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.EnumSource
import java.math.BigDecimal

// AND-1039: what the "prizes" sign-in screen shows a guest, in each of its three variants.
internal class PaESignInInfoTest {

  // 100 units are worth one dollar.
  private val rate = ExchangeRate(countryCode = "US", rate = 1.0, creditsAmount = 100)

  private fun app(packageName: String, units: Int) = PaEApp(
    packageName = packageName,
    icon = "icon-of-$packageName",
    graphic = "",
    name = "Name of $packageName",
    uname = packageName,
    progress = null,
    totalPrizes = units,
  )

  private fun game(packageName: String, amount: String?, name: String? = null) = PaESignInGame(
    packageName = packageName,
    name = name ?: "Name of $packageName",
    icon = "icon-of-$packageName",
    amount = amount?.let(::BigDecimal),
  )

  private val pending = PendingInstall(
    packageName = "com.dice",
    appName = "Dice Roll",
    rewardAmount = BigDecimal("10.68"),
    icon = "icon-of-com.dice",
  )

  @Test
  fun `Start earning with a rate shows the rate, the bonus in money and the games`() = scenario {
    m Given "a rate, a bonus of 50 units and two games that pay"
    val apps = listOf(app("a", 620), app("b", 450))

    m When "the screen is made"
    val info = paESignInInfo(PaESignInVariant.START, apps, null, bonusUnits = 50, rate = rate)

    m Then "it says the rate, the bonus as money, and shows both games with what they pay"
    assertEquals(PaESignInBody.Rewards(PaEUnitsPerMoney(100, "$1")), info.body)
    assertEquals(PaEValue.Money(BigDecimal("0.50")), info.bonus)
    assertEquals(listOf(game("a", "6.20"), game("b", "4.50")), info.games)
    assertTrue(info.showGamesRow)
  }

  @Test
  fun `Without a rate there is no money and no games, and the row goes with the list`() = scenario {
    m Given "no rate, a bonus of 50 units and a game that pays"
    val apps = listOf(app("a", 620))

    m When "the screen is made, with the list loaded and while it loads"
    val loaded = paESignInInfo(PaESignInVariant.START, apps, null, bonusUnits = 50, rate = null)
    val loading = paESignInInfo(PaESignInVariant.START, null, null, bonusUnits = 50, rate = null)

    m Then "the sentence has no rate, the bonus is in units and no game is shown"
    assertEquals(PaESignInBody.Rewards(null), loaded.body)
    assertEquals(PaEValue.Units(50), loaded.bonus)
    assertTrue(loaded.games.isEmpty())
    assertFalse(loaded.showGamesRow)
    m And "while the list loads the row keeps its place: the rate may only be late"
    assertTrue(loading.showGamesRow)
  }

  @Test
  fun `The game being installed comes first, also when the list does not have it`() = scenario {
    m Given "a pending install of a game that is not in the list"
    val apps = listOf(app("a", 620), app("b", 450))

    m When "the install screen is made"
    val info = paESignInInfo(PaESignInVariant.INSTALL, apps, pending, bonusUnits = 50, rate = rate)

    m Then "that game is first with its own icon and amount, and the sentence names it"
    assertEquals(
      listOf(game("com.dice", "10.68", "Dice Roll"), game("a", "6.20"), game("b", "4.50")),
      info.games
    )
    assertEquals(PaESignInBody.Install("Dice Roll"), info.body)
    assertEquals(PaEValue.Money(BigDecimal("0.50")), info.bonus)
  }

  @Test
  fun `The game being installed appears once when the list has it too`() = scenario {
    m Given "a pending install of a game the list has in second place"
    val apps = listOf(app("a", 620), app("com.dice", 1068), app("b", 450))

    m When "the install screen is made"
    val info = paESignInInfo(PaESignInVariant.INSTALL, apps, pending, null, rate)

    m Then "it is first, and not again in its place of the list"
    assertEquals(listOf("com.dice", "a", "b"), info.games.map { it.packageName })
  }

  @Test
  fun `The game being installed is shown before the list arrives and without a rate`() =
    scenario {
      m Given "a pending install whose amount is not known, a list still loading and no rate"
      val unknown = pending.copy(rewardAmount = null)

      m When "the install screen is made"
      val info = paESignInInfo(PaESignInVariant.INSTALL, null, unknown, null, rate = null)

      m Then "the game is shown alone, without an amount, and the row is there"
      assertEquals(listOf(game("com.dice", null, "Dice Roll")), info.games)
      assertTrue(info.showGamesRow)
    }

  @Test
  fun `The game being installed keeps its amount without a rate`() = scenario {
    m Given "a pending install whose amount is known, and no rate"

    m When "the install screen is made"
    val info = paESignInInfo(PaESignInVariant.INSTALL, emptyList(), pending, null, rate = null)

    m Then "the amount is shown: it was worked out where the install was asked for"
    assertEquals(listOf(game("com.dice", "10.68", "Dice Roll")), info.games)
  }

  @Test
  fun `The game being installed has no badge when it pays less than a cent`() = scenario {
    m Given "a pending install that pays less than a cent"
    val cheap = pending.copy(rewardAmount = BigDecimal("0.004"))

    m When "the install screen is made"
    val info = paESignInInfo(PaESignInVariant.INSTALL, emptyList(), cheap, null, rate)

    m Then "the game is shown without an amount"
    assertEquals(listOf(game("com.dice", null, "Dice Roll")), info.games)
  }

  @Test
  fun `The install screen without a pending install names no game`() = scenario {
    m Given "no pending install: the process was restarted on the screen"

    m When "the install screen is made"
    val info = paESignInInfo(PaESignInVariant.INSTALL, listOf(app("a", 620)), null, null, rate)

    m Then "the sentence is the general one and the list's games are shown"
    assertEquals(PaESignInBody.Install(null), info.body)
    assertEquals(listOf(game("a", "6.20")), info.games)
  }

  @ParameterizedTest
  @EnumSource(PaESignInVariant::class, names = ["START", "BONUS"])
  fun `A pending install is shown on the install screen only`(variant: PaESignInVariant) =
    scenario {
      m Given "a pending install left by an earlier screen"

      m When "another sign-in screen is made"
      val info = paESignInInfo(variant, emptyList(), pending, null, rate)

      m Then "the game is not shown and the sentence does not name it"
      assertTrue(info.games.isEmpty())
      assertFalse(info.body is PaESignInBody.Install)
    }

  @Test
  fun `The welcome bonus screen has no bonus chip`() = scenario {
    m Given "a bonus of 50 units and a rate"

    m When "the welcome bonus screen is made"
    val info = paESignInInfo(PaESignInVariant.BONUS, emptyList(), null, 50, rate)

    m Then "there is no chip: its sentence names the amount already"
    assertNull(info.bonus)
    assertEquals(PaESignInBody.Bonus, info.body)
  }

  @ParameterizedTest
  @EnumSource(PaESignInVariant::class, names = ["START", "INSTALL"])
  fun `No bonus on offer, or one of zero units, shows no chip`(variant: PaESignInVariant) =
    scenario {
      m Given "a guest with no bonus on offer (loading, claimed or refused), and a bonus of zero"

      m When "the screen is made"
      val none = paESignInInfo(variant, emptyList(), null, bonusUnits = null, rate = rate)
      val zero = paESignInInfo(variant, emptyList(), null, bonusUnits = 0, rate = rate)

      m Then "there is no chip"
      assertNull(none.bonus)
      assertNull(zero.bonus)
    }

  @Test
  fun `At most four games, each once, and none that pays less than a cent`() = scenario {
    m Given "a list with a game twice, one that pays nothing, one under a cent, and five more"
    val apps = listOf(
      app("a", 620), app("a", 620), app("zero", 0), app("b", 450), app("c", 310), app("d", 200),
      app("e", 100),
    )
    val cheap = ExchangeRate(countryCode = "US", rate = 0.001, creditsAmount = 100)

    m When "the screen is made"
    val info = paESignInInfo(PaESignInVariant.START, apps, null, null, rate)
    val underACent = paESignInInfo(PaESignInVariant.START, listOf(app("a", 100)), null, null, cheap)

    m Then "four games are kept, in the list's order, and the game under a cent is left out"
    assertEquals(listOf("a", "b", "c", "d"), info.games.map { it.packageName })
    assertTrue(underACent.games.isEmpty())
    assertFalse(underACent.showGamesRow)
  }

  @Test
  fun `The games row waits for the list, and is left out when the list ends empty`() = scenario {
    m Given "a rate"

    m When "the list is still loading, and when it ended with no game (empty or failed)"
    val loading = paESignInInfo(PaESignInVariant.START, null, null, null, rate)
    val ended = paESignInInfo(PaESignInVariant.START, emptyList(), null, null, rate)

    m Then "the row keeps its place while loading, and is left out once the list ended"
    assertTrue(loading.games.isEmpty())
    assertTrue(loading.showGamesRow)
    assertFalse(ended.showGamesRow)
  }

  @Test
  fun `On the install screen the row stays when the list ends empty`() = scenario {
    m Given "a pending install and a list that ended with no game"

    m When "the install screen is made"
    val info = paESignInInfo(PaESignInVariant.INSTALL, emptyList(), pending, null, rate)

    m Then "the row is there for the game being installed"
    assertEquals(listOf(game("com.dice", "10.68", "Dice Roll")), info.games)
    assertTrue(info.showGamesRow)
  }
}
