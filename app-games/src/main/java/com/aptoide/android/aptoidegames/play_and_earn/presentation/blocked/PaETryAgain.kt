package com.aptoide.android.aptoidegames.play_and_earn.presentation.blocked

import com.aptoide.android.aptoidegames.play_and_earn.domain.sessions.PaEVpnCheck
import com.aptoide.android.aptoidegames.play_and_earn.domain.sessions.PaEVpnCheckResult
import com.aptoide.android.aptoidegames.play_and_earn.presentation.analytics.PaEBlockedAction
import com.aptoide.android.aptoidegames.play_and_earn.presentation.analytics.PaEBlockedRetryResult
import com.aptoide.android.aptoidegames.play_and_earn.presentation.analytics.PaEBlockedSurface
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * @param checking the phone is being asked; the button shows progress.
 * @param resting the check just ended; the button rests for [PaETryAgain.REST_MILLIS].
 * @param lastResult what the last check found, for the "VPN still on" note.
 */
data class PaETryAgainState(
  val checking: Boolean = false,
  val resting: Boolean = false,
  val lastResult: PaEVpnCheckResult? = null,
) {
  val enabled: Boolean get() = !checking && !resting
}

/**
 * "Try again" on a VPN refusal (AND-1007, T8): asks the phone, never the backend, and runs
 * [tryAgain]'s fix only once the VPN is off. One check at a time; the button rests a moment
 * after each, so a user tapping in a loop does not read the network in a loop.
 *
 * Each accepted tap is told once as a click and once as a result ([clicked], [ended]), the
 * result also when the check fails or the screen goes first, so the two always pair up.
 */
class PaETryAgain(
  private val scope: CoroutineScope,
  private val vpnCheck: PaEVpnCheck,
  private val surface: PaEBlockedSurface,
  private val clicked: (PaEBlockedSurface, String?, PaEBlockedAction) -> Unit,
  private val ended: (PaEBlockedSurface, String?, PaEBlockedRetryResult) -> Unit,
) {

  private val _state = MutableStateFlow(PaETryAgainState())
  val state: StateFlow<PaETryAgainState> = _state.asStateFlow()

  private var job: Job? = null

  /**
   * @param code the refusal's code, for the analytics.
   * @param onOff the fix, run once the phone no longer reports a VPN.
   */
  fun tryAgain(code: String?, onOff: () -> Unit) {
    if (job?.isActive == true || !_state.value.enabled) return
    clicked(surface, code, PaEBlockedAction.TRY_AGAIN)
    _state.update { it.copy(checking = true) }
    job = scope.launch {
      val result = try {
        vpnCheck.check()
      } catch (e: CancellationException) {
        // The screen went before the answer: nothing runs, but the tap still has its result.
        ended(surface, code, PaEBlockedRetryResult.ERROR)
        _state.update { it.copy(checking = false) }
        throw e
      } catch (e: Exception) {
        PaEVpnCheckResult.UNKNOWN
      }
      ended(surface, code, result.toRetryResult())
      _state.update { PaETryAgainState(resting = true, lastResult = result) }
      try {
        if (result == PaEVpnCheckResult.OFF) onOff()
        delay(REST_MILLIS)
      } finally {
        // Also when the fix fails: the button must not stay off for the screen's life.
        _state.update { it.copy(resting = false) }
      }
    }
  }

  /**
   * Drops the last check's note, for a screen shown again later: "VPN still on" answers a tap,
   * and must not greet a refusal nobody has tried yet.
   */
  fun forgetNote() = _state.update { it.copy(lastResult = null) }

  companion object {
    const val REST_MILLIS = 3_000L

    private fun PaEVpnCheckResult.toRetryResult() = when (this) {
      PaEVpnCheckResult.OFF -> PaEBlockedRetryResult.CLEARED
      PaEVpnCheckResult.STILL_ON -> PaEBlockedRetryResult.STILL_BLOCKED
      PaEVpnCheckResult.UNKNOWN -> PaEBlockedRetryResult.ERROR
    }
  }
}
