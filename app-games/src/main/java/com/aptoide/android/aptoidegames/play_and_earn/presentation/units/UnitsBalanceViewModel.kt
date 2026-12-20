package com.aptoide.android.aptoidegames.play_and_earn.presentation.units

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import cm.aptoide.pt.aptoide_network.play_and_earn.PaERefusalCode
import cm.aptoide.pt.aptoide_network.play_and_earn.reportUnlessPaERefusal
import cm.aptoide.pt.aptoide_network.play_and_earn.toPaERefusal
import cm.aptoide.pt.exception_handler.ExceptionHandler
import cm.aptoide.pt.extensions.runPreviewable
import cm.aptoide.pt.wallet.datastore.WalletCoreDataSource
import cm.aptoide.pt.wallet.wallet_info.data.WalletInfoRepository
import com.aptoide.android.aptoidegames.play_and_earn.domain.sessions.PaEVpnCheck
import com.aptoide.android.aptoidegames.play_and_earn.domain.sessions.PaEVpnCheckResult
import com.aptoide.android.aptoidegames.play_and_earn.presentation.analytics.PaEAnalytics
import com.aptoide.android.aptoidegames.play_and_earn.presentation.analytics.PaEBlockedAction
import com.aptoide.android.aptoidegames.play_and_earn.presentation.analytics.PaEBlockedRetryResult
import com.aptoide.android.aptoidegames.play_and_earn.presentation.analytics.PaEBlockedSurface
import com.aptoide.android.aptoidegames.play_and_earn.presentation.blocked.PaETryAgain
import com.aptoide.android.aptoidegames.play_and_earn.presentation.blocked.PaETryAgainState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import retrofit2.HttpException
import javax.inject.Inject

@HiltViewModel
class UnitsBalanceViewModel internal constructor(
  private val walletInfoRepository: WalletInfoRepository,
  private val walletCoreDataSource: WalletCoreDataSource,
  private val exceptionHandler: ExceptionHandler,
  private val vpnCheck: PaEVpnCheck = PaEVpnCheck { PaEVpnCheckResult.UNKNOWN },
  blockedClicked: (PaEBlockedSurface, String?, PaEBlockedAction) -> Unit = { _, _, _ -> },
  blockedRetryEnded: (PaEBlockedSurface, String?, PaEBlockedRetryResult) -> Unit =
    { _, _, _ -> },
) : ViewModel() {

  @Inject constructor(
    walletInfoRepository: WalletInfoRepository,
    walletCoreDataSource: WalletCoreDataSource,
    exceptionHandler: ExceptionHandler,
    vpnCheck: PaEVpnCheck,
    analytics: PaEAnalytics,
  ) : this(
    walletInfoRepository = walletInfoRepository,
    walletCoreDataSource = walletCoreDataSource,
    exceptionHandler = exceptionHandler,
    vpnCheck = vpnCheck,
    blockedClicked = analytics::sendPaEBlockedActionClick,
    blockedRetryEnded = analytics::sendPaEBlockedRetryResult,
  )

  // AND-1007: the balance refused for a VPN offers Try again, which checks the phone first.
  private val tryAgain = PaETryAgain(
    scope = viewModelScope,
    vpnCheck = vpnCheck,
    surface = PaEBlockedSurface.REDEEM,
    clicked = blockedClicked,
    ended = blockedRetryEnded,
  )
  val tryAgainState: StateFlow<PaETryAgainState> = tryAgain.state

  private val _uiState = MutableStateFlow<UnitsBalanceUiState>(UnitsBalanceUiState.Loading)
  val uiState: StateFlow<UnitsBalanceUiState> = _uiState.asStateFlow()

  init {
    reload()
  }

  fun reload() {
    viewModelScope.launch {
      _uiState.update { UnitsBalanceUiState.Loading }
      runCatching {
        val walletAddress = walletCoreDataSource.getCurrentWalletAddress()
          ?: error("No wallet address available")
        walletInfoRepository.getWalletInfo(walletAddress)
      }.fold(
        onSuccess = { walletInfo ->
          _uiState.update {
            UnitsBalanceUiState.Idle(
              availableUnits = walletInfo.unitsBalance,
            )
          }
        },
        onFailure = { error ->
          // AND-950: a refusal is expected: logged, not reported as a crash.
          reportUnlessPaERefusal(error, exceptionHandler::recordException)
          val vpn = isVpnRefusal(error)
          _uiState.update {
            UnitsBalanceUiState.Error(
              message = error.message.orEmpty(),
              retry = ::reload,
              vpn = vpn,
            )
          }
        }
      )
    }
  }

  /**
   * Whether the balance was refused because of a VPN (AND-1007): the Play & Earn code says so,
   * or the wallet service refused it (403, no code of ours) while the phone reports a VPN. That
   * service answers a VPN with a plain 403; if the VPN was not the reason, Try again with it
   * off asks again and shows the real error.
   */
  private suspend fun isVpnRefusal(error: Throwable): Boolean {
    val refusal = error.toPaERefusal()
    if (refusal != null) return refusal.code == PaERefusalCode.VPN_NOT_ALLOWED
    val forbidden = (error as? HttpException)?.code() == 403
    return forbidden && runCatching { vpnCheck.check() }.getOrNull() == PaEVpnCheckResult.STILL_ON
  }

  /** Try again on a balance refused for a VPN: the balance is asked again once the VPN is off. */
  fun tryAgainVpn() = tryAgain.tryAgain(PaERefusalCode.VPN_NOT_ALLOWED.name) { reload() }
}

/** The balance's VPN Try again, for the screen that shows the refusal. */
class UnitsBalanceTryAgain(val state: PaETryAgainState, val tryAgain: () -> Unit)

@Composable
fun rememberUnitsBalanceTryAgain(): UnitsBalanceTryAgain? = runPreviewable(
  preview = { null },
  real = {
    val vm = hiltViewModel<UnitsBalanceViewModel>()
    val state by vm.tryAgainState.collectAsState()
    UnitsBalanceTryAgain(state, vm::tryAgainVpn)
  }
)

@Composable
fun rememberUnitsBalanceUiState(): UnitsBalanceUiState = runPreviewable(
  preview = { UnitsBalanceUiStateProvider().values.toList().random() },
  real = {
    val vm = hiltViewModel<UnitsBalanceViewModel>()
    val uiState by vm.uiState.collectAsState()
    uiState
  }
)
