package com.aptoide.android.aptoidegames.play_and_earn.presentation.units

import cm.aptoide.pt.play_and_earn.exchange.domain.ExchangeRate
import java.math.BigDecimal
import java.math.RoundingMode

/**
 * Play & Earn's money rules (AND-1011, plan section 3.4). Every number the hub shows has one
 * source and a stated fallback, so the app never advertises an amount the user does not get:
 * - units to money only through the exchange rate, rounded down; no rate, balances and progress
 *   stay in units;
 * - the reward's value from the client config, else [REDEEM_AMOUNT]; never from the units or the
 *   rate, so Redeem always names it in money (AND-1022);
 * - whether a redeem is allowed from whole units, never from a written amount.
 * Amounts are dollars in every country (T17).
 */

/** What one redeem is worth when the client config does not say (AND-963). */
val REDEEM_AMOUNT: BigDecimal = BigDecimal("5.00")

/** A number the hub shows: money when the rate allows it, units otherwise. */
sealed interface PaEValue {
  data class Money(val amount: BigDecimal) : PaEValue
  data class Units(val units: Long) : PaEValue
}

/** "100 units = $1": [money] is already written. */
data class PaEUnitsPerMoney(val units: Int, val money: String)

/**
 * What [units] are worth at [rate], cut down to the cent so a balance never reads higher than it
 * is. Null without a usable rate: the screen then shows units only.
 */
fun unitsToMoney(units: Long, rate: ExchangeRate?): BigDecimal? {
  if (rate == null || rate.creditsAmount <= 0 || !(rate.rate > 0.0) || !rate.rate.isFinite()) {
    return null
  }
  return BigDecimal.valueOf(units)
    .multiply(BigDecimal.valueOf(rate.rate))
    .divide(BigDecimal.valueOf(rate.creditsAmount.toLong()), 2, RoundingMode.DOWN)
}

/** The value of one redeem: the client config's `redeem_reward_usd` when usable (T11). */
fun rewardAmount(configured: BigDecimal?): BigDecimal =
  configured?.takeIf { it.signum() > 0 } ?: REDEEM_AMOUNT

/** "$3.10": dollars with two decimals, whatever the phone's language. */
fun formatMoney(amount: BigDecimal): String =
  "$" + amount.setScale(2, RoundingMode.DOWN).toPlainString()

/** "$5" for a whole amount, "$7.50" otherwise: the guest chip's short form. */
fun formatMoneyShort(amount: BigDecimal): String =
  if (amount.signum() == 0 || amount.stripTrailingZeros().scale() <= 0) {
    "$" + amount.setScale(0, RoundingMode.DOWN).toPlainString()
  } else {
    formatMoney(amount)
  }

/** The rate as the hub writes it ("100 units = $1"); null without a usable rate. */
fun unitsPerMoney(rate: ExchangeRate?): PaEUnitsPerMoney? {
  if (rate == null || rate.creditsAmount <= 0 || !(rate.rate > 0.0) || !rate.rate.isFinite()) {
    return null
  }
  return PaEUnitsPerMoney(rate.creditsAmount, formatMoneyShort(BigDecimal.valueOf(rate.rate)))
}

/**
 * Whether the threshold's money and the reward amount are the same number. When they are not
 * (or there is no rate), the card must not write "$3.10 of $5.00" with numbers that disagree.
 */
fun moneyMatchesReward(threshold: Long, rate: ExchangeRate?, reward: BigDecimal): Boolean =
  unitsToMoney(threshold, rate)?.compareTo(reward) == 0

/** A redeem is allowed by whole units only. */
fun canRedeemByUnits(units: Long, threshold: Long): Boolean = units >= threshold
