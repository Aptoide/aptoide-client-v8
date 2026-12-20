package com.aptoide.android.aptoidegames.appview

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import cm.aptoide.pt.aptoide_ui.textformatter.TextFormatter
import cm.aptoide.pt.extensions.PreviewDark
import cm.aptoide.pt.feature_apps.domain.OwnReview
import cm.aptoide.pt.feature_apps.domain.OwnReviewState
import cm.aptoide.pt.feature_apps.domain.Rating
import cm.aptoide.pt.feature_apps.domain.Review
import cm.aptoide.pt.feature_apps.domain.Votes
import cm.aptoide.pt.feature_apps.presentation.ReviewsUiState
import com.aptoide.android.aptoidegames.DateUtils
import com.aptoide.android.aptoidegames.R
import com.aptoide.android.aptoidegames.design_system.IndeterminateCircularLoading
import com.aptoide.android.aptoidegames.design_system.PrimaryButton
import com.aptoide.android.aptoidegames.design_system.PrimarySmallOutlinedButton
import com.aptoide.android.aptoidegames.design_system.PrimaryTextButton
import com.aptoide.android.aptoidegames.design_system.asHeading
import com.aptoide.android.aptoidegames.drawables.icons.getRatingStar
import com.aptoide.android.aptoidegames.theme.AGTypography
import com.aptoide.android.aptoidegames.theme.AptoideTheme
import com.aptoide.android.aptoidegames.theme.Palette
import java.text.NumberFormat
import kotlin.math.roundToInt

/**
 * The description of an app, folded: its first paragraph, and a way to read the rest in
 * place. Nothing at all for a description with nothing written.
 */
@Composable
internal fun AboutSection(
  description: String,
  modifier: Modifier = Modifier,
) {
  val about = remember(description) { aboutText(description) } ?: return
  var unfolded by rememberSaveable(description) { mutableStateOf(false) }

  Column(
    modifier = modifier
      .fillMaxWidth()
      .padding(horizontal = 16.dp)
      .animateContentSize(),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Text(
      modifier = Modifier.asHeading(),
      text = stringResource(R.string.appview_about_title),
      style = AGTypography.InputsL,
      color = Palette.White,
    )
    Text(
      text = if (unfolded) about.whole else about.lead,
      style = AGTypography.ArticleText,
      color = Palette.White,
    )
    if (about.hasMore) {
      PrimaryTextButton(
        onClick = { unfolded = !unfolded },
        text = stringResource(
          if (unfolded) R.string.appview_about_show_less_button
          else R.string.appview_about_read_more_button
        ),
      )
    }
  }
}

/**
 * What people think of an app: its stars, and the first things written about it, with the
 * way to all of them. A read of the reviews that failed says so here and nowhere else.
 */
@Composable
internal fun RatingsAndReviewsSection(
  rating: Rating,
  reviews: ReviewsUiState,
  onRetry: () -> Unit,
  onSeeAll: () -> Unit,
  modifier: Modifier = Modifier,
  own: OwnReviewUiState = OwnReviewUiState(),
  onSignIn: () -> Unit = {},
  onWrite: () -> Unit = {},
  onDelete: () -> Unit = {},
) {
  val preview = reviewsPreview(reviews)

  Column(
    modifier = modifier
      .fillMaxWidth()
      .padding(horizontal = 16.dp),
    verticalArrangement = Arrangement.spacedBy(16.dp),
  ) {
    Text(
      modifier = Modifier.asHeading(),
      text = stringResource(R.string.appview_reviews_title),
      style = AGTypography.InputsL,
      color = Palette.White,
    )
    RatingSummary(rating = rating)
    OwnReviewSlot(own = own, onSignIn = onSignIn, onWrite = onWrite, onDelete = onDelete)
    // A taste of each: the screen with all of them shows them whole
    preview.reviews.forEach { ReviewView(review = it, bodyMaxLines = PREVIEW_BODY_LINES) }
    when (preview.note) {
      ReviewsNote.LOADING -> Box(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center,
      ) {
        IndeterminateCircularLoading(size = 32.dp, color = Palette.Primary)
      }

      ReviewsNote.RETRY -> Box(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center,
      ) {
        PrimarySmallOutlinedButton(
          onClick = onRetry,
          title = stringResource(R.string.retry_button),
        )
      }

      ReviewsNote.NONE_YET -> Text(
        text = stringResource(R.string.appview_reviews_none_body),
        style = AGTypography.Body,
        color = Palette.GreyLight,
      )

      null -> Unit
    }
    if (preview.seeAll) {
      PrimaryTextButton(
        onClick = onSeeAll,
        text = stringResource(R.string.appview_reviews_see_all_button),
      )
    }
  }
}

@Composable
private fun RatingSummary(rating: Rating) {
  val bars = remember(rating) { ratingBars(rating) }
  val votes = rating.totalVotes.coerceIn(0, Int.MAX_VALUE.toLong()).toInt()

  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(24.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      Text(
        text = if (rating.avgRating == 0.0) "--" else TextFormatter.formatDecimal(rating.avgRating),
        style = AGTypography.Title,
        color = Palette.White,
      )
      // None for an app nobody rated: five empty ones would read as the worst of ratings
      if (rating.avgRating > 0.0) {
        Stars(filled = rating.avgRating.roundToInt().coerceIn(0, 5), size = 12.dp)
      }
      Text(
        // Grouped as the language of the phone writes a number: 54,736,282 and not 54736282
        text = pluralStringResource(
          R.plurals.appview_reviews_ratings_count,
          votes,
          NumberFormat.getIntegerInstance().format(votes),
        ),
        style = AGTypography.SmallGames,
        color = Palette.GreyLight,
      )
    }
    bars?.let {
      Column(
        modifier = Modifier.weight(1f),
        verticalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        it.forEach { bar -> RatingBarRow(bar = bar) }
      }
    }
  }
}

@Composable
private fun RatingBarRow(bar: RatingBar) {
  // Read out as one thing: a digit and a bar say nothing to who cannot see them
  val description = pluralStringResource(
    R.plurals.appview_reviews_bar_talkback,
    bar.stars,
    bar.stars,
    bar.percent,
  )
  Row(
    modifier = Modifier.clearAndSetSemantics { contentDescription = description },
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Text(
      text = bar.stars.toString(),
      style = AGTypography.SmallGames,
      color = Palette.GreyLight,
      modifier = Modifier.width(8.dp),
    )
    Box(
      modifier = Modifier
        .weight(1f)
        .height(6.dp)
        .background(Palette.GreyDark),
    ) {
      Box(
        modifier = Modifier
          .fillMaxWidth(bar.share)
          .fillMaxHeight()
          .background(Palette.Primary),
      )
    }
  }
}

/** The stars someone gave, [filled] of five, read out as one thing. */
@Composable
internal fun Stars(
  filled: Int,
  size: Dp,
  modifier: Modifier = Modifier,
) {
  val description = pluralStringResource(R.plurals.appview_review_stars_talkback, filled, filled)
  Row(
    modifier = modifier.clearAndSetSemantics { contentDescription = description },
    horizontalArrangement = Arrangement.spacedBy(2.dp),
  ) {
    repeat(5) { index ->
      Image(
        imageVector = getRatingStar(if (index < filled) Palette.Primary else Palette.Grey),
        contentDescription = null,
        modifier = Modifier.size(size),
      )
    }
  }
}

/** One review: who wrote it, the stars they gave, when, and what they wrote. */
@Composable
internal fun ReviewView(
  review: Review,
  modifier: Modifier = Modifier,
  bodyMaxLines: Int = Int.MAX_VALUE,
) = Column(
  modifier = modifier.fillMaxWidth(),
  verticalArrangement = Arrangement.spacedBy(4.dp),
) {
  Text(
    text = review.author ?: stringResource(R.string.appview_review_anonymous),
    style = AGTypography.BodyBold,
    color = Palette.White,
    maxLines = 1,
    overflow = TextOverflow.Ellipsis,
  )
  Row(
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Stars(filled = review.rating, size = 12.dp)
    val context = LocalContext.current
    review.date.takeIf { it.isNotBlank() }?.let {
      Text(
        text = DateUtils.getTimeDiffString(context, it),
        style = AGTypography.SmallGames,
        color = Palette.GreyLight,
      )
    }
  }
  // What someone wrote is shown as written: nothing in it is a mark or a link
  review.title?.let {
    Text(
      text = it,
      style = AGTypography.BodyBold,
      color = Palette.White,
      maxLines = 2,
      overflow = TextOverflow.Ellipsis,
    )
  }
  if (review.body.isNotEmpty()) {
    Text(
      text = review.body,
      style = AGTypography.ArticleText,
      color = Palette.White,
      maxLines = bodyMaxLines,
      overflow = TextOverflow.Ellipsis,
    )
  }
}

/**
 * The reader's place among the reviews: the one they wrote, with the ways to change and
 * delete it, or the way to write one. Nothing where there is no review writing.
 */
@Composable
private fun OwnReviewSlot(
  own: OwnReviewUiState,
  onSignIn: () -> Unit,
  onWrite: () -> Unit,
  onDelete: () -> Unit,
) = when (val state = own.own) {
  // Nothing to write here, or not known yet: what others wrote is all there is to show
  OwnReviewState.Unavailable, OwnReviewState.Loading -> Unit

  // Signing in comes first, and brings the reader back here
  OwnReviewState.SignedOut -> WriteReviewButton(onClick = onSignIn)

  // Unknown too: the form reads the review again, and says so if it cannot
  OwnReviewState.None, OwnReviewState.Unknown -> WriteReviewButton(onClick = onWrite)

  is OwnReviewState.Written -> OwnReviewCard(
    review = state.review,
    deleting = own.deleting,
    deleteFailed = own.deleteFailed,
    onEdit = onWrite,
    onDelete = onDelete,
  )
}

@Composable
private fun WriteReviewButton(onClick: () -> Unit) = PrimarySmallOutlinedButton(
  modifier = Modifier.fillMaxWidth(),
  onClick = onClick,
  title = stringResource(R.string.appview_review_write_button),
)

@Composable
private fun OwnReviewCard(
  review: OwnReview,
  deleting: Boolean,
  deleteFailed: Boolean,
  onEdit: () -> Unit,
  onDelete: () -> Unit,
) {
  var confirms by rememberSaveable { mutableStateOf(false) }

  Column(
    modifier = Modifier
      .fillMaxWidth()
      .background(Palette.GreyDark)
      .padding(all = 16.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Text(
      text = stringResource(R.string.appview_review_own_title),
      style = AGTypography.BodyBold,
      color = Palette.White,
    )
    Stars(filled = review.rating, size = 12.dp)
    review.title?.let {
      Text(
        text = it,
        style = AGTypography.BodyBold,
        color = Palette.White,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
      )
    }
    if (review.body.isNotEmpty()) {
      Text(
        text = review.body,
        style = AGTypography.ArticleText,
        color = Palette.White,
        maxLines = PREVIEW_BODY_LINES,
        overflow = TextOverflow.Ellipsis,
      )
    }
    if (deleteFailed) {
      Text(
        text = stringResource(R.string.appview_review_delete_failed_body),
        style = AGTypography.Body,
        color = Palette.Error,
      )
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      PrimaryTextButton(
        modifier = Modifier.weight(1f),
        onClick = onEdit,
        enabled = !deleting,
        text = stringResource(R.string.appview_review_edit_button),
      )
      PrimaryTextButton(
        modifier = Modifier.weight(1f),
        onClick = { confirms = true },
        enabled = !deleting,
        text = stringResource(R.string.appview_review_delete_button),
      )
    }
  }

  if (confirms) {
    Dialog(onDismissRequest = { confirms = false }) {
      DeleteReviewDialogContent(
        onConfirm = {
          confirms = false
          onDelete()
        },
        onDismiss = { confirms = false },
      )
    }
  }
}

@Composable
private fun DeleteReviewDialogContent(
  onConfirm: () -> Unit,
  onDismiss: () -> Unit,
) = Column(
  modifier = Modifier
    .fillMaxWidth()
    .background(Palette.GreyDark)
    .padding(all = 24.dp),
  verticalArrangement = Arrangement.spacedBy(16.dp),
) {
  Text(
    text = stringResource(R.string.appview_review_delete_title),
    style = AGTypography.Title,
    color = Palette.White,
  )
  Text(
    text = stringResource(R.string.appview_review_delete_body),
    style = AGTypography.Body,
    color = Palette.White,
  )
  Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    PrimaryTextButton(
      modifier = Modifier.weight(1f),
      onClick = onDismiss,
      text = stringResource(R.string.cancel_button),
    )
    PrimaryButton(
      modifier = Modifier.weight(1f),
      onClick = onConfirm,
      title = stringResource(R.string.appview_review_delete_button),
    )
  }
}

private const val PREVIEW_BODY_LINES = 6

@PreviewDark
@Composable
private fun AboutSectionPreview() {
  AptoideTheme {
    AboutSection(description = "A game of cards.\n\nFeatures:\n- Decks\n- Friends")
  }
}

@PreviewDark
@Composable
private fun RatingsAndReviewsSectionPreview() {
  AptoideTheme {
    RatingsAndReviewsSection(
      rating = Rating(
        avgRating = 4.2,
        totalVotes = 120,
        votes = listOf(Votes(5, 80), Votes(4, 20), Votes(3, 0), Votes(2, 10), Votes(1, 10)),
      ),
      reviews = ReviewsUiState(
        reviews = listOf(
          Review("r1", "Maria", 5, null, "Plays well.", "2026-07-21 00:30:00"),
          Review("r2", null, 2, "Crashes", "It closes by itself.", ""),
        ),
        hasMore = true,
      ),
      onRetry = {},
      onSeeAll = {},
    )
  }
}
