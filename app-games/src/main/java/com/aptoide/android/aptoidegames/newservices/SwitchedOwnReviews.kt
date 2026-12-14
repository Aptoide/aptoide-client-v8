package com.aptoide.android.aptoidegames.newservices

import cm.aptoide.pt.feature_account.domain.Authorized
import cm.aptoide.pt.feature_account.domain.SignedOutException
import cm.aptoide.pt.feature_account.domain.authorName
import cm.aptoide.pt.feature_apps.data.OwnReviewsRepository
import cm.aptoide.pt.feature_apps.data.deviceapi.DeviceApiReviewsDataSource
import cm.aptoide.pt.feature_apps.domain.OwnReviewDraft
import cm.aptoide.pt.feature_apps.domain.OwnReviewState
import com.aptoide.android.aptoidegames.account.AccountGate
import com.aptoide.android.aptoidegames.account.AccountUiState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.withContext
import timber.log.Timber

/**
 * The reviews a reader writes, for whoever is signed in to the Aptoide account, while the
 * config has the reviews on. Off, there is nothing to write and no request is made: the app
 * shows what others wrote, or nothing of reviews at all.
 *
 * Each call takes its token from [authorized], which renews one the service refuses.
 */
internal class SwitchedOwnReviews(
  private val surfaces: SurfaceBackend,
  private val gate: AccountGate,
  private val authorized: Authorized,
  private val reviews: () -> DeviceApiReviewsDataSource,
) : OwnReviewsRepository {

  // What changed, and what the review is now where the answer said: null means "read it"
  private class Change(val packageName: String, val now: OwnReviewState?)

  private val changed = MutableSharedFlow<Change>(extraBufferCapacity = CHANGES_KEPT)
  override val changes: Flow<String> = changed.map { it.packageName }

  @OptIn(ExperimentalCoroutinesApi::class)
  override fun of(packageName: String): Flow<OwnReviewState> = flow {
    if (!surfaces.readsV1(Surface.REVIEWS)) {
      emit(OwnReviewState.Unavailable)
      return@flow
    }
    emitAll(
      gate.state
        // A session renewed is the same session. Another reader is another review
        .distinctUntilChanged()
        .flatMapLatest { account ->
          when (account) {
            AccountUiState.Unavailable -> flowOf(OwnReviewState.Unavailable)
            AccountUiState.SignedOut -> flowOf(OwnReviewState.SignedOut)
            is AccountUiState.SignedIn -> flow {
              emit(OwnReviewState.Loading)
              emitAll(
                changed
                  .filter { it.packageName == packageName }
                  .onStart { emit(Change(packageName, now = null)) }
                  .mapLatest { it.now ?: read(packageName) }
              )
            }
          }
        }
    )
  }.distinctUntilChanged()

  override suspend fun write(packageName: String, draft: OwnReviewDraft) {
    check(surfaces.readsV1(Surface.REVIEWS)) { "The reviews are off" }
    // Read when the review is sent: the name may have been chosen a moment ago
    val name = gate.names()?.name?.first()?.authorName
    // Once on its way a review is seen through, and the app told: a reader who leaves the
    // form meanwhile would otherwise find the app showing what was there before
    withContext(NonCancellable) {
      val kept = authorized.call { reviews().writeOwnReview(packageName, draft, name, it) }
      changed.tryEmit(Change(packageName, now = kept?.let { OwnReviewState.Written(it) }))
    }
  }

  override suspend fun delete(packageName: String) {
    check(surfaces.readsV1(Surface.REVIEWS)) { "The reviews are off" }
    withContext(NonCancellable) {
      authorized.call { reviews().deleteOwnReview(packageName, it) }
      changed.tryEmit(Change(packageName, now = OwnReviewState.None))
    }
  }

  private suspend fun read(packageName: String): OwnReviewState = try {
    authorized.call { reviews().ownReview(packageName, it) }
      ?.let { OwnReviewState.Written(it) }
      ?: OwnReviewState.None
  } catch (e: CancellationException) {
    throw e
  } catch (e: SignedOutException) {
    OwnReviewState.SignedOut
  } catch (e: Exception) {
    Timber.w(e)
    OwnReviewState.Unknown
  }

  private companion object {
    // Changes wait here for the screens that read them: more than a reader makes at once
    const val CHANGES_KEPT = 16
  }
}
