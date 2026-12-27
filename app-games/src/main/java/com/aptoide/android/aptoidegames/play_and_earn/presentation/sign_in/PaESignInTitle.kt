package com.aptoide.android.aptoidegames.play_and_earn.presentation.sign_in

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.aptoide.android.aptoidegames.R
import com.aptoide.android.aptoidegames.experiments.PAE_MONEY_ARM
import com.aptoide.android.aptoidegames.play_and_earn.presentation.app_view.formatPaEMoney
import com.aptoide.android.aptoidegames.play_and_earn.presentation.app_view.paeMoneyShown
import com.aptoide.android.aptoidegames.play_and_earn.presentation.units.formatMoneyShort
import java.math.BigDecimal

/** A sign-in screen's title, with the [amount] of money it names, if any (AND-1035). */
internal data class PaESignInTitle(@StringRes val text: Int, val amount: String? = null)

/** The sign-in screen's title in [arm]: the money arm names the [reward] of one redeem. */
internal fun paESignInTitle(arm: String, reward: BigDecimal): PaESignInTitle =
  if (arm == PAE_MONEY_ARM) {
    PaESignInTitle(R.string.play_and_earn_sign_in_earn_amount_title, formatMoneyShort(reward))
  } else {
    PaESignInTitle(R.string.play_and_earn_level_up_rewards_title)
  }

/**
 * The title of a game's sign-in prompt in [arm]: the money arm names what the game pays, written
 * as on the game's page; today's title when that is not known.
 */
internal fun paEInstallSignInTitle(arm: String, gameAmount: BigDecimal?): PaESignInTitle {
  val amount = paeMoneyShown(gameAmount)?.takeIf { arm == PAE_MONEY_ARM }
    ?: return PaESignInTitle(R.string.play_and_earn_install_sign_in_title)
  return PaESignInTitle(
    R.string.play_and_earn_install_sign_in_earn_up_to_title,
    formatPaEMoney(amount)
  )
}

@Composable
internal fun PaESignInTitle.string(): String =
  amount?.let { stringResource(text, it) } ?: stringResource(text)
