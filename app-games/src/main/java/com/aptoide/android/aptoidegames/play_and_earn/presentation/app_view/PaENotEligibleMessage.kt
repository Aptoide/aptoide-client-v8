package com.aptoide.android.aptoidegames.play_and_earn.presentation.app_view

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.aptoide.android.aptoidegames.R
import com.aptoide.android.aptoidegames.home.rememberRewardsDestination
import com.aptoide.android.aptoidegames.play_and_earn.presentation.analytics.PaEBlockedAction
import com.aptoide.android.aptoidegames.play_and_earn.presentation.analytics.PaEBlockedSurface
import com.aptoide.android.aptoidegames.play_and_earn.presentation.analytics.rememberPaEAnalytics
import com.aptoide.android.aptoidegames.play_and_earn.presentation.blocked.PaEBlockedMessage
import com.aptoide.android.aptoidegames.play_and_earn.presentation.blocked.PaEBlockedView
import com.aptoide.android.aptoidegames.play_and_earn.presentation.rewards.playAndEarnNotEligibleInfoRoute
import com.aptoide.android.aptoidegames.play_and_earn.presentation.units.UnitsBalanceUiState
import com.aptoide.android.aptoidegames.play_and_earn.presentation.units.rememberUnitsBalanceUiState

/** The tracking partner's reason for an install it did not accept, as the backend sends it. */
internal const val REASON_PRIOR_INSTALL = "prior_install"

// Not a blocked view for `pae_blocked_shown` (AND-1024): the game's partner did not accept an
// install, which `pae_rewards_state_shown` already tells with its reason.

/**
 * What the Rewards tab says when the game's tracking partner did not accept the install
 * (AND-1007): another account on this phone already played the game (decision P5), or any other
 * reason, which the user cannot act on. Both texts name the game (`%1$s`).
 */
@StringRes
fun paeNotEligibleText(reason: String?): Int = when (reason) {
  REASON_PRIOR_INSTALL -> R.string.play_and_earn_not_eligible_prior_install_body
  else -> R.string.play_and_earn_not_eligible_rejected_body
}

/**
 * AND-1026: an install the game did not accept for no reason the user can read links to the
 * screen that explains why installs are not accepted; a prior install already says why.
 */
fun paeNotEligibleMessage(reason: String?) = PaEBlockedMessage(
  title = R.string.play_and_earn_refused_title,
  body = paeNotEligibleText(reason),
  unitsSafe = true,
  action = PaEBlockedAction.OTHER_GAMES,
  link = PaEBlockedAction.WHY.takeIf { reason != REASON_PRIOR_INSTALL },
)

/**
 * The not-eligible message of [packageName], with See other games. For the old Rewards view and
 * for the install stage that replaces it (C2).
 * @param gameName the game's name for the text; the installed app's label when null.
 */
@Composable
fun PaENotEligibleView(
  packageName: String,
  reason: String?,
  navigate: (String) -> Unit,
  modifier: Modifier = Modifier,
  gameName: String? = null,
) {
  val context = LocalContext.current
  val fallbackName = stringResource(R.string.play_and_earn_this_game)
  val name = gameName ?: remember(packageName) {
    runCatching {
      val pm = context.packageManager
      pm.getApplicationLabel(pm.getApplicationInfo(packageName, 0)).toString()
    }.getOrNull()
  } ?: fallbackName
  val units = (rememberUnitsBalanceUiState() as? UnitsBalanceUiState.Idle)?.availableUnits
  val rewardsDestination = rememberRewardsDestination()
  val paeAnalytics = rememberPaEAnalytics()
  PaEBlockedView(
    message = paeNotEligibleMessage(reason),
    units = units,
    bodyArg = name,
    modifier = modifier,
    onAction = { action ->
      paeAnalytics.sendPaEBlockedActionClick(PaEBlockedSurface.REWARDS_TAB, null, action)
      when (action) {
        PaEBlockedAction.WHY -> navigate(playAndEarnNotEligibleInfoRoute)
        else -> navigate(rewardsDestination)
      }
    },
  )
}
