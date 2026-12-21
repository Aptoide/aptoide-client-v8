package com.aptoide.android.aptoidegames.play_and_earn.presentation.app_view

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import cm.aptoide.pt.aptoide_network.play_and_earn.PaERefusal
import cm.aptoide.pt.aptoide_network.play_and_earn.PaERefusalCode
import cm.aptoide.pt.extensions.PreviewAll
import com.aptoide.android.aptoidegames.home.rememberRewardsDestination
import com.aptoide.android.aptoidegames.play_and_earn.presentation.analytics.PaEBlockedAction
import com.aptoide.android.aptoidegames.play_and_earn.presentation.analytics.PaEBlockedSurface
import com.aptoide.android.aptoidegames.play_and_earn.presentation.blocked.PaEBlockedShownEvent
import com.aptoide.android.aptoidegames.play_and_earn.presentation.blocked.PaEBlockedView
import com.aptoide.android.aptoidegames.play_and_earn.presentation.blocked.paEBlockedShown
import com.aptoide.android.aptoidegames.play_and_earn.presentation.blocked.rememberPaEUpdateApp
import com.aptoide.android.aptoidegames.play_and_earn.presentation.restricted.PaERestrictedHold
import com.aptoide.android.aptoidegames.play_and_earn.presentation.restricted.PaERestrictedShownEvent
import com.aptoide.android.aptoidegames.play_and_earn.presentation.restricted.rememberPaERestrictionInfo
import com.aptoide.android.aptoidegames.play_and_earn.presentation.units.UnitsBalanceUiState
import com.aptoide.android.aptoidegames.play_and_earn.presentation.units.rememberUnitsBalanceUiState
import com.aptoide.android.aptoidegames.theme.AptoideTheme

/**
 * Replaces the missions on the game's Rewards tab when the backend refused its session
 * (AND-950): they would not count. It says why, that the units are safe, and what to do
 * (AND-1007): Try again for a VPN, other games for a country, the update for an old app.
 */
@Composable
fun PaERefusedView(
  packageName: String,
  navigate: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  val viewModel = paESessionRefusalViewModel(packageName)
  val message by viewModel.uiState.collectAsState()
  val tryAgain by viewModel.tryAgainState.collectAsState()
  // The view model outlives this screen (one per game): leaving it forgets the last note.
  DisposableEffect(viewModel) { onDispose { viewModel.screenLeft() } }
  val units = (rememberUnitsBalanceUiState() as? UnitsBalanceUiState.Idle)?.availableUnits
  val rewardsDestination = rememberRewardsDestination()
  val updateApp = rememberPaEUpdateApp(navigate)
  val code by viewModel.code.collectAsState()
  // AND-1025: the short fallback of a restricted account is the full hold (units kept, still
  // play), not just its title and sentence.
  if (code == PaERefusalCode.ACCOUNT_RESTRICTED) {
    val info = rememberPaERestrictionInfo()
    // AND-1024: a hold is told as a hold, as everywhere else.
    PaERestrictedShownEvent(info)
    PaERestrictedHold(units = units, info = info, modifier = modifier)
    return
  }
  message?.let {
    // AND-1024: told once the code is known too; the message and the code are two flows.
    code?.let { refusal ->
      PaEBlockedShownEvent(paEBlockedShown(PaEBlockedSurface.REWARDS_TAB, refusal, it))
    }
    PaEBlockedView(
      message = it,
      units = units,
      tryAgain = tryAgain,
      modifier = modifier,
      onAction = { action ->
        when (action) {
          PaEBlockedAction.TRY_AGAIN -> viewModel.tryAgain()
          PaEBlockedAction.OTHER_GAMES,
          PaEBlockedAction.KEEP_EARNING -> {
            viewModel.actionClicked(action)
            navigate(rewardsDestination)
          }

          PaEBlockedAction.UPDATE -> {
            viewModel.actionClicked(action)
            updateApp()
          }

          // Not offered on this tab.
          PaEBlockedAction.SEE_HISTORY,
          PaEBlockedAction.WHY -> Unit
        }
      },
    )
  }
}

@PreviewAll
@Composable
private fun PaERefusedRegionPreview() {
  AptoideTheme {
    PaEBlockedView(
      message = PaERefusal(PaERefusalCode.REGION_NOT_SUPPORTED).toMessage(),
      units = 310,
      onAction = {},
    )
  }
}
