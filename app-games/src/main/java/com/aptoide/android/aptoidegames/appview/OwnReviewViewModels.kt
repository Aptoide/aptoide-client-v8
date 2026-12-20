package com.aptoide.android.aptoidegames.appview

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import cm.aptoide.pt.device_api.error.DeviceApiException
import cm.aptoide.pt.feature_account.domain.DisplayName
import cm.aptoide.pt.feature_account.domain.DisplayNames
import cm.aptoide.pt.feature_account.domain.SignedOutException
import cm.aptoide.pt.feature_apps.data.OwnReviewsRepository
import cm.aptoide.pt.feature_apps.domain.OwnReviewDraft
import cm.aptoide.pt.feature_apps.domain.OwnReviewState
import com.aptoide.android.aptoidegames.analytics.GenericAnalytics
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.io.IOException

/** The reader's own review as the screen of an app shows it. */
internal data class OwnReviewUiState(
  val own: OwnReviewState = OwnReviewState.Unavailable,
  val deleting: Boolean = false,
  /** Whether the last try at deleting it failed: the review is still there. */
  val deleteFailed: Boolean = false,
)

/**
 * What the reader may do about a review of [packageName] on the screen of the app: nothing
 * where [ownReviews] is null, as in a build that binds no account.
 */
internal class OwnReviewViewModel(
  private val packageName: String,
  private val ownReviews: OwnReviewsRepository?,
) : ViewModel() {

  private val state = MutableStateFlow(OwnReviewUiState())
  val uiState: StateFlow<OwnReviewUiState> = state.asStateFlow()

  init {
    if (ownReviews != null) {
      viewModelScope.launch {
        ownReviews.of(packageName)
          .catch { Timber.w(it) }
          .collect { own -> state.update { it.copy(own = own) } }
      }
    }
  }

  fun delete() {
    val reviews = ownReviews ?: return
    val shown = state.value
    if (shown.deleting || shown.own !is OwnReviewState.Written) return
    state.update { it.copy(deleting = true, deleteFailed = false) }
    viewModelScope.launch {
      try {
        reviews.delete(packageName)
        // Gone, as of now: the card does not come back while the app is told so
        state.update { it.copy(own = OwnReviewState.None, deleting = false) }
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Timber.w(e)
        state.update { it.copy(deleting = false, deleteFailed = true) }
      }
    }
  }
}

internal enum class ReviewFormFailure { DAILY_LIMIT, SIGNED_OUT, NO_CONNECTION, UNEXPECTED }

internal sealed interface ReviewFormUiState {
  data object Loading : ReviewFormUiState

  /** Whether the reader has a review already could not be read: the form waits for it. */
  data object LoadFailed : ReviewFormUiState

  /** Nothing can be written here, or by nobody signed in: the screen leaves. */
  data object Closed : ReviewFormUiState

  data object Sent : ReviewFormUiState

  data class Editing(
    /** Zero until the reader gives some. */
    val rating: Int = 0,
    val body: String = "",
    /** Whether this changes a review that is there, rather than writes a first one. */
    val changes: Boolean = false,
    val busy: Boolean = false,
    val failure: ReviewFormFailure? = null,
    /** Whether the reader is being asked what name to sign with, before the first write. */
    val asksName: Boolean = false,
  ) : ReviewFormUiState {
    val canSend: Boolean get() = rating in 1..5 && !busy
  }
}

/**
 * The form a review of [packageName] is written in. It opens with the review the reader
 * has, to change it, or empty for a first one. Stars are needed and a text is not.
 *
 * The first write asks what name to sign with, once: [names] keeps the answer, which may be
 * none. What stops a review says what it was and leaves what was typed where it is.
 */
internal class ReviewFormViewModel(
  private val packageName: String,
  private val ownReviews: OwnReviewsRepository?,
  private val names: suspend () -> DisplayNames?,
  private val analytics: GenericAnalytics,
) : ViewModel() {

  private val state = MutableStateFlow<ReviewFormUiState>(ReviewFormUiState.Loading)
  val uiState: StateFlow<ReviewFormUiState> = state.asStateFlow()

  // Of a review written where titles are asked for. Sent back as it came: left out, the
  // service would take the review to have none
  private var title: String? = null

  init {
    load()
  }

  /** Reads the review the reader has, if any. Again, after a read that failed. */
  fun load() {
    if (ownReviews == null) {
      state.value = ReviewFormUiState.Closed
      return
    }
    val reviews = ownReviews
    if (state.value is ReviewFormUiState.Editing) return
    state.value = ReviewFormUiState.Loading
    viewModelScope.launch {
      state.value = try {
        when (val own = reviews.of(packageName).first { it != OwnReviewState.Loading }) {
          OwnReviewState.Unavailable, OwnReviewState.SignedOut -> ReviewFormUiState.Closed
          OwnReviewState.Unknown -> ReviewFormUiState.LoadFailed
          OwnReviewState.None -> ReviewFormUiState.Editing()
          is OwnReviewState.Written -> {
            title = own.review.title
            ReviewFormUiState.Editing(
              rating = own.review.rating,
              body = own.review.body,
              changes = true,
            )
          }

          OwnReviewState.Loading -> ReviewFormUiState.Loading
        }
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Timber.w(e)
        ReviewFormUiState.LoadFailed
      }
    }
  }

  fun rate(stars: Int) = edit { it.copy(rating = stars.coerceIn(1, 5), failure = null) }

  /** Keeps what was typed, up to what the service takes: by characters, as it counts. */
  fun write(body: String) = edit {
    val characters = body.codePointCount(0, body.length)
    it.copy(
      body = if (characters <= OwnReviewDraft.MAX_BODY_LENGTH) body
      else body.substring(0, body.offsetByCodePoints(0, OwnReviewDraft.MAX_BODY_LENGTH)),
      failure = null,
    )
  }

  fun send() {
    val reviews = ownReviews ?: return
    val form = state.value as? ReviewFormUiState.Editing ?: return
    if (!form.canSend || form.asksName) return
    state.value = form.copy(busy = true, failure = null)
    viewModelScope.launch {
      state.value = try {
        if (names()?.name?.first() == DisplayName.NotAsked) {
          form.copy(busy = false, failure = null, asksName = true)
        } else {
          // A review on its way goes whether or not the reader stays, and is counted with it
          withContext(NonCancellable) {
            reviews.write(
              packageName = packageName,
              draft = OwnReviewDraft(rating = form.rating, title = title, body = form.body),
            )
            // That it happened, and nothing of what was said, of which app, or by whom
            analytics.logEvent(name = REVIEW_SENT_EVENT, params = emptyMap())
          }
          ReviewFormUiState.Sent
        }
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Timber.w(e)
        form.copy(busy = false, failure = e.toFailure())
      }
    }
  }

  /** The answer to what name to sign with: null or blank for none. The review then goes. */
  fun nameChosen(name: String?) {
    val form = state.value as? ReviewFormUiState.Editing ?: return
    if (!form.asksName) return
    state.value = form.copy(asksName = false, busy = true)
    viewModelScope.launch {
      try {
        names()?.choose(name)
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Timber.w(e)
        state.value = form.copy(asksName = false, failure = ReviewFormFailure.UNEXPECTED)
        return@launch
      }
      state.value = form.copy(asksName = false)
      send()
    }
  }

  /** The question closed without an answer: nothing is sent, and it is asked again. */
  fun nameDismissed() {
    val form = state.value as? ReviewFormUiState.Editing ?: return
    state.value = form.copy(asksName = false)
  }

  // Not while a review is on its way: it went as it was
  private fun edit(change: (ReviewFormUiState.Editing) -> ReviewFormUiState.Editing) {
    val form = state.value as? ReviewFormUiState.Editing ?: return
    if (form.busy) return
    state.value = change(form)
  }

  private fun Exception.toFailure() = when (this) {
    is DeviceApiException.RateLimited -> ReviewFormFailure.DAILY_LIMIT
    is SignedOutException, is DeviceApiException.Unauthorized -> ReviewFormFailure.SIGNED_OUT
    is IOException -> ReviewFormFailure.NO_CONNECTION
    else -> ReviewFormFailure.UNEXPECTED
  }

  private companion object {
    const val REVIEW_SENT_EVENT = "review_sent"
  }
}
