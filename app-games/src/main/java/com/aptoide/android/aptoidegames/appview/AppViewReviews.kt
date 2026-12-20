package com.aptoide.android.aptoidegames.appview

import cm.aptoide.pt.feature_apps.domain.Rating
import cm.aptoide.pt.feature_apps.domain.Review
import cm.aptoide.pt.feature_apps.presentation.ReviewsUiState
import kotlin.math.roundToInt

/**
 * The description of an app as its "About" section holds it: the [lead] it opens with and
 * the [whole] it unfolds to.
 */
internal data class AboutText(val lead: String, val whole: String) {
  val hasMore: Boolean get() = lead != whole
}

/**
 * Folds [description] into its first paragraph. An empty line is what parts paragraphs;
 * a description without one is taken a line at a time. Null when nothing is written.
 */
internal fun aboutText(description: String): AboutText? {
  val whole = description.replace("\r\n", "\n").replace('\r', '\n').trim()
  if (whole.isEmpty()) return null
  val paragraphs = whole.split(EMPTY_LINE)
  val lead = if (paragraphs.size > 1) paragraphs.first() else whole.substringBefore('\n')
  return AboutText(lead = lead.trim(), whole = whole)
}

private val EMPTY_LINE = Regex("\\n[ \\t]*\\n")

/**
 * One row of the stars of an app: how long its bar is, as a [share] of the longest, and
 * what part of all the stars given it is, in [percent], for who cannot see the bar.
 */
internal data class RatingBar(val stars: Int, val share: Float, val percent: Int)

/**
 * The stars of [rating] as bars, from five to one. Null where the service does not count
 * them: no bars say less than five empty ones, which would read as an app nobody rated.
 */
internal fun ratingBars(rating: Rating): List<RatingBar>? {
  val counts = rating.votes.orEmpty()
    .filter { it.value in 1..5 }
    .associate { it.value to it.count.coerceAtLeast(0) }
  val longest = counts.values.maxOrNull()?.takeIf { it > 0 } ?: return null
  // As a Long: each count may be the largest an Int holds, and five of those are no Int
  val all = counts.values.sumOf { it.toLong() }
  return (5 downTo 1).map { stars ->
    val count = counts[stars] ?: 0
    RatingBar(
      stars = stars,
      share = count.toFloat() / longest,
      percent = (count * 100.0 / all).roundToInt(),
    )
  }
}

/** What takes the place of the reviews when there are none to show. */
internal enum class ReviewsNote { LOADING, RETRY, NONE_YET }

/** What the Details tab shows of the reviews of an app: the first few, and the way to all. */
internal data class ReviewsPreview(
  val reviews: List<Review>,
  val seeAll: Boolean,
  val note: ReviewsNote? = null,
)

internal fun reviewsPreview(state: ReviewsUiState): ReviewsPreview = ReviewsPreview(
  reviews = state.reviews.take(PREVIEWED),
  seeAll = state.reviews.size > PREVIEWED || (state.reviews.isNotEmpty() && state.hasMore),
  note = when {
    state.reviews.isNotEmpty() -> null
    state.loadMoreFailed -> ReviewsNote.RETRY
    state.loadingMore || state.hasMore -> ReviewsNote.LOADING
    else -> ReviewsNote.NONE_YET
  },
)

private const val PREVIEWED = 3
