package com.aptoide.android.aptoidegames.play_and_earn.presentation.rewards.hub

import cm.aptoide.pt.play_and_earn.exchange.domain.ExchangeRate
import com.aptoide.android.aptoidegames.play_and_earn.presentation.analytics.PaERedeemBlockedBy
import com.aptoide.android.aptoidegames.play_and_earn.presentation.units.PaEBalance
import com.aptoide.android.aptoidegames.play_and_earn.presentation.units.PaEUnitsPerMoney
import com.aptoide.android.aptoidegames.play_and_earn.presentation.units.PaEValue
import com.aptoide.android.aptoidegames.play_and_earn.presentation.units.canRedeemByUnits
import com.aptoide.android.aptoidegames.play_and_earn.presentation.units.formatMoneyShort
import com.aptoide.android.aptoidegames.play_and_earn.presentation.units.isFirstRedeemWaiting
import com.aptoide.android.aptoidegames.play_and_earn.presentation.units.moneyMatchesReward
import com.aptoide.android.aptoidegames.play_and_earn.presentation.units.rewardAmount
import com.aptoide.android.aptoidegames.play_and_earn.presentation.units.unitsPerMoney
import com.aptoide.android.aptoidegames.play_and_earn.presentation.units.unitsToMoney
import java.math.BigDecimal
import java.time.Instant

/** "Redeem $5.00" when it can be pressed or waits for the first redeem; "Redeem at $5.00" below. */
enum class PaERedeemLabel { REDEEM, REDEEM_AT }

/** The balance card's Redeem button. [reward]: money with a rate, else the threshold in units. */
data class PaERedeemButton(
  val enabled: Boolean,
  val label: PaERedeemLabel,
  val reward: PaEValue,
  val blockedBy: PaERedeemBlockedBy,
)

/** The hub's top card for a guest or a signed-in user (a restricted account's is the hold card). */
sealed interface PaEHubCard {

  /**
   * @param bonus the welcome bonus, in money or units; null when not loaded: no amount (P12).
   * @param unitsPerMoney the rate sentence, when there is a rate.
   */
  data class Guest(val bonus: PaEValue?, val unitsPerMoney: PaEUnitsPerMoney?) : PaEHubCard

  data object BalanceLoading : PaEHubCard

  /** "Balance not available", with Retry. */
  data object BalanceFailed : PaEHubCard

  /**
   * @param headline the balance: money, or units when there is no rate or the numbers disagree.
   * @param target what [headline] counts towards ("of $5.00", "of 500 units").
   * @param toGo what is missing; null at or above the threshold.
   * @param firstRedeemAt the first-redeem line's time, only while that wait holds.
   * @param nextChangeAt when the card changes on its own (the wait ends): a timer redraws it.
   */
  data class Balance(
    val headline: PaEValue,
    val target: PaEValue,
    val progress: Float,
    val units: Long,
    val unitsPerMoney: PaEUnitsPerMoney?,
    val toGo: PaEValue?,
    val firstRedeemAt: Instant?,
    val redeem: PaERedeemButton,
    val nextChangeAt: Instant?,
  ) : PaEHubCard
}

/**
 * What the hub's top card shows (AND-1011, plan sections 3.4 and 3.5). Money only with a rate
 * (no rate: no money anywhere, the reward named by its units), and only when the threshold's
 * money and the reward amount are the same number; otherwise progress is in units and the
 * reward keeps its own amount. Redeem follows whole units and the first-redeem wait.
 *
 * @param configuredReward the client config's `redeem_reward_usd`, null when absent.
 * @param bonusUnits the welcome bonus offered to a guest; null when not loaded.
 */
fun paEHubCard(
  balance: PaEBalance,
  threshold: Long,
  rate: ExchangeRate?,
  configuredReward: BigDecimal?,
  firstRedeemAt: Instant?,
  now: Instant,
  bonusUnits: Int?,
): PaEHubCard {
  val units = when (balance) {
    PaEBalance.Guest -> return PaEHubCard.Guest(
      bonus = bonusUnits?.let { bonus ->
        unitsToMoney(bonus.toLong(), rate)?.takeIf { it.signum() > 0 }
          ?.let { PaEValue.Money(it) }
          ?: PaEValue.Units(bonus.toLong())
      },
      unitsPerMoney = unitsPerMoney(rate),
    )

    PaEBalance.Loading -> return PaEHubCard.BalanceLoading
    PaEBalance.Failed -> return PaEHubCard.BalanceFailed
    is PaEBalance.Loaded -> balance.units
  }

  val reward = rewardAmount(configuredReward)
  val inMoney = moneyMatchesReward(threshold, rate, reward)
  val money = if (inMoney) unitsToMoney(units, rate) else null
  val waiting = isFirstRedeemWaiting(firstRedeemAt, now)
  val enoughUnits = canRedeemByUnits(units, threshold)

  return PaEHubCard.Balance(
    headline = money?.let { PaEValue.Money(it) } ?: PaEValue.Units(units),
    target = if (money != null) PaEValue.Money(reward) else PaEValue.Units(threshold),
    progress = if (threshold > 0) (units.toFloat() / threshold).coerceIn(0f, 1f) else 1f,
    units = units,
    unitsPerMoney = unitsPerMoney(rate),
    toGo = when {
      enoughUnits -> null
      money != null -> PaEValue.Money(reward.subtract(money))
      else -> PaEValue.Units(threshold - units)
    },
    firstRedeemAt = firstRedeemAt.takeIf { waiting },
    redeem = PaERedeemButton(
      enabled = enoughUnits && !waiting,
      label = if (enoughUnits) PaERedeemLabel.REDEEM else PaERedeemLabel.REDEEM_AT,
      reward = if (unitsPerMoney(rate) != null) {
        PaEValue.Money(reward)
      } else {
        PaEValue.Units(threshold)
      },
      blockedBy = when {
        !enoughUnits -> PaERedeemBlockedBy.UNITS
        waiting -> PaERedeemBlockedBy.FIRST_REDEEM
        else -> PaERedeemBlockedBy.NONE
      },
    ),
    nextChangeAt = firstRedeemAt.takeIf { waiting },
  )
}

/** The top bar chip (AND-1011). */
sealed interface PaEChip {
  /** A signed-in user's balance, in money or units. */
  data class Balance(val value: PaEValue) : PaEChip

  /** "Earn $5" for a guest; [reward] null without a rate: "Earn rewards". */
  data class Guest(val reward: String?) : PaEChip
}

/**
 * The chip; null (no chip) while the balance is not known or could not be read. Money only where
 * the hub's card shows money (the same rate and mismatch rule): the two never say two figures.
 */
fun paEChip(
  balance: PaEBalance,
  threshold: Long,
  rate: ExchangeRate?,
  configuredReward: BigDecimal?,
): PaEChip? =
  when (balance) {
    PaEBalance.Guest -> PaEChip.Guest(
      reward = if (unitsPerMoney(rate) != null) {
        formatMoneyShort(rewardAmount(configuredReward))
      } else {
        null
      }
    )

    is PaEBalance.Loaded -> PaEChip.Balance(
      unitsToMoney(balance.units, rate)
        ?.takeIf { moneyMatchesReward(threshold, rate, rewardAmount(configuredReward)) }
        ?.let { PaEValue.Money(it) }
        ?: PaEValue.Units(balance.units)
    )

    PaEBalance.Loading, PaEBalance.Failed -> null
  }
