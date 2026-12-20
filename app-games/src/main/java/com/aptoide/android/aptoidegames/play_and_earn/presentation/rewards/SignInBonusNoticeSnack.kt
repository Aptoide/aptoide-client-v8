package com.aptoide.android.aptoidegames.play_and_earn.presentation.rewards

import androidx.annotation.StringRes
import androidx.compose.material.SnackbarDuration
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import androidx.hilt.navigation.compose.hiltViewModel
import com.aptoide.android.aptoidegames.R
import com.aptoide.android.aptoidegames.play_and_earn.presentation.analytics.PaEAnalytics
import com.aptoide.android.aptoidegames.play_and_earn.presentation.analytics.rememberPaEAnalytics
import kotlinx.coroutines.launch

/**
 * Says how a sign-in bonus claim ended when it was neither collected nor refused with a code
 * (AND-1009), whichever surface claimed it. A failure offers Retry, which claims again.
 *
 * @param showSnack shows a message, with an action label when not null, for a duration; true
 * when the action was tapped.
 */
@Composable
fun SignInBonusNoticeSnack(
  showSnack: suspend (message: String, actionLabel: String?, SnackbarDuration) -> Boolean,
) {
  val viewModel = hiltViewModel<SignInRewardViewModel>()
  val paeAnalytics = rememberPaEAnalytics()
  val context = LocalContext.current
  LaunchedEffect(viewModel) {
    viewModel.notice.collect { notice ->
      // Its own coroutine: the claim that told it is not held while the snack is shown.
      launch {
        val retry = (notice as? SignInBonusNotice.Failed)?.reward
        val retried = showSnack(
          context.getString(signInBonusNoticeMessage(notice)),
          retry?.let { context.getString(R.string.retry_button) },
          // Long enough to reach Retry.
          if (retry != null) SnackbarDuration.Long else SnackbarDuration.Short,
        )
        if (retry != null && retried) {
          viewModel.claim(retry)
          // The retry is a tap like the card's: its result is told by `pae_bonus_result`.
          paeAnalytics.sendPaERewardClaimed(
            source = PaEAnalytics.SOURCE_BONUS_RETRY,
            rewardType = retry.paERewardType,
            units = retry.units,
          )
        }
      }
    }
  }
}

@StringRes
internal fun signInBonusNoticeMessage(notice: SignInBonusNotice): Int = when (notice) {
  SignInBonusNotice.AlreadyCollected -> R.string.play_and_earn_bonus_already_collected
  SignInBonusNotice.NotAvailable -> R.string.play_and_earn_bonus_not_available
  is SignInBonusNotice.Failed -> R.string.play_and_earn_bonus_failed
}
