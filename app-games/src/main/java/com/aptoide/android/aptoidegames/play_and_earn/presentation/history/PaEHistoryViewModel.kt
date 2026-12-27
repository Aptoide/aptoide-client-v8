package com.aptoide.android.aptoidegames.play_and_earn.presentation.history

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import cm.aptoide.pt.extensions.runPreviewable
import cm.aptoide.pt.play_and_earn.sessions.data.PaEHistoryAnswer
import cm.aptoide.pt.play_and_earn.sessions.data.PaEHistoryRepository
import cm.aptoide.pt.play_and_earn.sessions.domain.PaEHistory
import cm.aptoide.pt.play_and_earn.sessions.domain.PaEHistoryFilter
import cm.aptoide.pt.play_and_earn.sessions.domain.mergedHistory
import cm.aptoide.pt.wallet.datastore.WalletCoreDataSource
import com.aptoide.android.aptoidegames.play_and_earn.presentation.analytics.PaEHistoryResult
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

/** What the History screen shows (AND-1012). */
sealed interface PaEHistoryUiState {
  data object Loading : PaEHistoryUiState

  /** At least one row in either list. */
  data class Loaded(
    val history: PaEHistory,
    val filter: PaEHistoryFilter = PaEHistoryFilter.ALL,
  ) : PaEHistoryUiState {
    /** The rows [filter] shows (AND-1034). */
    val visible = mergedHistory(history, filter)
  }

  /** Signed in, with no reward and no redeem yet. */
  data object Empty : PaEHistoryUiState

  /** The route is missing or not let through (plan section 3.11): "not available", with Retry. */
  data object NotAvailable : PaEHistoryUiState

  /** Any other failure, with Retry. */
  data object Failed : PaEHistoryUiState

  /** Nobody signed in: there is no history to show, and the screen closes. */
  data object SignedOut : PaEHistoryUiState
}

/** The parameters of `pae_history_shown`. */
data class PaEHistoryShown(val result: PaEHistoryResult, val earned: Int?, val redeemed: Int?)

/** What `pae_history_shown` says of a state; null while the request has not ended. */
fun PaEHistoryUiState.shownParams(): PaEHistoryShown? = when (this) {
  PaEHistoryUiState.Loading, PaEHistoryUiState.SignedOut -> null
  is PaEHistoryUiState.Loaded ->
    PaEHistoryShown(PaEHistoryResult.OK, history.earned.size, history.redeemed.size)

  PaEHistoryUiState.Empty -> PaEHistoryShown(PaEHistoryResult.EMPTY, 0, 0)
  PaEHistoryUiState.NotAvailable, PaEHistoryUiState.Failed ->
    PaEHistoryShown(PaEHistoryResult.ERROR, earned = null, redeemed = null)
}

/**
 * The signed-in wallet's history (AND-1012, plan section 3.11). It follows the wallet: a change
 * of account cancels the request in flight and shows Loading at once, so the last account's rows
 * are gone before the new ones are asked. An answer is shown only if its wallet is still the
 * signed-in one when it arrives (the token the request went out with is read at send time, and
 * may already be another account's). Nothing is kept beyond this screen.
 *
 * The filter (AND-1034) lives only here: kept through a rotation, a Retry and a reload, back to
 * All for another wallet, and All again when the screen is reopened.
 */
@HiltViewModel
class PaEHistoryViewModel internal constructor(
  private val repository: PaEHistoryRepository,
  wallets: Flow<String?>,
  private val currentWallet: suspend () -> String?,
) : ViewModel() {

  @Inject
  constructor(
    repository: PaEHistoryRepository,
    walletCoreDataSource: WalletCoreDataSource,
  ) : this(
    repository = repository,
    wallets = walletCoreDataSource.observeCurrentWalletAddress(),
    currentWallet = walletCoreDataSource::getCurrentWalletAddress,
  )

  // Bumped by retry(): the history is asked again.
  private val retries = MutableStateFlow(0)

  private val filter = MutableStateFlow(PaEHistoryFilter.ALL)

  // The wallet [filter] was chosen under.
  private var filterWallet: String? = null

  @OptIn(ExperimentalCoroutinesApi::class)
  val uiState: StateFlow<PaEHistoryUiState> = combine(
    wallets.distinctUntilChanged(),
    retries,
  ) { wallet, _ -> wallet }
    .flatMapLatest { wallet ->
      flow<PaEHistoryUiState> {
        emit(if (wallet == null) PaEHistoryUiState.SignedOut else PaEHistoryUiState.Loading)
        // After the last wallet's rows are gone, so they are not redrawn under All.
        if (wallet != filterWallet) {
          filterWallet = wallet
          filter.value = PaEHistoryFilter.ALL
        }
        if (wallet == null) return@flow
        val answer = repository.getHistory()
        // Another account signed in meanwhile: this answer is not theirs. The change itself
        // brings that account's own request.
        if (currentWallet() == wallet) emit(answer.toUiState())
      }
    }
    .combine(filter) { state, filter ->
      if (state is PaEHistoryUiState.Loaded) state.copy(filter = filter) else state
    }
    .stateIn(
      scope = viewModelScope,
      // Back to Loading once stopped: a screen shown again after an account change must not
      // draw the last account's rows for a frame before the new answer.
      started = SharingStarted.WhileSubscribed(5000L, replayExpirationMillis = 0L),
      initialValue = PaEHistoryUiState.Loading,
    )

  fun retry() {
    retries.value++
  }

  /** @return whether it changed: false for the filter already selected. */
  fun selectFilter(selected: PaEHistoryFilter): Boolean {
    val changed = filter.value != selected
    filter.value = selected
    return changed
  }
}

private fun PaEHistoryAnswer.toUiState(): PaEHistoryUiState = when (this) {
  is PaEHistoryAnswer.Loaded ->
    if (history.earned.isEmpty() && history.redeemed.isEmpty()) {
      PaEHistoryUiState.Empty
    } else {
      PaEHistoryUiState.Loaded(history)
    }

  PaEHistoryAnswer.NotAvailable -> PaEHistoryUiState.NotAvailable
  PaEHistoryAnswer.Failed -> PaEHistoryUiState.Failed
}

/** The screen's state, with Retry and the choice of filter. */
@Composable
fun rememberPaEHistory(
  preview: PaEHistoryUiState = PaEHistoryUiState.Loading,
): Triple<PaEHistoryUiState, () -> Unit, (PaEHistoryFilter) -> Boolean> = runPreviewable(
  preview = { Triple(preview, {}, { true }) },
  real = {
    val vm = hiltViewModel<PaEHistoryViewModel>()
    val state by vm.uiState.collectAsState()
    Triple(state, vm::retry, vm::selectFilter)
  },
)
