package com.aptoide.android.aptoidegames.play_and_earn.presentation.level_up

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewModelScope
import cm.aptoide.pt.extensions.runPreviewable
import cm.aptoide.pt.wallet.datastore.WalletCoreDataSource
import cm.aptoide.pt.wallet.wallet_info.data.WalletInfoRepository
import com.aptoide.android.aptoidegames.play_and_earn.WalletUnitsRefresher
import com.aptoide.android.aptoidegames.play_and_earn.presentation.units.PaEBalance
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import timber.log.Timber
import javax.inject.Inject
import kotlin.random.Random
import kotlin.random.nextLong

@HiltViewModel
class WalletUnitsViewModel @Inject constructor(
  private val walletInfoRepository: WalletInfoRepository,
  walletCoreDataSource: WalletCoreDataSource,
  walletUnitsRefresher: WalletUnitsRefresher,
) : ViewModel() {

  private companion object {
    // After an invalidate the backend balance can lag (redeems take ~1-2s). Poll at these offsets
    // (ms from the action) until it changes, rather than trusting a single immediate fetch.
    val REFRESH_OFFSETS_MS = longArrayOf(1000L, 3000L, 5000L)
  }

  // Last balance we emitted; used to tell when a refresh has actually landed on the backend.
  private var lastBalance: Long? = null
  // Last refresh signal seen; lets us tell a balance-changing refresh from an initial/address load.
  // Null before the first: an invalidate from before this screen is no reason to poll.
  private var lastSignal: Int? = null

  // Bumped by retry(): the balance is asked again from scratch.
  private val retries = MutableStateFlow(0)
  private var lastRetry = 0

  /**
   * The balance for the hub and the chip (AND-1011): a guest's, while loading, loaded, or failed.
   * Each load fails on its own, so a failure never stops the next sign-in, refresh or [retry].
   */
  @OptIn(ExperimentalCoroutinesApi::class)
  val balance: StateFlow<PaEBalance> = combine(
    walletCoreDataSource.observeCurrentWalletAddress().distinctUntilChanged(),
    // Re-fetch whenever the balance is invalidated (reward claimed, units redeemed, ...).
    walletUnitsRefresher.refreshSignal,
    retries,
  ) { walletAddress, signal, retry -> Triple(walletAddress, signal, retry) }
    .flatMapLatest { (walletAddress, signal, retry) ->
      // A retry is asked from scratch; an invalidate polls for the new value, keeping the old one
      // on screen meanwhile.
      val isRetry = retry != lastRetry
      lastRetry = retry
      val isRefresh = lastSignal != null && signal != lastSignal && !isRetry
      lastSignal = signal
      if (walletAddress == null) {
        flowOf(PaEBalance.Guest)
      } else {
        flow {
          if (!isRefresh) emit(PaEBalance.Loading)
          val units = if (isRefresh) {
            pollUpdatedUnits(walletAddress)
          } else {
            walletInfoRepository.getWalletInfo(walletAddress).unitsBalance
          }
          emit(PaEBalance.Loaded(units))
        }.catch { e ->
          if (e is CancellationException) throw e
          Timber.w(e)
          emit(PaEBalance.Failed)
        }
      }
    }
    .onEach {
      when (it) {
        is PaEBalance.Loaded -> lastBalance = it.units
        PaEBalance.Guest -> lastBalance = null
        PaEBalance.Loading, PaEBalance.Failed -> Unit
      }
    }
    .stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(5000L),
      initialValue = PaEBalance.Loading,
    )

  /** The units, or null for a guest, while loading and after a failure. */
  val uiState: StateFlow<Long?> = balance
    .map { (it as? PaEBalance.Loaded)?.units }
    .stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(5000L),
      initialValue = null
    )

  /** Asks the balance again, e.g. from the hub's "Balance not available" card. */
  fun retry() = retries.update { it + 1 }

  // Polls the balance at REFRESH_OFFSETS_MS (from the action), returning as soon as it differs from
  // the value we're showing, or after the final offset. Offsets are absolute, not cumulative.
  private suspend fun pollUpdatedUnits(walletAddress: String): Long {
    val previous = lastBalance
    var elapsed = 0L
    for (offset in REFRESH_OFFSETS_MS.dropLast(1)) {
      delay(offset - elapsed)
      elapsed = offset
      val units = walletInfoRepository.getWalletInfo(walletAddress).unitsBalance
      if (units != previous) return units
    }
    delay(REFRESH_OFFSETS_MS.last() - elapsed)
    return walletInfoRepository.getWalletInfo(walletAddress).unitsBalance
  }
}

/**
 * The balance as the hub reads it (AND-1011), from the Activity's [WalletUnitsViewModel]: the
 * one the top bar chip holds, so there is one poller, and the hub and the chip never disagree.
 */
@Composable
fun rememberPaEBalance(): Pair<PaEBalance, () -> Unit> = runPreviewable(
  preview = { PaEBalance.Loaded(310L) to {} },
  real = {
    val vm = hiltViewModel<WalletUnitsViewModel>(
      viewModelStoreOwner = LocalContext.current as ViewModelStoreOwner
    )
    val balance by vm.balance.collectAsState()
    balance to vm::retry
  }
)

@Composable
fun rememberWalletUnits(): Long? = runPreviewable(
  preview = { Random.nextLong(0L..200L) },
  real = {
    val vm = hiltViewModel<WalletUnitsViewModel>()
    val uiState by vm.uiState.collectAsState()
    uiState
  }
)
