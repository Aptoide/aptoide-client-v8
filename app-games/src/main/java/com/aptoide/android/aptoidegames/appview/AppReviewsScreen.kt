package com.aptoide.android.aptoidegames.appview

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import cm.aptoide.pt.extensions.ScreenData
import cm.aptoide.pt.feature_apps.presentation.ReviewsUiState
import com.aptoide.android.aptoidegames.R
import com.aptoide.android.aptoidegames.analytics.presentation.withAnalytics
import com.aptoide.android.aptoidegames.paging.asksForMore
import com.aptoide.android.aptoidegames.paging.moreRow
import com.aptoide.android.aptoidegames.paging.moreRowItem
import com.aptoide.android.aptoidegames.paging.rememberNearsItsEnd
import com.aptoide.android.aptoidegames.theme.AGTypography
import com.aptoide.android.aptoidegames.theme.Palette
import com.aptoide.android.aptoidegames.toolbar.AppGamesTopBar

private const val PACKAGE_NAME = "packageName"
private const val appReviewsRoute = "appReviews/{$PACKAGE_NAME}"

fun buildAppReviewsRoute(packageName: String) = "appReviews/$packageName"

/** Everything written about an app, newest first, read on as the list nears its end. */
fun appReviewsScreen() = ScreenData.withAnalytics(
  route = appReviewsRoute,
  screenAnalyticsName = "AppReviews",
) { arguments, _, navigateBack ->
  val packageName = arguments?.getString(PACKAGE_NAME)!!
  val (reviews, loadMore) = rememberReviews(packageName)

  Column(modifier = Modifier.fillMaxSize()) {
    AppGamesTopBar(
      navigateBack = navigateBack,
      title = stringResource(R.string.appview_reviews_title),
    )
    // Null where this build has no reviews: the screen is then reached by no button, and
    // shows none
    reviews?.let { AppReviewsList(reviews = it, onLoadMore = loadMore) }
  }
}

@Composable
private fun AppReviewsList(
  reviews: ReviewsUiState,
  onLoadMore: () -> Unit,
) {
  val listState = rememberLazyListState()
  val nearsItsEnd by rememberNearsItsEnd(listState)
  val asksForMore = reviews.reviews.isNotEmpty() &&
    asksForMore(nearsItsEnd, reviews.hasMore, reviews.loadingMore, reviews.loadMoreFailed)
  // Run again whenever the list grows, so that a page that landed with the end still near
  // is followed by the next
  LaunchedEffect(asksForMore, reviews.reviews.size) {
    if (asksForMore) onLoadMore()
  }

  LazyColumn(
    state = listState,
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(vertical = 16.dp),
  ) {
    if (reviewsPreview(reviews).note == ReviewsNote.NONE_YET) {
      item {
        Text(
          text = stringResource(R.string.appview_reviews_none_body),
          style = AGTypography.Body,
          color = Palette.GreyLight,
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        )
      }
    }
    items(reviews.reviews, key = { it.id }) { review ->
      ReviewView(
        review = review,
        modifier = Modifier.padding(vertical = 8.dp, horizontal = 16.dp),
      )
    }
    moreRowItem(
      row = moreRow(reviews.loadingMore, reviews.loadMoreFailed),
      onRetry = onLoadMore,
    )
  }
}
