package com.aptoide.android.aptoidegames.play_and_earn.presentation.components

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import cm.aptoide.pt.campaigns.data.PaEMissionsRepository
import cm.aptoide.pt.campaigns.domain.PaETracking
import cm.aptoide.pt.campaigns.domain.tracking
import cm.aptoide.pt.extensions.runPreviewable
import com.aptoide.android.aptoidegames.play_and_earn.PlayAndEarnManager
import com.aptoide.android.aptoidegames.play_and_earn.domain.PaEAccountRestriction
import com.aptoide.android.aptoidegames.play_and_earn.domain.PaEAccountRestrictionState
import com.aptoide.android.aptoidegames.play_and_earn.domain.installs.PaEInstallOpens
import com.aptoide.android.aptoidegames.play_and_earn.presentation.analytics.PaESignInSource
import com.aptoide.android.aptoidegames.play_and_earn.presentation.permissions.playAndEarnPermissionsRoute
import com.aptoide.android.aptoidegames.play_and_earn.presentation.service.PaEForegroundService
import com.aptoide.android.aptoidegames.play_and_earn.presentation.sign_in.buildPlayAndEarnSignInRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import timber.log.Timber
import javax.inject.Inject

/** What the Play tap of a Play & Earn game does (AND-901). */
enum class PaEPlayMode {
  /** Opens the game and watches it to measure play time; needs the usage-access permissions. */
  TRACKING,

  /** Opens the game and heartbeats for the campaign's MMP-confirmed missions (AND-879). */
  STATUS,

  /** Sends the user to the permission screens instead of opening the game. */
  REQUEST_PERMISSIONS,

  /**
   * Only opens the game (AND-1007): the account is restricted, so the backend would refuse any
   * session. A restricted account still plays every game; only its rewards are held.
   */
  OPEN_ONLY,
}

/**
 * Picks what Play does from the campaign tracking (AND-915/AND-920), the usage path's kill
 * switch, and the device's permissions, read when the mode is picked.
 *
 * A play-time campaign is measured by this app, so it needs the permissions: granted → tracking
 * mode, missing → the permission screens (the flow before AND-878), or just the game when the
 * surface cannot navigate. An event campaign is confirmed by the developer's MMP: status mode,
 * no permission involved. With the kill switch off, or the user opted out in Settings (AND-902),
 * every campaign behaves like an event one.
 */
class PaEPlayLauncher internal constructor(
  /** null when the missions could not be read: nothing is asked of the user then. */
  private val tracking: PaETracking?,
  /** The `pae_usage_tracking_enabled` kill switch for the usage path. */
  private val usageTrackingEnabled: Boolean,
  /** The Settings "Play & Earn tracking" switch (AND-902): off = the user opted out. */
  private val optedIn: Boolean,
  /** Read when the mode is picked, so a permission granted meanwhile counts. */
  private val hasUsagePermissions: () -> Boolean,
  private val canRequestPermissions: Boolean,
  /** The account is restricted (AND-1007): no service starts, and no permission is asked. */
  private val restricted: Boolean = false,
) {

  fun mode(): PaEPlayMode = when {
    restricted -> PaEPlayMode.OPEN_ONLY
    !usageTrackingEnabled || !optedIn -> PaEPlayMode.STATUS
    tracking != PaETracking.APTOIDE -> PaEPlayMode.STATUS
    hasUsagePermissions() -> PaEPlayMode.TRACKING
    canRequestPermissions -> PaEPlayMode.REQUEST_PERMISSIONS
    else -> PaEPlayMode.STATUS
  }

  /**
   * Runs the mode picked now: the service start and the game, or the permission screens.
   * [opened] is told only once [open] returned (AND-1005): it is the Rewards tab's proof that the
   * game was opened from Play & Earn. A launch that throws (the game has no launch screen any
   * more) is logged and proves nothing.
   */
  fun launch(
    packageName: String,
    open: () -> Unit,
    startTracking: () -> Unit,
    startStatus: (packageName: String) -> Unit,
    requestPermissions: () -> Unit,
    opened: (packageName: String) -> Unit,
  ) {
    when (mode()) {
      PaEPlayMode.TRACKING -> startTracking()
      PaEPlayMode.STATUS -> startStatus(packageName)
      PaEPlayMode.REQUEST_PERMISSIONS -> return requestPermissions()
      // A restricted account plays without earning: no service, just the game.
      PaEPlayMode.OPEN_ONLY -> Unit
    }
    runCatching(open)
      .onSuccess { opened(packageName) }
      .onFailure { Timber.w(it, "P&E launch of $packageName failed") }
  }
}

/**
 * The sign-in gate of the Play tap: a signed-in user plays (the launcher decides whether the
 * game opens or the permission screens do); a logged-out one is sent to sign in. Unknown sign-in
 * state, or a surface that cannot navigate, just opens the game.
 */
class PaEPlayTap internal constructor(
  private val isSignedIn: Boolean?,
  private val requestSignIn: (() -> Unit)?,
  private val play: (open: () -> Unit) -> Unit,
) {

  /** Returns [open] guarded by the sign-in requirement and routed through the launcher. */
  fun guard(open: () -> Unit): () -> Unit = {
    when {
      isSignedIn == false && requestSignIn != null -> requestSignIn.invoke()
      isSignedIn == true -> play(open)
      else -> open()
    }
  }

  companion object {
    /** A tap that only opens the game (previews). */
    val OpenOnly = PaEPlayTap(isSignedIn = null, requestSignIn = null, play = { it() })
  }
}

@HiltViewModel
class PaEPlayLauncherViewModel @Inject constructor(
  @ApplicationContext private val context: Context,
  private val playAndEarnManager: PlayAndEarnManager,
  private val missionsRepository: PaEMissionsRepository,
  private val accountRestriction: PaEAccountRestriction,
  private val installOpens: PaEInstallOpens,
) : ViewModel() {

  /** null until the first value arrives. */
  val isSignedIn: StateFlow<Boolean?> = playAndEarnManager.observeIsSignedIn()
    .stateIn<Boolean?>(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

  /**
   * Resolved at tap time, so the campaign and the permissions of that moment decide; [open] (or
   * [requestPermissions]) runs right after the cache read, on the main thread. The read is
   * bounded: a cold cache would otherwise fetch, and a slow fetch must not open the game or
   * navigate after the user has moved on.
   */
  fun play(packageName: String, open: () -> Unit, requestPermissions: (() -> Unit)?) {
    // One tap at a time: a second tap during the read must not open the game or push the
    // permission screens twice.
    if (inFlight?.isActive == true) return
    inFlight = viewModelScope.launch {
      // Cache first: the surface showing Play has already fetched the game's missions.
      val tracking = withTimeoutOrNull(MISSIONS_READ_TIMEOUT_MILLIS) {
        missionsRepository.getCampaignMissions(packageName).getOrNull()
      }?.tracking()
      if (tracking == null) Timber.d("P&E tracking of $packageName unknown at Play")
      PaEPlayLauncher(
        tracking = tracking,
        usageTrackingEnabled = playAndEarnManager.isUsageTrackingEnabled(),
        optedIn = playAndEarnManager.isUsageTrackingOptedIn().first(),
        hasUsagePermissions = playAndEarnManager::hasRequiredPermissions,
        canRequestPermissions = requestPermissions != null,
        // What is known at the tap: a status not asked yet starts the session as before, and
        // the backend's refusal then restricts the account as it always did.
        restricted = accountRestriction.state.value == PaEAccountRestrictionState.RESTRICTED,
      ).launch(
        packageName = packageName,
        open = open,
        startTracking = { PaEForegroundService.start(context) },
        startStatus = { PaEForegroundService.startStatusHeartbeat(context, it) },
        requestPermissions = { requestPermissions?.invoke() },
        opened = { launch { installOpens.opened(it) } },
      )
    }
  }

  private var inFlight: Job? = null

  private companion object {
    const val MISSIONS_READ_TIMEOUT_MILLIS = 2_000L
  }
}

@Composable
fun rememberPaEPlayTap(
  packageName: String,
  navigate: ((String) -> Unit)?,
): PaEPlayTap = runPreviewable(
  preview = { PaEPlayTap.OpenOnly },
  real = {
    val vm = hiltViewModel<PaEPlayLauncherViewModel>()
    val isSignedIn by vm.isSignedIn.collectAsState()

    remember(isSignedIn, navigate, packageName) {
      PaEPlayTap(
        isSignedIn = isSignedIn,
        // A Play & Earn game's page: the install funnel's sign-in (AND-1003).
        requestSignIn = navigate?.let { nav ->
          { nav(buildPlayAndEarnSignInRoute(PaESignInSource.INSTALL)) }
        },
        play = { open ->
          vm.play(
            packageName = packageName,
            open = open,
            requestPermissions = navigate?.let { nav -> { nav(playAndEarnPermissionsRoute) } },
          )
        },
      )
    }
  },
)
