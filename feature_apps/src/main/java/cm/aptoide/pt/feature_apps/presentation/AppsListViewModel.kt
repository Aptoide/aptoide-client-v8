package cm.aptoide.pt.feature_apps.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import cm.aptoide.pt.device_api.paging.PagedItems
import cm.aptoide.pt.device_api.paging.PagedList
import cm.aptoide.pt.feature_apps.data.App
import cm.aptoide.pt.feature_apps.domain.AppsListUseCase
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import timber.log.Timber
import java.io.IOException

/**
 * A list of apps on its screen. A [source] its use case pages is read a page at a time: the
 * first when the list is shown, the next ones as it asks for [more][loadMore]. Any other is
 * read whole, at once.
 */
class AppsListViewModel(
  private val source: String,
  private val appsListUseCase: AppsListUseCase,
) :
  ViewModel() {
  private val viewModelState = MutableStateFlow<AppsListUiState>(AppsListUiState.Loading)

  val uiState = viewModelState
    .stateIn(
      viewModelScope,
      SharingStarted.Eagerly,
      viewModelState.value
    )

  // The list as it adds up, when its source pages
  private var paged: PagedList<App>? = null

  // What is being read, the list or its next page: one read at a time
  private var reading: Job? = null

  init {
    reload()
  }

  fun reload() {
    // A list read anew starts over: what the old one was still reading must not land in it
    reading?.cancel()
    paged = null
    reading = viewModelScope.launch {
      viewModelState.update { AppsListUiState.Loading }
      try {
        val pages = appsListUseCase.pager(source)?.let(::PagedList)
        paged = pages
        val state = pages?.more()?.toState()
          ?: appsListUseCase.getAppsList(source).toState()
        viewModelState.update { state }
      } catch (e: CancellationException) {
        throw e
      } catch (t: Throwable) {
        Timber.w(t)
        viewModelState.update {
          when (t) {
            is IOException -> AppsListUiState.NoConnection
            else -> AppsListUiState.Error
          }
        }
      }
    }
  }

  /**
   * Reads the apps after the ones shown, when the list pages, has more and none are on their
   * way already: for the list to call as it nears its end. A failure leaves the list as it
   * is and says so in it, and the next call asks for the same apps again.
   */
  fun loadMore() {
    val pages = paged ?: return
    val shown = viewModelState.value as? AppsListUiState.Idle ?: return
    if (!shown.hasMore || shown.loadingMore) return
    viewModelState.value = shown.copy(loadingMore = true, loadMoreFailed = false)
    reading = viewModelScope.launch {
      viewModelState.value = try {
        pages.more().toState()
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Timber.w(e)
        shown.copy(loadMoreFailed = true)
      }
    }
  }

  private fun List<App>.toState(): AppsListUiState =
    if (isEmpty()) AppsListUiState.Empty else AppsListUiState.Idle(apps = this)

  private fun PagedItems<App>.toState(): AppsListUiState =
    if (items.isEmpty()) {
      AppsListUiState.Empty
    } else {
      AppsListUiState.Idle(apps = items, hasMore = hasMore)
    }
}
