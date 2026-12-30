package com.aptoide.android.aptoidegames.play_and_earn.presentation.sign_in

import cm.aptoide.pt.play_and_earn.exchange.domain.ExchangeRate
import cm.aptoide.pt.test.gherkin.scenario
import com.aptoide.android.aptoidegames.play_and_earn.presentation.units.PaEValue
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import java.math.BigDecimal

// AND-1039: what the "steps" sign-in screen shows a guest.
internal class PaESignInInfoTest {

  // 100 units are worth one dollar.
  private val rate = ExchangeRate(countryCode = "US", rate = 1.0, creditsAmount = 100)

  @Test
  fun `With a rate the bonus is in money and the last step names the reward`() = scenario {
    m Given "a rate, a bonus of 50 units and the default reward"

    m When "the screen is made"
    val info = paESignInInfo(null, bonusUnits = 50, rate, null)

    m Then "the chip is the bonus as money, the reward is five dollars and no game is named"
    assertEquals(PaEValue.Money(BigDecimal("0.50")), info.bonus)
    assertEquals(0, BigDecimal(5).compareTo(info.reward))
    assertNull(info.game)
  }

  @Test
  fun `The last step names the configured reward`() = scenario {
    m Given "a rate and a reward configured as ten dollars"

    m When "the screen is made"
    val info = paESignInInfo(null, null, rate, BigDecimal("10.00"))

    m Then "the reward is the configured one"
    assertEquals(BigDecimal("10.00"), info.reward)
  }

  @Test
  fun `Without a rate there is no money on the screen`() = scenario {
    m Given "no rate and a bonus of 50 units"

    m When "the screen is made"
    val info = paESignInInfo(null, bonusUnits = 50, null, BigDecimal(5))

    m Then "the bonus is in units and the last step names no amount"
    assertEquals(PaEValue.Units(50), info.bonus)
    assertNull(info.reward)
  }

  @Test
  fun `The install screen names the game being installed`() = scenario {
    m Given "a guest who asked to install Dice Roll"

    m When "the install screen is made, with the name and without one"
    val named = paESignInInfo("Dice Roll", 50, rate, null)
    val blank = paESignInInfo(" ", 50, rate, null)
    val none = paESignInInfo(null, 50, rate, null)

    m Then "the first step names the game, or stays the general one"
    assertEquals("Dice Roll", named.game)
    assertNull(blank.game)
    assertNull(none.game)
    m And "the bonus chip is there as on Start earning"
    assertEquals(PaEValue.Money(BigDecimal("0.50")), named.bonus)
  }

  @Test
  fun `No bonus on offer, or one of zero units, shows no chip`() = scenario {
    m Given "a guest with no bonus on offer (loading, claimed or refused), and a bonus of zero"

    m When "the screen is made"
    val none = paESignInInfo(null, bonusUnits = null, rate, null)
    val zero = paESignInInfo(null, bonusUnits = 0, rate, null)

    m Then "there is no chip"
    assertNull(none.bonus)
    assertNull(zero.bonus)
  }
}
