package com.aptoide.android.aptoidegames.play_and_earn.presentation.rewards.hub

import cm.aptoide.pt.play_and_earn.exchange.domain.ExchangeRate
import cm.aptoide.pt.test.gherkin.scenario
import com.aptoide.android.aptoidegames.play_and_earn.presentation.analytics.PaERedeemBlockedBy
import com.aptoide.android.aptoidegames.play_and_earn.presentation.units.PaEBalance
import com.aptoide.android.aptoidegames.play_and_earn.presentation.units.PaEUnitsPerMoney
import com.aptoide.android.aptoidegames.play_and_earn.presentation.units.PaEValue
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.math.BigDecimal
import java.time.Instant

// AND-1011 (plan sections 3.4 and 3.5): what the hub's top card shows, for every input.
internal class PaEHubStateTest {

  private val usRate = ExchangeRate(countryCode = "US", rate = 1.0, creditsAmount = 100)
  private val now = Instant.parse("2026-12-20T10:00:00Z")
  private val inAnHour = now.plusSeconds(3_600)
  private val anHourAgo = now.minusSeconds(3_600)

  private fun card(
    balance: PaEBalance = PaEBalance.Loaded(310L),
    threshold: Long = 500L,
    rate: ExchangeRate? = usRate,
    reward: BigDecimal? = null,
    firstRedeemAt: Instant? = null,
    bonusUnits: Int? = null,
  ) = paEHubCard(
    balance = balance,
    threshold = threshold,
    rate = rate,
    configuredReward = reward,
    firstRedeemAt = firstRedeemAt,
    now = now,
    bonusUnits = bonusUnits,
  )

  private fun money(text: String) = PaEValue.Money(BigDecimal(text))

  @Test
  fun `Below the threshold the card shows money, progress and the distance`() = scenario {
    m Given "310 units, a 500-unit threshold, 100 units for $1, no first-redeem time"

    m When "the card is made"
    val card = card() as PaEHubCard.Balance

    m Then "it reads $3.10 of $5.00, 62%, 100 units = $1, $1.90 to go, Redeem at $5.00 disabled"
    assertEquals(money("3.10"), card.headline)
    assertEquals(money("5.00"), card.target)
    assertEquals(0.62f, card.progress, 0.0001f)
    assertEquals(310L, card.units)
    assertEquals(PaEUnitsPerMoney(100, "$1"), card.unitsPerMoney)
    assertEquals(money("1.90"), card.toGo)
    assertNull(card.firstRedeemAt)
    assertEquals(
      PaERedeemButton(
        enabled = false,
        label = PaERedeemLabel.REDEEM_AT,
        reward = money("5.00"),
        blockedBy = PaERedeemBlockedBy.UNITS,
      ),
      card.redeem
    )
    assertNull(card.nextChangeAt)
  }

  @Test
  fun `Below the threshold with the first redeem ahead, the line shows too`() = scenario {
    m Given "310 units and a first-redeem time in an hour"

    m When "the card is made"
    val card = card(firstRedeemAt = inAnHour) as PaEHubCard.Balance

    m Then "the line names the time, Redeem stays 'Redeem at', blocked by the units"
    assertEquals(inAnHour, card.firstRedeemAt)
    assertEquals(PaERedeemLabel.REDEEM_AT, card.redeem.label)
    assertFalse(card.redeem.enabled)
    assertEquals(PaERedeemBlockedBy.UNITS, card.redeem.blockedBy)
    assertEquals(inAnHour, card.nextChangeAt)
  }

  @Test
  fun `Below the threshold with the first redeem past or unknown, no line`() = scenario {
    m Given "310 units and a first-redeem time an hour ago, or none"

    m When "the cards are made"
    val cards = listOf(anHourAgo, null).map { card(firstRedeemAt = it) as PaEHubCard.Balance }

    m Then "neither shows the line, both wait for the units"
    cards.forEach {
      assertNull(it.firstRedeemAt)
      assertNull(it.nextChangeAt)
      assertEquals(PaERedeemBlockedBy.UNITS, it.redeem.blockedBy)
    }
  }

  @Test
  fun `At the threshold with the first redeem ahead, Redeem waits for it`() = scenario {
    m Given "500 units and a first-redeem time in an hour"

    m When "the card is made"
    val card = card(PaEBalance.Loaded(500L), firstRedeemAt = inAnHour) as PaEHubCard.Balance

    m Then "the line shows and Redeem $5.00 is disabled, blocked by the first redeem"
    assertEquals(inAnHour, card.firstRedeemAt)
    assertEquals(
      PaERedeemButton(
        enabled = false,
        label = PaERedeemLabel.REDEEM,
        reward = money("5.00"),
        blockedBy = PaERedeemBlockedBy.FIRST_REDEEM,
      ),
      card.redeem
    )
    assertEquals(inAnHour, card.nextChangeAt)
    assertNull(card.toGo)
  }

  @Test
  fun `At the threshold with the first redeem past or unknown, Redeem is enabled`() = scenario {
    m Given "500 units and a first-redeem time an hour ago, or none"

    m When "the cards are made"
    val cards = listOf(anHourAgo, null)
      .map { card(PaEBalance.Loaded(500L), firstRedeemAt = it) as PaEHubCard.Balance }

    m Then "Redeem $5.00 is enabled and nothing is blocked"
    cards.forEach {
      assertNull(it.firstRedeemAt)
      assertTrue(it.redeem.enabled)
      assertEquals(PaERedeemLabel.REDEEM, it.redeem.label)
      assertEquals(PaERedeemBlockedBy.NONE, it.redeem.blockedBy)
    }
  }

  @Test
  fun `The first-redeem time passing while the hub is open enables Redeem`() = scenario {
    m Given "500 units and a first-redeem time at a given instant"
    val at = now.plusSeconds(120)

    m When "the card is made just before, at and after that instant"
    val cards = listOf(at.minusMillis(1), at, at.plusMillis(1)).map { time ->
      paEHubCard(PaEBalance.Loaded(500L), 500L, usRate, null, at, time, null)
        as PaEHubCard.Balance
    }

    m Then "only from the instant on is Redeem enabled"
    assertEquals(listOf(false, true, true), cards.map { it.redeem.enabled })
  }

  @Test
  fun `Above the threshold the card shows the real balance and a full bar`() = scenario {
    m Given "740 units"

    m When "the card is made"
    val card = card(PaEBalance.Loaded(740L)) as PaEHubCard.Balance

    m Then "it reads $7.40, a full bar, no distance, and Redeem $5.00"
    assertEquals(money("7.40"), card.headline)
    assertEquals(1f, card.progress)
    assertNull(card.toGo)
    assertTrue(card.redeem.enabled)
    assertEquals(money("5.00"), card.redeem.reward)
  }

  @Test
  fun `Without a rate the card shows units only, and no money anywhere`() = scenario {
    m Given "310 units and no rate"

    m When "the card is made"
    val card = card(rate = null) as PaEHubCard.Balance

    m Then "it reads 310 of 500 units, 190 units to go, Redeem at 500 units"
    assertEquals(PaEValue.Units(310L), card.headline)
    assertEquals(PaEValue.Units(500L), card.target)
    assertNull(card.unitsPerMoney)
    assertEquals(PaEValue.Units(190L), card.toGo)
    assertEquals(PaEValue.Units(500L), card.redeem.reward)
  }

  @Test
  fun `A reward that disagrees with the threshold's money shows progress in units`() = scenario {
    m Given "a 500-unit threshold worth $5.00 and a configured reward of $7.50"

    m When "the card is made for 310 units"
    val card = card(reward = BigDecimal("7.50")) as PaEHubCard.Balance

    m Then "progress is in units and the reward keeps its own amount"
    assertEquals(PaEValue.Units(310L), card.headline)
    assertEquals(PaEValue.Units(500L), card.target)
    assertEquals(PaEValue.Units(190L), card.toGo)
    assertEquals(money("7.50"), card.redeem.reward)
  }

  @Test
  fun `A configured reward that matches is used`() = scenario {
    m Given "a 750-unit threshold and a configured reward of $7.50"

    m When "the card is made for 310 units"
    val card = card(threshold = 750L, reward = BigDecimal("7.5")) as PaEHubCard.Balance

    m Then "it reads $3.10 of $7.50, $4.40 to go"
    assertEquals(money("3.10"), card.headline)
    assertEquals(PaEValue.Money(BigDecimal("7.5")), card.target)
    assertEquals(PaEValue.Money(BigDecimal("4.40")), card.toGo)
  }

  @Test
  fun `A balance not loaded yet or failed has its own card`() = scenario {
    m Given "a balance still loading, and one that failed"

    m When "the cards are made"
    val cards = listOf(PaEBalance.Loading, PaEBalance.Failed).map { card(it) }

    m Then "they are the placeholder and the not-available card"
    assertEquals(listOf(PaEHubCard.BalanceLoading, PaEHubCard.BalanceFailed), cards)
  }

  @Test
  fun `A guest is offered the bonus in money`() = scenario {
    m Given "a guest, a 50-unit welcome bonus and the rate"

    m When "the card is made"
    val card = card(PaEBalance.Guest, bonusUnits = 50)

    m Then "it offers $0.50 and says 100 units = $1"
    assertEquals(PaEHubCard.Guest(money("0.50"), PaEUnitsPerMoney(100, "$1")), card)
  }

  @Test
  fun `A guest without the bonus loaded is offered no amount`() = scenario {
    m Given "a guest whose bonus could not be loaded"

    m When "the card is made"
    val card = card(PaEBalance.Guest, bonusUnits = null)

    m Then "it has no amount: Sign in to start earning (P12)"
    assertEquals(PaEHubCard.Guest(null, PaEUnitsPerMoney(100, "$1")), card)
  }

  @Test
  fun `A guest without the rate is offered the bonus in units`() = scenario {
    m Given "a guest, a 50-unit bonus and no rate"

    m When "the card is made"
    val card = card(PaEBalance.Guest, rate = null, bonusUnits = 50)

    m Then "it offers 50 units, with no money line"
    assertEquals(PaEHubCard.Guest(PaEValue.Units(50L), null), card)
  }

  @Test
  fun `The chip shows money, units, or the guest's offer`() = scenario {
    m Given "a signed-in user with and without the rate, guests with and without it, and others"

    m When "the chip is made for each"
    val chips = listOf(
      paEChip(PaEBalance.Loaded(310L), 500L, usRate, null),
      paEChip(PaEBalance.Loaded(310L), 500L, null, null),
      paEChip(PaEBalance.Guest, 500L, usRate, null),
      paEChip(PaEBalance.Guest, 500L, usRate, BigDecimal("7.5")),
      paEChip(PaEBalance.Guest, 500L, null, null),
      paEChip(PaEBalance.Loading, 500L, usRate, null),
      paEChip(PaEBalance.Failed, 500L, usRate, null),
    )

    m Then "$3.10, 310, Earn $5, Earn $7.50, Earn rewards, and nothing while not known"
    assertEquals(
      listOf(
        PaEChip.Balance(money("3.10")),
        PaEChip.Balance(PaEValue.Units(310L)),
        PaEChip.Guest("$5"),
        PaEChip.Guest("$7.50"),
        PaEChip.Guest(null),
        null,
        null,
      ),
      chips
    )
  }

  @Test
  fun `The chip says units when the threshold's money is not the reward, as the card does`() =
    scenario {
      m Given "310 units, a threshold of 25 units ($0.25 at the rate) and a $5.00 reward"
      val balance = PaEBalance.Loaded(310L)

      m When "the chip is made"
      val chip = paEChip(balance, 25L, usRate, null)

      m Then "it shows 310 units, the figure the hub's card shows"
      assertEquals(PaEChip.Balance(PaEValue.Units(310L)), chip)
    }
}
