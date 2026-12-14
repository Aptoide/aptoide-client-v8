package cm.aptoide.pt.feature_apps.domain

/**
 * The review the reader wrote of an app, as the service keeps it. It has no id: there is one
 * per reader and app, and the app and the session say which.
 */
data class OwnReview(
  val rating: Int,
  /** Reviews written elsewhere may have one. Nothing here asks for it. */
  val title: String?,
  /** Empty for stars given with nothing said. */
  val body: String,
  /** The name it is signed with. Null: it is anonymous. */
  val author: String?,
  /** When it was last changed, in the time of the phone. Empty when that cannot be told. */
  val date: String,
)

/** A review as the reader leaves it, to be kept in place of the one before, if any. */
data class OwnReviewDraft(
  val rating: Int,
  val title: String?,
  val body: String,
) {
  companion object {
    /** The longest text the service takes, in characters. */
    const val MAX_BODY_LENGTH = 4000
  }
}

/** What the reader may do about a review of an app, and what they wrote of it. */
sealed interface OwnReviewState {
  /** Nothing can be written here: the app shows what others wrote, and no more. */
  data object Unavailable : OwnReviewState

  /** Whoever signs in may write one. */
  data object SignedOut : OwnReviewState

  data object Loading : OwnReviewState

  /** Signed in, and nothing written of this app. */
  data object None : OwnReviewState

  data class Written(val review: OwnReview) : OwnReviewState

  /** Signed in, and whether there is one could not be read. */
  data object Unknown : OwnReviewState
}
