package com.aptoide.android.aptoidegames.play_and_earn.presentation.rewards.hub

import cm.aptoide.pt.aptoide_network.play_and_earn.PaERefusal
import cm.aptoide.pt.aptoide_network.play_and_earn.PaERefusalCode
import cm.aptoide.pt.play_and_earn.exchange.domain.ExchangeRate
import com.aptoide.android.aptoidegames.R
import com.aptoide.android.aptoidegames.experiments.PAE_MONEY_ARM
import com.aptoide.android.aptoidegames.play_and_earn.presentation.analytics.PaEBlockedAction
import com.aptoide.android.aptoidegames.play_and_earn.presentation.analytics.PaEBlockedSurface
import com.aptoide.android.aptoidegames.play_and_earn.presentation.analytics.PaERedeemBlockedBy
import com.aptoide.android.aptoidegames.play_and_earn.presentation.app_view.toMessage
import com.aptoide.android.aptoidegames.play_and_earn.presentation.blocked.PaEBlockedMessage
import com.aptoide.android.aptoidegames.play_and_earn.presentation.blocked.PaEBlockedShown
import com.aptoide.android.aptoidegames.play_and_earn.presentation.blocked.paEBlockedShown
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

/**
 * The balance card's Redeem button. [reward] is always money: the reward's own amount, which
 * never depends on the rate or the units (AND-1022).
 */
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

  /** The balance refused for [code]: that refusal's message (AND-1026, [paEHubBalanceMessage]). */
  data class BalanceRefused(val code: PaERefusalCode) : PaEHubCard

  /**
   * @param headline the balance: money, or units when there is no rate or the numbers disagree.
   * @param target what [headline] counts towards ("of $5.00", "of 500 units").
   * @param toGo the units still missing, always in units; null at or above the threshold.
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
 * What the hub's top card shows (AND-1011, plan sections 3.4 and 3.5). Progress is in money only
 * with a rate, and only when the threshold's money and the reward amount are the same number;
 * otherwise progress is in units. Redeem always names the reward's own amount in money
 * (AND-1022), and follows whole units and the first-redeem wait.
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
      bonus = paEGuestBonus(bonusUnits, rate),
      unitsPerMoney = unitsPerMoney(rate),
    )

    PaEBalance.Loading -> return PaEHubCard.BalanceLoading
    PaEBalance.Failed -> return PaEHubCard.BalanceFailed
    is PaEBalance.Refused -> return if (balance.code in HUB_BALANCE_REFUSALS) {
      PaEHubCard.BalanceRefused(balance.code)
    } else {
      PaEHubCard.BalanceFailed
    }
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
    // In units even with a rate: the threshold is what the user plays towards (AND-1027).
    toGo = if (enoughUnits) null else PaEValue.Units(threshold - units),
    firstRedeemAt = firstRedeemAt.takeIf { waiting },
    redeem = PaERedeemButton(
      enabled = enoughUnits && !waiting,
      label = if (enoughUnits) PaERedeemLabel.REDEEM else PaERedeemLabel.REDEEM_AT,
      reward = PaEValue.Money(reward),
      blockedBy = when {
        !enoughUnits -> PaERedeemBlockedBy.UNITS
        waiting -> PaERedeemBlockedBy.FIRST_REDEEM
        else -> PaERedeemBlockedBy.NONE
      },
    ),
    nextChangeAt = firstRedeemAt.takeIf { waiting },
  )
}

/**
 * The welcome bonus as a guest reads it: in money when there is a rate that gives it a value,
 * in units otherwise; null when the bonus is not known. The hub's sign-in card and the sign-in
 * screens (AND-1039) say it the same way.
 */
fun paEGuestBonus(bonusUnits: Int?, rate: ExchangeRate?): PaEValue? = bonusUnits?.let { bonus ->
  unitsToMoney(bonus.toLong(), rate)?.takeIf { it.signum() > 0 }
    ?.let { PaEValue.Money(it) }
    ?: PaEValue.Units(bonus.toLong())
}

/**
 * The top bar chip (AND-1011). A balance is always in units, never in money (João, 2026-12-21:
 * showing a balance in money there is a legal risk). A guest has no balance: the chip says
 * "Earn", or "Earn $5" in the money arm of the AND-1035 test, the value of one reward.
 */
sealed interface PaEChip {
  /** A signed-in user's balance, in units. */
  data class Balance(val units: Long) : PaEChip

  /** "Earn", next to the coin, or "Earn $5" with an [amount]. */
  data class Guest(val amount: String?) : PaEChip
}

/**
 * The chip; null (no chip) while the balance is not known or could not be read.
 *
 * @param arm the arm of the AND-1035 test: it changes a guest's chip only.
 * @param reward what one redeem is worth.
 */
fun paEChip(balance: PaEBalance, arm: String, reward: BigDecimal): PaEChip? = when (balance) {
  PaEBalance.Guest -> PaEChip.Guest(
    amount = formatMoneyShort(reward).takeIf { arm == PAE_MONEY_ARM }
  )
  is PaEBalance.Loaded -> PaEChip.Balance(balance.units)
  PaEBalance.Loading, PaEBalance.Failed, is PaEBalance.Refused -> null
}

/**
 * The refusals the hub's balance card explains (AND-1026): the others (the redeem limits, the
 * bonus limits) say nothing about the balance, and keep "Balance not available" with Try again.
 * A hold is not here: the hold screen, which the restriction check opens, says it in full; the
 * balance read alone does not report it to that check.
 */
private val HUB_BALANCE_REFUSALS = setOf(
  PaERefusalCode.VPN_NOT_ALLOWED,
  PaERefusalCode.REGION_NOT_SUPPORTED,
  PaERefusalCode.DEVICE_NOT_SUPPORTED,
  PaERefusalCode.UPDATE_REQUIRED,
)

/**
 * What the balance card says when refused (AND-1026): the game Rewards tab's message, as on
 * Redeem; the VPN's with its Try again. No "See other games" or "Keep earning" button: the hub
 * is where those lead, and its games are right below the card. The country has its own title
 * (AND-1031): the tab's speaks of "this game", and the hub has none open.
 */
fun paEHubBalanceMessage(code: PaERefusalCode): PaEBlockedMessage {
  val message = PaERefusal(code).toMessage()
  return when {
    code == PaERefusalCode.REGION_NOT_SUPPORTED ->
      message.copy(title = R.string.play_and_earn_blocked_region_hub_title, action = null)

    message.action == PaEBlockedAction.OTHER_GAMES ||
      message.action == PaEBlockedAction.KEEP_EARNING -> message.copy(action = null)

    else -> message
  }
}

/**
 * The hub balance card as `pae_blocked_shown` tells it (AND-1024): a refused balance with its
 * message's button, "Balance not available" with Try again; null for the cards that are not
 * blocked.
 */
fun paEHubBlockedShown(card: PaEHubCard): PaEBlockedShown? = when (card) {
  PaEHubCard.BalanceFailed ->
    PaEBlockedShown(PaEBlockedSurface.HUB_BALANCE, null, PaEBlockedAction.TRY_AGAIN)

  is PaEHubCard.BalanceRefused ->
    paEBlockedShown(PaEBlockedSurface.HUB_BALANCE, card.code, paEHubBalanceMessage(card.code))

  is PaEHubCard.Guest,
  PaEHubCard.BalanceLoading,
  is PaEHubCard.Balance -> null
}
