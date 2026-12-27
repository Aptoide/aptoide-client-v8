package com.aptoide.android.aptoidegames.play_and_earn.presentation.blocked

import androidx.annotation.StringRes
import com.aptoide.android.aptoidegames.R
import com.aptoide.android.aptoidegames.play_and_earn.presentation.analytics.PaEBlockedAction

/**
 * What a blocked Play & Earn screen says (AND-1007): what happened, whether the units are safe,
 * and what to do. A button only where the user can fix it there and then; never a support
 * button, at most a line pointing to Support in Settings.
 *
 * @param title what happened (AND-1031).
 * @param body only what the title does not say; null when it says it all.
 * @param unitsSafe draws "Your {n} units are safe." in the box under the body.
 * @param hint a second line in that box: how to fix it.
 * @param support the small line under everything, pointing to Support in Settings.
 * @param action the one button; the same values the analytics send, so they cannot drift.
 * @param link a text link under the button (AND-1026), told to the screen like [action].
 */
data class PaEBlockedMessage(
  @StringRes val title: Int,
  @StringRes val body: Int? = null,
  val unitsSafe: Boolean = false,
  @StringRes val hint: Int? = null,
  @StringRes val support: Int? = null,
  val action: PaEBlockedAction? = null,
  val link: PaEBlockedAction? = null,
) {
  companion object {
    /** The VPN, on the game's Rewards tab and on Redeem alike. */
    val Vpn = PaEBlockedMessage(
      title = R.string.play_and_earn_blocked_vpn_title,
      body = R.string.play_and_earn_blocked_vpn_body,
      unitsSafe = true,
      hint = R.string.play_and_earn_blocked_vpn_hint,
      support = R.string.play_and_earn_blocked_support_still,
      action = PaEBlockedAction.TRY_AGAIN,
    )
  }
}
