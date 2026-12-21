package com.aptoide.android.aptoidegames.play_and_earn.presentation.rewards

import androidx.annotation.StringRes
import androidx.compose.material.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import cm.aptoide.pt.aptoide_network.play_and_earn.PaERefusalCode
import com.aptoide.android.aptoidegames.R
import com.aptoide.android.aptoidegames.play_and_earn.domain.sessions.PaEVpnCheck
import com.aptoide.android.aptoidegames.play_and_earn.domain.sessions.PaEVpnCheckResult
import com.aptoide.android.aptoidegames.play_and_earn.presentation.analytics.PaEAnalytics
import com.aptoide.android.aptoidegames.play_and_earn.presentation.analytics.PaEBlockedAction
import com.aptoide.android.aptoidegames.play_and_earn.presentation.analytics.PaEBlockedSurface
import com.aptoide.android.aptoidegames.play_and_earn.presentation.analytics.rememberPaEAnalytics
import com.aptoide.android.aptoidegames.play_and_earn.presentation.blocked.PaEBlockedShown
import com.aptoide.android.aptoidegames.play_and_earn.presentation.blocked.PaETryAgain
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Says why the sign-in bonus the user just claimed was refused (AND-953), as the offer ends at
 * once. Shown only right after the user's own claim; a bonus found refused later says nothing.
 * AND-1007: a VPN refusal offers Try again, which checks the phone and only then claims again.
 *
 * @param showSnack shows a message, with a button when the label is not null, and returns how
 * the snack ended.
 */
@Composable
fun SignInBonusRefusedSnack(
  showSnack: suspend (message: String, actionLabel: String?) -> SnackbarResult,
) {
  val viewModel = hiltViewModel<SignInRewardViewModel>()
  val tryAgainViewModel = hiltViewModel<SignInBonusTryAgainViewModel>()
  val context = LocalContext.current
  val analytics = rememberPaEAnalytics()
  LaunchedEffect(viewModel) {
    viewModel.refusedEvent.collect { code ->
      val message = signInBonusRefusedMessage(code) ?: return@collect
      // AND-1024: told once per snack.
      signInBonusBlockedShown(code, message).send(analytics)
      // Not awaited here: the next refusal is heard while this snack is still up.
      launch {
        val result = showSnack(
          context.getString(message.text),
          if (message.tryAgain) {
            context.getString(R.string.play_and_earn_blocked_try_again_button)
          } else {
            null
          },
        )
        if (result == SnackbarResult.ActionPerformed) tryAgainViewModel.tryAgain()
      }
    }
  }
  LaunchedEffect(tryAgainViewModel) {
    tryAgainViewModel.notes.collect { note -> launch { showSnack(context.getString(note), null) } }
  }
}

/**
 * The text for a refused sign-in bonus, or null for a code that is not about the bonus.
 * @param tryAgain the user can fix it on the spot: a VPN (AND-964), turned off.
 */
data class SignInBonusRefusedMessage(
  @StringRes val text: Int,
  val tryAgain: Boolean = false,
)

/** The short form of each blocked screen's text (AND-1007), for a snack. */
internal fun signInBonusRefusedMessage(code: PaERefusalCode): SignInBonusRefusedMessage? =
  when (code) {
    PaERefusalCode.ACCOUNT_RESTRICTED -> R.string.play_and_earn_bonus_refused_hold
    PaERefusalCode.REGION_NOT_SUPPORTED -> R.string.play_and_earn_bonus_refused_region
    PaERefusalCode.DEVICE_NOT_SUPPORTED -> R.string.play_and_earn_bonus_refused_device
    PaERefusalCode.UPDATE_REQUIRED -> R.string.play_and_earn_bonus_refused_update
    PaERefusalCode.VPN_NOT_ALLOWED -> R.string.play_and_earn_bonus_refused_vpn
    PaERefusalCode.SIGN_IN_BONUS_DEVICE_LIMIT ->
      R.string.play_and_earn_refused_bonus_device_limit_body

    PaERefusalCode.SIGN_IN_BONUS_NETWORK_LIMIT -> R.string.play_and_earn_bonus_refused_network_limit

    PaERefusalCode.REDEEM_LIMIT,
    PaERefusalCode.INSTALL_LIMIT,
    PaERefusalCode.TOO_MANY_ATTEMPTS,
    PaERefusalCode.REDEEM_IN_PROGRESS,
    PaERefusalCode.REDEEM_UNDER_REVIEW,
    PaERefusalCode.REDEEM_REQUEST_MISMATCH,
    PaERefusalCode.REDEEM_OUTCOME_UNKNOWN -> null
  }?.let { SignInBonusRefusedMessage(it, tryAgain = code == PaERefusalCode.VPN_NOT_ALLOWED) }

/** A bonus refusal snack as `pae_blocked_shown` tells it (AND-1024): Try again, or nothing. */
internal fun signInBonusBlockedShown(code: PaERefusalCode, message: SignInBonusRefusedMessage) =
  PaEBlockedShown(
    surface = PaEBlockedSurface.BONUS,
    code = code,
    action = PaEBlockedAction.TRY_AGAIN.takeIf { message.tryAgain },
  )

/**
 * "Try again" on the bonus snack after a VPN refusal (AND-1007, T8): the bonus is claimed again
 * only once the phone no longer reports a VPN. A claim already granted meanwhile is answered
 * "already collected" and shows as collected.
 */
@HiltViewModel
class SignInBonusTryAgainViewModel @Inject constructor(
  private val signInRewardRepository: SignInRewardRepository,
  vpnCheck: PaEVpnCheck,
  analytics: PaEAnalytics,
) : ViewModel() {

  private val tryAgain = PaETryAgain(
    scope = viewModelScope,
    vpnCheck = vpnCheck,
    surface = PaEBlockedSurface.BONUS,
    clicked = analytics::sendPaEBlockedActionClick,
    ended = analytics::sendPaEBlockedRetryResult,
  )

  /** What to tell after a check that sent nothing: the VPN is still on, or it could not tell. */
  val notes: Flow<Int> = tryAgain.state
    .filter { it.resting }
    .mapNotNull {
      when (it.lastResult) {
        PaEVpnCheckResult.STILL_ON -> R.string.play_and_earn_blocked_vpn_still_on
        PaEVpnCheckResult.UNKNOWN -> R.string.play_and_earn_blocked_check_failed
        PaEVpnCheckResult.OFF,
        null -> null
      }
    }
    // Not replayed: a snack shown once must not show again when the screen is rebuilt.
    .shareIn(viewModelScope, SharingStarted.Eagerly, replay = 0)

  fun tryAgain() = tryAgain.tryAgain(PaERefusalCode.VPN_NOT_ALLOWED.name) {
    (signInRewardRepository.rewardState.value as? RewardState.Unclaimed)
      ?.let { signInRewardRepository.claimReward(it.reward) }
  }
}
