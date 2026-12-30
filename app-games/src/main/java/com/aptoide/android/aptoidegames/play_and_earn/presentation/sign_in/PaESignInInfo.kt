package com.aptoide.android.aptoidegames.play_and_earn.presentation.sign_in

import cm.aptoide.pt.play_and_earn.exchange.domain.ExchangeRate
import com.aptoide.android.aptoidegames.play_and_earn.presentation.rewards.hub.paEGuestBonus
import com.aptoide.android.aptoidegames.play_and_earn.presentation.units.PaEValue
import com.aptoide.android.aptoidegames.play_and_earn.presentation.units.rewardAmount
import com.aptoide.android.aptoidegames.play_and_earn.presentation.units.unitsPerMoney
import java.math.BigDecimal

/**
 * What the `steps` arm of the sign-in screen test shows (AND-1039), besides its fixed texts.
 *
 * @property bonus the welcome bonus chip; null for no chip.
 * @property game the game the first step names ("Install Dice Roll"); null for the general
 *   step, "Install a game from Rewards".
 * @property reward the reward the last step names ("…for a $5.00 code"); null without a rate:
 *   the step then names the codes, as no money is shown without one.
 */
internal data class PaESignInInfo(
  val bonus: PaEValue?,
  val game: String?,
  val reward: BigDecimal?,
)

/**
 * The `steps` sign-in screen.
 *
 * @param pendingGame the name of the game the guest asked to install, on the sign-in before
 *   an install; null on the others.
 * @param bonusUnits the welcome bonus on offer; null when there is none (not loaded, claimed
 *   or refused).
 * @param configuredReward the reward's amount as configured; null for the default.
 */
internal fun paESignInInfo(
  pendingGame: String?,
  bonusUnits: Int?,
  rate: ExchangeRate?,
  configuredReward: BigDecimal?,
): PaESignInInfo = PaESignInInfo(
  // A bonus of nothing is no bonus.
  bonus = paEGuestBonus(bonusUnits?.takeIf { it > 0 }, rate),
  game = pendingGame?.takeIf { it.isNotBlank() },
  // As on the Rewards screen, so both name the same reward.
  reward = rewardAmount(configuredReward).takeIf { unitsPerMoney(rate) != null },
)
