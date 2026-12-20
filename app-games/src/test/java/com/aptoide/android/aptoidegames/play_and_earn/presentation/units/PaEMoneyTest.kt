package com.aptoide.android.aptoidegames.play_and_earn.presentation.units

import cm.aptoide.pt.play_and_earn.exchange.domain.ExchangeRate
import cm.aptoide.pt.test.gherkin.scenario
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.math.BigDecimal

// AND-1011 (plan section 3.4): every number on the hub has one source and a stated fallback.
internal class PaEMoneyTest {

  private val usRate = ExchangeRate(countryCode = "US", rate = 1.0, creditsAmount = 100)

  @Test
  fun `Units turn into money rounded down, so a balance never reads higher than it is`() =
    scenario {
      m Given "the rate of 100 units for $1"

      m When "499, 500, 1 and 0 units are turned into money"
      val money = listOf(499L, 500L, 1L, 0L).map { unitsToMoney(it, usRate) }

      m Then "they are $4.99, $5.00, $0.01 and $0.00"
      assertEquals(
        listOf("4.99", "5.00", "0.01", "0.00").map(::BigDecimal),
        money
      )
    }

  @Test
  fun `A rate that would round up is cut down instead`() = scenario {
    m Given "a rate of 3 units for $1"
    val rate = ExchangeRate(countryCode = "US", rate = 1.0, creditsAmount = 3)

    m When "2 units are turned into money ($0.6666...)"
    val money = unitsToMoney(2L, rate)

    m Then "it is $0.66, not $0.67"
    assertEquals(BigDecimal("0.66"), money)
  }

  @Test
  fun `Without a usable rate there is no money at all`() = scenario {
    m Given "no rate, a rate for zero units, and a rate of nothing"
    val rates = listOf(
      null,
      usRate.copy(creditsAmount = 0),
      usRate.copy(creditsAmount = -100),
      usRate.copy(rate = 0.0),
    )

    m When "310 units are turned into money with each"
    val money = rates.map { unitsToMoney(310L, it) }

    m Then "there is none: the hub shows units only"
    money.forEach { assertNull(it) }
  }

  @Test
  fun `The reward amount comes from the config, or the constant`() = scenario {
    m Given "a config amount of 7.5, none, zero and a negative one"
    val configured = listOf(BigDecimal("7.5"), null, BigDecimal.ZERO, BigDecimal("-1"))

    m When "the reward amount is read for each"
    val amounts = configured.map { rewardAmount(it) }

    m Then "it is 7.5 when the config says so, $5.00 otherwise"
    assertEquals(
      listOf(BigDecimal("7.5"), REDEEM_AMOUNT, REDEEM_AMOUNT, REDEEM_AMOUNT),
      amounts
    )
    assertEquals(BigDecimal("5.00"), REDEEM_AMOUNT)
  }

  @Test
  fun `Money is written in dollars with two decimals`() = scenario {
    m Given "amounts of 3.1, 5, 7.5 and 1234.5"
    val amounts = listOf("3.1", "5", "7.5", "1234.5").map(::BigDecimal)

    m When "they are written"
    val texts = amounts.map(::formatMoney)

    m Then "they read $3.10, $5.00, $7.50 and $1234.50 in every country"
    assertEquals(listOf("$3.10", "$5.00", "$7.50", "$1234.50"), texts)
  }

  @Test
  fun `A whole amount is written without decimals in the short form`() = scenario {
    m Given "amounts of 5.00, 5, 7.5 and 0.5"
    val amounts = listOf("5.00", "5", "7.5", "0.5").map(::BigDecimal)

    m When "they are written short, for the guest chip"
    val texts = amounts.map(::formatMoneyShort)

    m Then "whole amounts lose the decimals, others keep two"
    assertEquals(listOf("$5", "$5", "$7.50", "$0.50"), texts)
  }

  @Test
  fun `The units-per-dollar line comes from the rate`() = scenario {
    m Given "the rate of 100 units for $1, one of 100 units for $1.50, and no rate"

    m When "the line is made for each"
    val lines = listOf(usRate, usRate.copy(rate = 1.5), null, usRate.copy(creditsAmount = 0))
      .map { unitsPerMoney(it) }

    m Then "it says 100 units = $1, 100 units = $1.50, and nothing without a usable rate"
    assertEquals(
      listOf(PaEUnitsPerMoney(100, "$1"), PaEUnitsPerMoney(100, "$1.50"), null, null),
      lines
    )
  }

  @Test
  fun `The threshold's money and the reward amount are checked against each other`() =
    scenario {
      m Given "a 500-unit threshold at 100 units for $1"

      m When "it is compared with rewards of $5.00, $5, $7.50, and with no rate"
      val matches = listOf(
        moneyMatchesReward(500L, usRate, BigDecimal("5.00")),
        moneyMatchesReward(500L, usRate, BigDecimal("5")),
        moneyMatchesReward(500L, usRate, BigDecimal("7.50")),
        moneyMatchesReward(500L, null, BigDecimal("5.00")),
      )

      m Then "only the same amount matches, whatever its decimals"
      assertEquals(listOf(true, true, false, false), matches)
    }

  @Test
  fun `Redeem is allowed by whole units, never by a rounded amount`() = scenario {
    m Given "a 500-unit threshold and every balance from 0 to 1,000 units"

    m When "each balance is checked"
    val allowed = (0L..1_000L).filter { canRedeemByUnits(it, 500L) }

    m Then "exactly the balances from 500 on may redeem"
    assertEquals((500L..1_000L).toList(), allowed)
    assertFalse(canRedeemByUnits(499L, 500L))
    assertTrue(canRedeemByUnits(500L, 500L))
  }
}
