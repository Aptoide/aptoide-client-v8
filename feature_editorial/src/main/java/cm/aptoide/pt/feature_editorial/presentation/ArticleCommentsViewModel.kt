package cm.aptoide.pt.feature_editorial.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import cm.aptoide.pt.device_api.paging.PagedList
import cm.aptoide.pt.feature_editorial.data.EditorialRepository
import cm.aptoide.pt.feature_editorial.domain.ArticleComment
import cm.aptoide.pt.feature_editorial.domain.ArticleComments
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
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
 */
class ArticleCommentsViewModel(
  private val slug: String,
  private val editorialRepository: EditorialRepository,
) : ViewModel() {

  private val viewModelState = MutableStateFlow<ArticleCommentsUiState?>(null)
  val uiState: StateFlow<ArticleCommentsUiState?> = viewModelState.asStateFlow()

  private var comments: ArticleComments? = null
  private var paged: PagedList<ArticleComment>? = null

  init {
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
    if (!shown.hasMore || shown.loadingMore) return
    viewModelState.value = shown.copy(loadingMore = true, loadMoreFailed = false)
    viewModelScope.launch {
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
}
