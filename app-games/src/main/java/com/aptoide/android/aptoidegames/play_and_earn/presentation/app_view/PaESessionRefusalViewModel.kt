package com.aptoide.android.aptoidegames.play_and_earn.presentation.app_view

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import cm.aptoide.pt.aptoide_network.play_and_earn.PaERefusal
import cm.aptoide.pt.aptoide_network.play_and_earn.PaERefusalCode
import cm.aptoide.pt.extensions.runPreviewable
import com.aptoide.android.aptoidegames.R
import com.aptoide.android.aptoidegames.play_and_earn.domain.sessions.PaESessionRefusals
import com.aptoide.android.aptoidegames.play_and_earn.domain.sessions.PaEVpnCheck
import com.aptoide.android.aptoidegames.play_and_earn.presentation.analytics.PaEAnalytics
import com.aptoide.android.aptoidegames.play_and_earn.presentation.analytics.PaEBlockedAction
import com.aptoide.android.aptoidegames.play_and_earn.presentation.analytics.PaEBlockedRetryResult
import com.aptoide.android.aptoidegames.play_and_earn.presentation.analytics.PaEBlockedSurface
import com.aptoide.android.aptoidegames.play_and_earn.presentation.blocked.PaEBlockedMessage
import com.aptoide.android.aptoidegames.play_and_earn.presentation.blocked.PaETryAgain
import com.aptoide.android.aptoidegames.play_and_earn.presentation.blocked.PaETryAgainState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

/**
 * What the game's Rewards tab says instead of its missions after a refusal (AND-950), and what
 * the user can do about it (AND-1007). Every play-blocking refusal says the units are safe.
 *
 * ACCOUNT_RESTRICTED (AND-951): the tab shows the hold screen instead, since that refusal
 * restricts the account (PaEAccountRestriction). When the backend's status has since said
 * otherwise while the session refusal still holds, PaERefusedView draws the full hold
 * (AND-1025), not this message; it stays as the hold's title and sentence for any other reader.
 */
fun PaERefusal.toMessage(): PaEBlockedMessage = when (code) {
  PaERefusalCode.ACCOUNT_RESTRICTED -> PaEBlockedMessage(
    title = R.string.play_and_earn_hold_title,
    body = R.string.play_and_earn_hold_generic_body,
    support = R.string.play_and_earn_hold_support,
  )

  PaERefusalCode.REGION_NOT_SUPPORTED -> PaEBlockedMessage(
    title = R.string.play_and_earn_refused_title,
    body = R.string.play_and_earn_blocked_region_body,
    unitsSafe = true,
    action = PaEBlockedAction.OTHER_GAMES,
  )

  // P7: no Try again. The verdict comes from the integrity check at session start, which the
  // phone cannot repeat on the spot. AND-1025: it is not a dead end either: other games are
  // the way forward, as for a country.
  PaERefusalCode.DEVICE_NOT_SUPPORTED -> PaEBlockedMessage(
    title = R.string.play_and_earn_refused_title,
    body = R.string.play_and_earn_blocked_device_body,
    unitsSafe = true,
    hint = R.string.play_and_earn_blocked_device_hint,
    support = R.string.play_and_earn_blocked_support_help,
    action = PaEBlockedAction.OTHER_GAMES,
  )

  PaERefusalCode.UPDATE_REQUIRED -> PaEBlockedMessage(
    title = R.string.play_and_earn_refused_title,
    body = R.string.play_and_earn_refused_update_body,
    unitsSafe = true,
    action = PaEBlockedAction.UPDATE,
  )

  PaERefusalCode.VPN_NOT_ALLOWED -> PaEBlockedMessage.Vpn

  PaERefusalCode.SIGN_IN_BONUS_DEVICE_LIMIT,
  PaERefusalCode.SIGN_IN_BONUS_NETWORK_LIMIT,
  PaERefusalCode.REDEEM_LIMIT,
  PaERefusalCode.INSTALL_LIMIT,
  PaERefusalCode.TOO_MANY_ATTEMPTS,
  PaERefusalCode.REDEEM_IN_PROGRESS,
  PaERefusalCode.REDEEM_UNDER_REVIEW,
  PaERefusalCode.REDEEM_REQUEST_MISMATCH,
  PaERefusalCode.REDEEM_OUTCOME_UNKNOWN -> PaEBlockedMessage(
    title = R.string.error_message_generic_title,
    body = R.string.error_message_generic_body,
  )
}

/**
 * The refusal of [packageName]'s last session start, as a message; null when there is none.
 * "Try again" (AND-1007) asks the phone whether the VPN is still on and, once it is off, clears
 * the VPN refusal so the missions show again. No request is sent: the next Play runs the
 * backend's own check as always.
 */
class PaESessionRefusalViewModel(
  packageName: String,
  private val paESessionRefusals: PaESessionRefusals,
  vpnCheck: PaEVpnCheck,
  private val clicked: (PaEBlockedSurface, String?, PaEBlockedAction) -> Unit,
  ended: (PaEBlockedSurface, String?, PaEBlockedRetryResult) -> Unit,
) : ViewModel() {

  val uiState: StateFlow<PaEBlockedMessage?> = paESessionRefusals.observe(packageName)
    .map { it?.toMessage() }
    .stateIn(viewModelScope, SharingStarted.Eagerly, null)

  /** The same refusal's code, for the analytics (AND-1000). */
  val code: StateFlow<PaERefusalCode?> = paESessionRefusals.observe(packageName)
    .map { it?.code }
    .stateIn(viewModelScope, SharingStarted.Eagerly, null)

  private val tryAgain = PaETryAgain(
    scope = viewModelScope,
    vpnCheck = vpnCheck,
    surface = PaEBlockedSurface.REWARDS_TAB,
    clicked = clicked,
    ended = ended,
  )

  val tryAgainState: StateFlow<PaETryAgainState> = tryAgain.state

  fun tryAgain() = tryAgain.tryAgain(code.value?.name) { paESessionRefusals.clearVpn() }

  /** The screen left: the next visit starts without the last check's note. */
  fun screenLeft() = tryAgain.forgetNote()

  /** A tap on the message's other buttons, told as it happens; the screen navigates. */
  fun actionClicked(action: PaEBlockedAction) =
    clicked(PaEBlockedSurface.REWARDS_TAB, code.value?.name, action)
}

@HiltViewModel
class PaESessionRefusalsProvider @Inject constructor(
  val paESessionRefusals: PaESessionRefusals,
  val vpnCheck: PaEVpnCheck,
  val analytics: PaEAnalytics,
) : ViewModel()

@Composable
fun rememberPaESessionRefusal(packageName: String): PaEBlockedMessage? = runPreviewable(
  preview = { null },
  real = {
    val uiState by paESessionRefusalViewModel(packageName).uiState.collectAsState()
    uiState
  }
)

/** The code of [packageName]'s session refusal, for the analytics (AND-1000). */
@Composable
fun rememberPaESessionRefusalCode(packageName: String): PaERefusalCode? = runPreviewable(
  preview = { null },
  real = {
    val code by paESessionRefusalViewModel(packageName).code.collectAsState()
    code
  }
)

@Composable
internal fun paESessionRefusalViewModel(packageName: String): PaESessionRefusalViewModel {
  val provider = hiltViewModel<PaESessionRefusalsProvider>()
  val vm: PaESessionRefusalViewModel = viewModel(
    viewModelStoreOwner = LocalContext.current as ViewModelStoreOwner,
    key = "paeSessionRefusal/$packageName",
    factory = object : ViewModelProvider.Factory {
      override fun <T : ViewModel> create(modelClass: Class<T>): T {
        @Suppress("UNCHECKED_CAST")
        return PaESessionRefusalViewModel(
          packageName = packageName,
          paESessionRefusals = provider.paESessionRefusals,
          vpnCheck = provider.vpnCheck,
          clicked = provider.analytics::sendPaEBlockedActionClick,
          ended = provider.analytics::sendPaEBlockedRetryResult,
        ) as T
      }
    }
  )
  return vm
}
