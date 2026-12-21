package com.aptoide.android.aptoidegames.categories.presentation

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import cm.aptoide.pt.extensions.PreviewDark
import cm.aptoide.pt.extensions.PreviewLight
import cm.aptoide.pt.extensions.runPreviewable
import cm.aptoide.pt.feature_apps.presentation.pagedCategoryApps
import com.aptoide.android.aptoidegames.analytics.presentation.AnalyticsContext
import com.aptoide.android.aptoidegames.design_system.SelectableChips
import com.aptoide.android.aptoidegames.home.LoadingView
import com.aptoide.android.aptoidegames.theme.AptoideTheme

/**
 * The games of the category called [categoryName] under chips that sort them: Top, today's
 * list, until the user picks another order. The chips stay while the list loads, is empty or
 * fails, so that another order can still be picked.
 *
 * The order picked is kept through rotation and a trip to an app's page, for as long as the
 * place that draws this lives. A new order starts at the top of its list.
 *
 * @param chipsPadding the chips' side padding, in line with the rows of the list.
 * @param nativeAdKey, compact as [CategoryAppsView] takes them. The ad is the list's whatever
 *   the order: one per category.
 */
@Composable
internal fun SortedCategoryAppsView(
  categoryName: String,
  navigate: (String) -> Unit,
  modifier: Modifier = Modifier,
  chipsPadding: PaddingValues = PaddingValues(horizontal = 16.dp),
  nativeAdKey: String? = null,
  compact: Boolean = false,
) {
  val analyticsContext = AnalyticsContext.current
  val categoriesAnalytics = rememberCategoriesAnalytics()
  // Kept by name, so that what was kept and is no longer an order is read as Top
  var saved by rememberSaveable { mutableStateOf(CategorySort.DEFAULT.name) }
  val sort = CategorySort.saved(saved)

  Column(modifier = modifier.fillMaxSize()) {
    SelectableChips(
      options = CategorySort.entries,
      selected = sort,
      key = { it.name },
      title = { stringResource(it.title) },
      onSelect = { index, tapped ->
        // Against the order kept now, not the one this was drawn with: two taps before the
        // next frame are one change
        CategorySort.saved(saved).change(tapped = tapped)?.let { changed ->
          categoriesAnalytics.sendCategorySortClick(
            categoryName = categoryName,
            sort = changed.eventId,
            position = index,
            analyticsContext = analyticsContext,
          )
          saved = changed.name
        }
      },
      contentPadding = chipsPadding,
    )
    // A list in a new order starts at its top, with no "load more" from where the last one
    // was. Each order is kept by a ViewModel of its own; Top's is the list without chips
    key(sort) {
      // The list, its paging and its ad need Hilt: a preview shows it loading
      runPreviewable(
        preview = { LoadingView() },
        real = {
          val apps = pagedCategoryApps(categoryName, sort = sort.request)
          // An order that failed when it was last shown is read again when it is picked
          // again, as one picked for the first time is
          LaunchedEffect(Unit) {
            if (apps.uiState.readAgainWhenPicked()) apps.reload()
          }
          CategoryAppsView(
            categoryName = categoryName,
            uiState = apps.uiState,
            onError = apps.reload,
            onLoadMore = apps.loadMore,
            navigate = navigate,
            nativeAdKey = nativeAdKey,
            compact = compact,
            firstLarge = sort.firstLarge,
          )
        }
      )
    }
  }
}

@PreviewDark
@Composable
private fun SortedCategoryAppsDarkPreview() {
  AptoideTheme {
    SortedCategoryAppsView(categoryName = "action", navigate = {})
  }
}

@PreviewLight
@Composable
private fun SortedCategoryAppsLightPreview() {
  AptoideTheme(darkTheme = false) {
    SortedCategoryAppsView(categoryName = "action", navigate = {})
  }
}
