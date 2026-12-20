package com.aptoide.android.aptoidegames.newservices

import cm.aptoide.pt.feature_account.domain.Authorized
import cm.aptoide.pt.feature_account.domain.authorName
import cm.aptoide.pt.feature_editorial.data.ArticleCommentWriter
import cm.aptoide.pt.feature_editorial.data.CommentWriting
import cm.aptoide.pt.feature_editorial.data.deviceapi.DeviceApiEditorialDataSource
import com.aptoide.android.aptoidegames.account.AccountGate
import com.aptoide.android.aptoidegames.account.AccountUiState
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/**
 * Writes the comments of whoever is signed in to the Aptoide account, while the articles
 * are read from the new services: those of v7 have no comments. Off, nothing can be written
 * and no request is made.
 *
 * Each comment takes its token from [authorized], which renews one the service refuses.
 */
internal class SwitchedCommentWriter(
  private val surfaces: SurfaceBackend,
  private val gate: AccountGate,
  private val authorized: Authorized,
  private val editorial: () -> DeviceApiEditorialDataSource,
) : ArticleCommentWriter {

  private val changed = MutableSharedFlow<String>(extraBufferCapacity = CHANGES_KEPT)
  override val changes: Flow<String> = changed.asSharedFlow()

  override val writing: Flow<CommentWriting> = flow {
    if (!surfaces.readsV1(Surface.EDITORIAL)) {
      emit(CommentWriting.UNAVAILABLE)
      return@flow
    }
    emitAll(
      gate.state.map {
        when (it) {
          AccountUiState.Unavailable -> CommentWriting.UNAVAILABLE
          AccountUiState.SignedOut -> CommentWriting.SIGNED_OUT
          is AccountUiState.SignedIn -> CommentWriting.READY
        }
      }
    )
  }.distinctUntilChanged()

  override suspend fun post(slug: String, body: String) {
    check(surfaces.readsV1(Surface.EDITORIAL)) { "The articles have no comments to write" }
    // Read when the comment is sent: the name may have been chosen a moment ago
    val name = gate.names()?.name?.first()?.authorName
    // Once on its way a comment is seen through, and the article told: a reader who
    // leaves meanwhile would otherwise find the comments as they were before
    withContext(NonCancellable) {
      authorized.call { editorial().createComment(slug, body, name, it) }
      changed.tryEmit(slug)
    }
  }

  private companion object {
    // Changes wait here for the articles that read them: more than a reader makes at once
    const val CHANGES_KEPT = 16
  }
}
