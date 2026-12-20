package cm.aptoide.pt.feature_apps.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import cm.aptoide.pt.device_api.paging.PagedList
import cm.aptoide.pt.feature_apps.data.ReviewsRepository
import cm.aptoide.pt.feature_apps.domain.Review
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

/** What was written about an app, as far as it was read. */
data class ReviewsUiState(
  val reviews: List<Review> = emptyList(),
  /** Whether there are reviews after these, to be asked for as the screen nears its end. */
  val hasMore: Boolean = false,
  /** Whether those are on their way. */
  val loadingMore: Boolean = false,
  /** Whether the last ask for them failed: asking again reads the same ones. */
  val loadMoreFailed: Boolean = false,
)

/**
 * The reviews of [packageName]: the first ones when the app is shown, the next ones as a
 * screen asks for [more][loadMore]. Its state stays null where there is no [repository] or
 * it has no reviews to give, and the screen then draws what it drew before there were any.
 *
 * Reviews are an addition to the app: a read of them that fails says so in their own place
 * and never fails the screen of the app.
 *
 * [changes] names the apps whose reviews the reader has just changed: the list of this one
 * is then read again from its first page, as the reader's review may be in it, or out of it.
 */
class ReviewsViewModel(
  private val packageName: String,
  private val repository: ReviewsRepository?,
  changes: Flow<String> = emptyFlow(),
) : ViewModel() {

  private val viewModelState = MutableStateFlow<ReviewsUiState?>(null)
  val uiState: StateFlow<ReviewsUiState?> = viewModelState.asStateFlow()

  private var paged: PagedList<Review>? = null
  private var more: Job? = null
  private var again: Job? = null

  init {
    viewModelScope.launch {
      changes.filter { it == packageName }.collect { readAgain() }
    }
    viewModelScope.launch {
      val pager = try {
        repository?.reviewsOf(packageName)
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Timber.w(e)
        null
      } ?: return@launch
      paged = PagedList(pager)
      viewModelState.value = ReviewsUiState(hasMore = true)
      loadMore()
    }
  }

  /**
   * Reads the reviews after the ones shown, when there are more and none are on their way
   * already. A failure leaves what is shown as it is and says so, and the next call asks
   * for the same reviews again.
   */
  fun loadMore() {
    val pages = paged ?: return
    val shown = viewModelState.value ?: return
    // Not while the list is read again: the pages asked for would be of the list before
    if (!shown.hasMore || shown.loadingMore || again?.isActive == true) return
    viewModelState.value = shown.copy(loadingMore = true, loadMoreFailed = false)
    more = viewModelScope.launch {
      viewModelState.value = try {
        val read = pages.more()
        // A review written while the list is read pushes the others down a place, and the
        // last of one page comes again as the first of the next: it is shown once
        ReviewsUiState(reviews = read.items.distinctBy { it.id }, hasMore = read.hasMore)
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Timber.w(e)
        shown.copy(loadMoreFailed = true)
      }
    }
  }

  // What is shown stays until the new list has its first page, and for good if it fails:
  // an old list is better than none, and it is read again the next time the app is opened
  private fun readAgain() {
    val shown = viewModelState.value ?: return
    more?.cancel()
    again?.cancel()
    viewModelState.value = shown.copy(loadingMore = false)
    again = viewModelScope.launch {
      try {
        val pages = PagedList(repository?.reviewsOf(packageName) ?: return@launch)
        val read = pages.more()
        paged = pages
        viewModelState.value =
          ReviewsUiState(reviews = read.items.distinctBy { it.id }, hasMore = read.hasMore)
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Timber.w(e)
      }
    }
  }
}
