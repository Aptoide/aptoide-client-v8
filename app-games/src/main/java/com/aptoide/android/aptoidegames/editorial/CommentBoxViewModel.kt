package com.aptoide.android.aptoidegames.editorial

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import cm.aptoide.pt.device_api.error.DeviceApiException
import cm.aptoide.pt.feature_account.domain.DisplayName
import cm.aptoide.pt.feature_account.domain.DisplayNames
import cm.aptoide.pt.feature_account.domain.SignedOutException
import cm.aptoide.pt.feature_editorial.data.ArticleCommentWriter
import cm.aptoide.pt.feature_editorial.data.CommentWriting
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

internal enum class CommentFailure { DAILY_LIMIT, SIGNED_OUT, NO_CONNECTION, UNEXPECTED }

/** Where the reader writes under an article, as its screen shows it. */
internal data class CommentBoxUiState(
  val writing: CommentWriting = CommentWriting.UNAVAILABLE,
  val body: String = "",
  val busy: Boolean = false,
  val failure: CommentFailure? = null,
  /** Whether the reader is being asked what name to sign with, before the first write. */
  val asksName: Boolean = false,
  /** Whether the last comment went, until another is started: the box says so. */
  val sent: Boolean = false,
) {
  val canSend: Boolean get() = body.isNotBlank() && !busy

  /**
   * The box once the reader [may] write, or no longer may.
   *
   * What was typed is theirs, and goes with them when they sign out. Not when the session
   * ended under a comment on its way: it stays for when they sign in again to send it.
   */
  fun now(may: CommentWriting): CommentBoxUiState = when {
    may == writing -> this
    writing == CommentWriting.READY && !busy && failure != CommentFailure.SIGNED_OUT ->
      CommentBoxUiState(writing = may)

    else -> copy(writing = may, failure = null, sent = false)
  }
}

/**
 * The box a comment is written in, under the article of [slug]. There is none where
 * [writer] is null, as in a build that binds no account.
 *
 * The first write asks what name to sign with, once: [names] keeps the answer, which may be
 * none. What stops a comment says what it was and leaves what was typed where it is.
 */
internal class CommentBoxViewModel(
  private val slug: String,
  private val writer: ArticleCommentWriter?,
  private val names: suspend () -> DisplayNames?,
  private val analytics: GenericAnalytics,
) : ViewModel() {

  private val state = MutableStateFlow(CommentBoxUiState())
  val uiState: StateFlow<CommentBoxUiState> = state.asStateFlow()

  init {
    if (writer != null) {
      viewModelScope.launch {
        writer.writing
          .catch { Timber.w(it) }
          .collect { writing -> state.update { it.now(writing) } }
      }
    }
  }

  /** Keeps what was typed, up to what the service takes: by characters, as it counts. */
  fun write(body: String) {
    // Not while a comment is on its way: it went as it was
    if (state.value.busy) return
    val characters = body.codePointCount(0, body.length)
    val kept = if (characters <= ArticleCommentWriter.MAX_LENGTH) body
    else body.substring(0, body.offsetByCodePoints(0, ArticleCommentWriter.MAX_LENGTH))
    state.update { it.copy(body = kept, failure = null, sent = false) }
  }

  fun send() {
    val writer = writer ?: return
    val box = state.value
    if (!box.canSend || box.asksName) return
    state.update { it.copy(busy = true, failure = null) }
    viewModelScope.launch {
      try {
        if (names()?.name?.first() == DisplayName.NotAsked) {
          state.update { it.copy(busy = false, asksName = true) }
        } else {
          // The writer sees a comment through when the reader leaves, and so is it counted
          withContext(NonCancellable) {
            writer.post(slug, box.body)
            // That it happened, and nothing of what was said, under what, or by whom
            analytics.logEvent(name = COMMENT_SENT_EVENT, params = emptyMap())
          }
          state.update { it.copy(body = "", busy = false, sent = true) }
        }
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Timber.w(e)
        state.update { it.copy(busy = false, failure = e.toFailure()) }
      }
    }
  }

  /** The answer to what name to sign with: null or blank for none. The comment then goes. */
  fun nameChosen(name: String?) {
    if (!state.value.asksName) return
    state.update { it.copy(asksName = false, busy = true) }
    viewModelScope.launch {
      try {
        names()?.choose(name)
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Timber.w(e)
        state.update { it.copy(busy = false, failure = CommentFailure.UNEXPECTED) }
        return@launch
      }
      state.update { it.copy(busy = false) }
      send()
    }
  }

  /** The question closed without an answer: nothing is sent, and it is asked again. */
  fun nameDismissed() = state.update { it.copy(asksName = false) }

  private fun Exception.toFailure() = when (this) {
    is DeviceApiException.RateLimited -> CommentFailure.DAILY_LIMIT
    is SignedOutException, is DeviceApiException.Unauthorized -> CommentFailure.SIGNED_OUT
    is IOException -> CommentFailure.NO_CONNECTION
    else -> CommentFailure.UNEXPECTED
  }

  private companion object {
    const val COMMENT_SENT_EVENT = "comment_sent"
  }
}
