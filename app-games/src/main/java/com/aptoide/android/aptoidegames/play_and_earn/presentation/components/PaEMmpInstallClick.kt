package com.aptoide.android.aptoidegames.play_and_earn.presentation.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.hilt.navigation.compose.hiltViewModel
import cm.aptoide.pt.download_view.presentation.DownloadUiState
import cm.aptoide.pt.extensions.runPreviewable
import com.aptoide.android.aptoidegames.play_and_earn.presentation.analytics.PaEInstallClickEntry
import com.aptoide.android.aptoidegames.play_and_earn.presentation.installs.PaEInstallStartedViewModel

/**
 * Sends the MMP click when a fresh install of a Play & Earn game starts (AND-877), with the
 * backend's install click and the same click id (AND-954). The click carries the [position] of
 * the game in the list the install started on, when there is one (AND-985).
 *
 * Updates and migrations don't send it: the game is already on the device, so the MMP can't credit
 * a new install to us.
 */
class PaEMmpInstallClick internal constructor(
  private val packageName: String,
  private val position: Int? = null,
  // AND-1023: the funnel's install tap, told before the install starts.
  private val clicked: (packageName: String) -> Unit = {},
  private val send: (packageName: String, position: Int?) -> Unit,
) {

  /** The install view state the user acted on; kept current by [TrackPaEMmpInstallState]. */
  internal var uiState: DownloadUiState? = null

  /** Wraps [onInstallStarted] so a fresh install also sends the clicks. */
  fun onInstallStarted(onInstallStarted: () -> Unit): () -> Unit = {
    if (uiState is DownloadUiState.Install) {
      // Analytics never keep the install from starting.
      runCatching { clicked(packageName) }
      send(packageName, position)
    }
    onInstallStarted()
  }
}

@Composable
fun rememberPaEMmpInstallClick(
  packageName: String,
  entry: PaEInstallClickEntry,
  position: Int? = null,
): PaEMmpInstallClick = runPreviewable(
  preview = {
    remember(packageName, position) { PaEMmpInstallClick(packageName, send = { _, _ -> }) }
  },
  real = {
    val vm = hiltViewModel<PaEInstallStartedViewModel>()
    remember(packageName, position, entry) {
      PaEMmpInstallClick(
        packageName = packageName,
        position = position,
        send = vm.installTracker::onPaEViewInstallStarted,
        clicked = { vm.installClicked(it, entry) },
      )
    }
  },
)

@Composable
fun TrackPaEMmpInstallState(
  mmpInstallClick: PaEMmpInstallClick,
  uiState: DownloadUiState?,
) = SideEffect {
  mmpInstallClick.uiState = uiState
}
