package cm.aptoide.pt.feature_apps.data

import cm.aptoide.pt.feature_apps.domain.OwnReviewDraft
import cm.aptoide.pt.feature_apps.domain.OwnReviewState
import kotlinx.coroutines.flow.Flow

/**
 * The reviews the reader writes. A build binds one where it has an account to sign them
 * with, and none where it has not: the reviews of others are then all there is.
 */
interface OwnReviewsRepository {

  /** The package of each app whose review by the reader was written or deleted, as it is. */
  val changes: Flow<String>

  /**
   * What the reader may do about a review of [packageName], and what they wrote of it. It
   * follows the account, and reads again after each [write] and [delete].
   */
  fun of(packageName: String): Flow<OwnReviewState>

  /** Keeps [draft] as the reader's review of [packageName], in place of the one before. */
  suspend fun write(packageName: String, draft: OwnReviewDraft)

  /** Removes the reader's review of [packageName]. One that is gone already is removed. */
  suspend fun delete(packageName: String)
}
