package cm.aptoide.pt.feature_editorial.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import cm.aptoide.pt.device_api.paging.PagedList
import cm.aptoide.pt.feature_editorial.data.EditorialRepository
import cm.aptoide.pt.feature_editorial.domain.ArticleComment
import cm.aptoide.pt.feature_editorial.domain.ArticleComments
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch
import timber.log.Timber

/** What readers wrote under an article, as far as it was read. */
data class ArticleCommentsUiState(
  val comments: List<ArticleComment> = emptyList(),
  /** How many the article has in all, null while that is not known. */
  val total: Int? = null,
  /** Whether there are comments after these, to be asked for as the screen nears its end. */
  val hasMore: Boolean = false,
  /** Whether those are on their way. */
  val loadingMore: Boolean = false,
  /** Whether the last ask for them failed: asking again reads the same ones. */
  val loadMoreFailed: Boolean = false,
)

/**
 * The comments of the article of [slug]: the first ones when the article is shown, the next
 * ones as its screen asks for [more][loadMore]. Its state stays null where the repository
 * has no comments to give, and the screen then shows nothing of them.
 *
 * [changes] names the articles the reader has just written under: the comments of this one
 * are then read again from the first, as the new one is among them.
 */
class ArticleCommentsViewModel(
  private val slug: String,
  private val editorialRepository: EditorialRepository,
  changes: Flow<String> = emptyFlow(),
) : ViewModel() {

  private val viewModelState = MutableStateFlow<ArticleCommentsUiState?>(null)
  val uiState: StateFlow<ArticleCommentsUiState?> = viewModelState.asStateFlow()

  private var comments: ArticleComments? = null
  private var paged: PagedList<ArticleComment>? = null
  private var more: Job? = null
  private var again: Job? = null

  init {
    viewModelScope.launch {
      changes.filter { it == slug }.collect { readAgain() }
    }
    viewModelScope.launch {
      val found = try {
        editorialRepository.commentsOf(slug)
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Timber.w(e)
        null
      } ?: return@launch
      comments = found
      paged = PagedList(found.pager)
      viewModelState.value = ArticleCommentsUiState(hasMore = true)
      loadMore()
    }
  }

  /**
   * Reads the comments after the ones shown, when there are more and none are on their way
   * already. A failure leaves what is shown as it is and says so, and the next call asks
   * for the same comments again.
   */
  fun loadMore() {
    val pages = paged ?: return
    val shown = viewModelState.value ?: return
    // Not while the comments are read again: the pages asked for would be of the list before
    if (!shown.hasMore || shown.loadingMore || again?.isActive == true) return
    viewModelState.value = shown.copy(loadingMore = true, loadMoreFailed = false)
    more = viewModelScope.launch {
      viewModelState.value = try {
        val read = pages.more()
        ArticleCommentsUiState(
          comments = read.items,
          total = comments?.total,
          hasMore = read.hasMore,
        )
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Timber.w(e)
        shown.copy(loadMoreFailed = true)
      }
    }
  }

  // What is shown stays until the new list has its first page, and for good if it fails:
  // old comments are better than none, and they are read again the next time the article is
  private fun readAgain() {
    val shown = viewModelState.value ?: return
    more?.cancel()
    again?.cancel()
    viewModelState.value = shown.copy(loadingMore = false)
    again = viewModelScope.launch {
      try {
        val found = editorialRepository.commentsOf(slug) ?: return@launch
        val pages = PagedList(found.pager)
        val read = pages.more()
        comments = found
        paged = pages
        viewModelState.value = ArticleCommentsUiState(
          comments = read.items,
          total = found.total,
          hasMore = read.hasMore,
        )
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Timber.w(e)
      }
    }
  }
}
