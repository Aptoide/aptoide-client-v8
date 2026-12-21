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
        val failed = notice as? SignInBonusNotice.Failed
        val retried = showSnack(
          context.getString(signInBonusNoticeMessage(notice)),
          failed?.let { context.getString(R.string.retry_button) },
          // Long enough to reach Retry.
          if (failed != null) SnackbarDuration.Long else SnackbarDuration.Short,
        )
        // The retry is a tap like the card's, told only when a request was sent: its result is
        // told by `pae_bonus_result`.
        if (failed != null && retried && viewModel.retry(failed)) {
          paeAnalytics.sendPaERewardClaimed(
            source = PaEAnalytics.SOURCE_BONUS_RETRY,
            rewardType = failed.reward.paERewardType,
            units = failed.reward.units,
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
