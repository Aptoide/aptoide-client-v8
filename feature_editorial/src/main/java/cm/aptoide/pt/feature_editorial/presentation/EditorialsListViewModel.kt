package cm.aptoide.pt.feature_editorial.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import cm.aptoide.pt.device_api.paging.PagedItems
import cm.aptoide.pt.device_api.paging.PagedList
import cm.aptoide.pt.feature_editorial.domain.ArticleMeta
import cm.aptoide.pt.feature_editorial.domain.usecase.ArticlesMetaUseCase
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import timber.log.Timber
import java.io.IOException

/**
 * A list of articles on its screen. One its use case pages is read a page at a time: the
 * first when the list is shown, the next ones as it asks for [more][loadMore]. Any other is
 * read whole, at once, by its [tag].
 */
class EditorialsListViewModel(
  private val tag: String,
  private val subtype: String?,
  private val articlesMetaUseCase: ArticlesMetaUseCase
) : ViewModel() {
  private val viewModelState = MutableStateFlow<ArticleListUiState>(ArticleListUiState.Loading)

  val uiState = viewModelState
    .stateIn(
      viewModelScope,
      SharingStarted.Eagerly,
      viewModelState.value
    )

  // The list as it adds up, when it is paged
  private var paged: PagedList<ArticleMeta>? = null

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
      viewModelState.update { ArticleListUiState.Loading }
      try {
        val pages = articlesMetaUseCase.pager(subtype)?.let(::PagedList)
        paged = pages
        val state = pages?.more()?.toState()
          ?: articlesMetaUseCase.getArticlesMeta(tag, subtype).toState()
        // Whatever a read does once it is no longer wanted, what it brings is not shown
        ensureActive()
        viewModelState.update { state }
      } catch (e: CancellationException) {
        throw e
      } catch (t: Throwable) {
        Timber.w(t)
        viewModelState.update {
          when (t) {
            is IOException -> ArticleListUiState.NoConnection
            else -> ArticleListUiState.Error
          }
        }
      }
    }
  }

  /**
   * Reads the articles after the ones shown, when the list pages, has more and none are on
   * their way already: for the list to call as it nears its end. A failure leaves the list
   * as it is and says so in it, and the next call asks for the same articles again.
   */
  fun loadMore() {
    val pages = paged ?: return
    val shown = viewModelState.value as? ArticleListUiState.Idle ?: return
    if (!shown.hasMore || shown.loadingMore) return
    viewModelState.value = shown.copy(loadingMore = true, loadMoreFailed = false)
    reading = viewModelScope.launch {
      viewModelState.value = try {
        pages.more().toState().also { ensureActive() }
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Timber.w(e)
        shown.copy(loadMoreFailed = true)
      }
    }
  }

  private fun List<ArticleMeta>.toState(): ArticleListUiState =
    if (isEmpty()) ArticleListUiState.Empty else ArticleListUiState.Idle(articles = this)

  private fun PagedItems<ArticleMeta>.toState(): ArticleListUiState =
    if (items.isEmpty()) {
      ArticleListUiState.Empty
    } else {
      ArticleListUiState.Idle(articles = items, hasMore = hasMore)
    }
}
