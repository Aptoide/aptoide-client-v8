package cm.aptoide.pt.campaigns.presentation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import cm.aptoide.pt.campaigns.data.PaECampaignsRepository
import cm.aptoide.pt.campaigns.domain.PaEBundles
import cm.aptoide.pt.extensions.runPreviewable
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import timber.log.Timber
import java.io.IOException
import javax.inject.Inject

@HiltViewModel
class PaEBundlesViewModel @Inject constructor(
  private val paECampaignsRepository: PaECampaignsRepository,
) : ViewModel() {

  private val viewModelState = MutableStateFlow<PaEBundlesUiState>(PaEBundlesUiState.Loading)

  val uiState = viewModelState
    .stateIn(
      viewModelScope,
      SharingStarted.Eagerly,
      viewModelState.value
    )

  private var reloadJob: Job? = null

  init {
    reload()
  }

  /** Loads the games again; a load still running is dropped, so its late answer can't win. */
  fun reload() {
    reloadJob?.cancel()
    reloadJob = viewModelScope.launch {
      viewModelState.update { PaEBundlesUiState.Loading }
      try {
        val result = paECampaignsRepository.getCampaigns().getOrThrow()
        viewModelState.update {
          if (result.hasNoGames()) PaEBundlesUiState.Empty else PaEBundlesUiState.Idle(result)
        }
      } catch (e: CancellationException) {
        throw e
      } catch (t: Throwable) {
        Timber.w(t)
        viewModelState.update {
          when (t) {
            is IOException -> PaEBundlesUiState.NoConnection
            else -> PaEBundlesUiState.Error
          }
        }
      }
    }
  }
}

/** AND-1013: neither section has a game to show. */
private fun PaEBundles.hasNoGames(): Boolean =
  keepPlaying?.apps.isNullOrEmpty() && trending?.apps.isNullOrEmpty()

/** The hub's games list and the Retry of its failure states (AND-1013). */
@Composable
fun rememberPaEBundles(): Pair<PaEBundlesUiState, () -> Unit> = runPreviewable(
  preview = { PaEBundlesUiStateProvider().values.toSet().random() to {} },
  real = {
    val vm = hiltViewModel<PaEBundlesViewModel>()
    val uiState by vm.uiState.collectAsState()
    uiState to vm::reload
  }
)
