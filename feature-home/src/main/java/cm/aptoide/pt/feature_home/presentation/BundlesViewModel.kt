package cm.aptoide.pt.feature_home.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import cm.aptoide.pt.aptoide_network.domain.UrlsCache
import cm.aptoide.pt.feature_home.domain.BundlesUseCase
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import timber.log.Timber
import java.io.IOException

class BundlesViewModel (
  private val urlsCache: UrlsCache,
  private val bundlesUseCase: BundlesUseCase,
  private val context: String?,
) : ViewModel() {

  private val viewModelState = MutableStateFlow(
    BundlesViewUiState(
      bundles = emptyList(),
      type = BundlesViewUiStateType.LOADING
    )
  )

  val uiState = viewModelState
    .stateIn(
      viewModelScope,
      SharingStarted.Eagerly,
      viewModelState.value
    )

  init {
    reload(loadingState = BundlesViewUiStateType.LOADING)
  }

  private fun reload(loadingState: BundlesViewUiStateType, refresh: Boolean = false) {
    viewModelScope.launch {
      viewModelState.update { it.copy(type = loadingState) }
      try {
        val result = bundlesUseCase.getHomeBundles(context = context, refresh = refresh)
        viewModelState.update { it.copy(bundles = result, type = BundlesViewUiStateType.IDLE) }
      } catch (e: Throwable) {
        Timber.w(e)
        viewModelState.update {
          it.copy(
            type = when (e) {
              is IOException -> BundlesViewUiStateType.NO_CONNECTION
              else -> BundlesViewUiStateType.ERROR
            }
          )
        }
      }
    }
  }

  /** The person asked for the home anew, as by pulling it down. */
  fun loadFreshHomeBundles() {
    urlsCache.invalidate()
    reload(loadingState = BundlesViewUiStateType.RELOADING, refresh = true)
  }

  /**
   * The person asked again for a home that could not be read. It is read past what this app
   * remembers of v7, as before, but the service is not asked for a fresh one: that is for
   * the person who has a home and wants a newer.
   */
  fun retryHomeBundles() {
    urlsCache.invalidate()
    reload(loadingState = BundlesViewUiStateType.RELOADING)
  }
}
