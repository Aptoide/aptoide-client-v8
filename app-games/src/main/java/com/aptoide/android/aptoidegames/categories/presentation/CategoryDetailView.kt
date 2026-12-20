package com.aptoide.android.aptoidegames.categories.presentation

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CollectionInfo
import androidx.compose.ui.semantics.collectionInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import cm.aptoide.pt.extensions.PreviewDark
import cm.aptoide.pt.extensions.ScreenData
import cm.aptoide.pt.feature_apps.data.App
import cm.aptoide.pt.feature_apps.presentation.AppsListUiState
import cm.aptoide.pt.feature_apps.presentation.AppsListUiStateProvider
import cm.aptoide.pt.feature_apps.presentation.pagedCategoryApps
import cm.aptoide.pt.feature_categories.domain.categorySlug
import com.aptoide.android.aptoidegames.R
import com.aptoide.android.aptoidegames.ads.native_ads.NativeAdListCard
import com.aptoide.android.aptoidegames.ads.native_ads.NativeAdListPlan
import com.aptoide.android.aptoidegames.ads.native_ads.NativeAdListSlotEffect
import com.aptoide.android.aptoidegames.ads.native_ads.itemsWithNativeAd
import com.aptoide.android.aptoidegames.ads.native_ads.rememberCategoryListNativeAd
import com.aptoide.android.aptoidegames.analytics.presentation.AnalyticsContext
import com.aptoide.android.aptoidegames.analytics.presentation.rememberGeneralAnalytics
import com.aptoide.android.aptoidegames.analytics.presentation.withAnalytics
import com.aptoide.android.aptoidegames.analytics.dto.BundleMeta
import com.aptoide.android.aptoidegames.analytics.presentation.withBundleMeta
import com.aptoide.android.aptoidegames.analytics.presentation.withItemPosition
import com.aptoide.android.aptoidegames.appview.buildAppViewRoute
import com.aptoide.android.aptoidegames.error_views.EmptyView
import com.aptoide.android.aptoidegames.error_views.GenericErrorView
import com.aptoide.android.aptoidegames.error_views.NoConnectionView
import com.aptoide.android.aptoidegames.experiments.ExperimentSlot
import com.aptoide.android.aptoidegames.experiments.categorySort
import com.aptoide.android.aptoidegames.feature_apps.presentation.AppItem
import com.aptoide.android.aptoidegames.feature_apps.presentation.CompactAppItem
import com.aptoide.android.aptoidegames.feature_apps.presentation.LargeAppItem
import com.aptoide.android.aptoidegames.feature_apps.presentation.rememberBundleAnalytics
import com.aptoide.android.aptoidegames.home.LoadingView
import com.aptoide.android.aptoidegames.installer.presentation.InstallViewShort
import com.aptoide.android.aptoidegames.installer.presentation.reportingCampaignClick
import com.aptoide.android.aptoidegames.paging.asksForMore
import com.aptoide.android.aptoidegames.paging.moreRow
import com.aptoide.android.aptoidegames.paging.moreRowItem
import com.aptoide.android.aptoidegames.paging.rememberNearsItsEnd
import com.aptoide.android.aptoidegames.percentEncoded
import com.aptoide.android.aptoidegames.toolbar.AppGamesTopBar

const val categoryDetailRoute = "category/{title}/{name}"

fun categoryDetailScreen() = ScreenData.withAnalytics(
  route = categoryDetailRoute,
  screenAnalyticsName = CATEGORY_SCREEN
) { arguments, navigate, navigateBack ->
  val categoryTitle = arguments?.getString("title")!!
  val categoryName = arguments.getString("name")!!

  CategoryDetailFrame(title = categoryTitle, navigateBack = navigateBack) {
    // Under the top bar, so that the bar stays while the arm is decided on a first launch
    ExperimentSlot(
      experiment = categorySort,
      surface = CATEGORY_LIST_SURFACE,
      navigate = navigate,
      placeholder = { LoadingView() },
    ) { arm, navigateTo, seen ->
      when (arm) {
        SORT_CHIPS -> SortedCategoryAppsView(
          categoryName = categoryName,
          navigate = navigateTo,
          modifier = seen,
        )

        else -> {
          val apps = pagedCategoryApps(categoryName)
          CategoryAppsView(
            categoryName = categoryName,
            uiState = apps.uiState,
            onError = apps.reload,
            onLoadMore = apps.loadMore,
            navigate = navigateTo,
            modifier = seen,
          )
        }
      }
    }
  }
}

/**
 * The route of the screen of the category called [name], under its [title]. Both travel
 * percent-encoded: a title is whatever the service calls the category, and one with a "/" or
 * a "?" in it would otherwise be a route to nowhere.
 */
fun buildCategoryDetailRoute(
  title: String,
  name: String,
) = "category/${title.percentEncoded()}/${name.percentEncoded()}"

@Composable
fun CategoryDetailView(
  title: String,
  categoryName: String,
  uiState: AppsListUiState,
  onError: () -> Unit,
  onLoadMore: () -> Unit = {},
  navigateBack: () -> Unit,
  navigate: (String) -> Unit,
) {
  CategoryDetailFrame(title = title, navigateBack = navigateBack) {
    CategoryAppsView(
      categoryName = categoryName,
      uiState = uiState,
      onError = onError,
      onLoadMore = onLoadMore,
      navigate = navigate,
    )
  }
}

/** The category screen around its list: the top bar with the category's [title], then [content]. */
@Composable
private fun CategoryDetailFrame(
  title: String,
  navigateBack: () -> Unit,
  content: @Composable ColumnScope.() -> Unit,
) {
  val analyticsContext = AnalyticsContext.current
  val generalAnalytics = rememberGeneralAnalytics()

  CategoryDetailViewContent {
    AppGamesTopBar(
      navigateBack = {
        generalAnalytics.sendBackButtonClick(
          analyticsContext = analyticsContext.copy(itemPosition = null)
        )
        navigateBack()
      },
      title = title
    )
    content()
  }
}

/**
 * The placement a download from the list of the category called [categoryName] reports: the
 * one its screen was opened with, tagged by the category's slug.
 */
internal fun BundleMeta?.ofCategory(categoryName: String): BundleMeta? =
  this?.copy(tag = categorySlug(categoryName))

/**
 * The games of the category called [categoryName] as its screen lists them, under whatever is
 * above: the list read on as it is scrolled, a native ad among the rows, and the loading,
 * empty, error and no connection states in its place. A screen that draws more than one such
 * list gives each a [nativeAdKey], so that each has an ad of its own. A list that has less
 * than the screen's width is [compact]: every game a small row, the first as the others,
 * where the screen's own list draws its first game large unless it is told not to with
 * [firstLarge]. [modifier] goes on whichever state is drawn.
 */
@Composable
internal fun CategoryAppsView(
  categoryName: String,
  uiState: AppsListUiState,
  onError: () -> Unit,
  onLoadMore: () -> Unit,
  navigate: (String) -> Unit,
  modifier: Modifier = Modifier,
  nativeAdKey: String? = null,
  compact: Boolean = false,
  firstLarge: Boolean = true,
) {
  val analyticsContext = AnalyticsContext.current
  val bundleAnalytics = rememberBundleAnalytics()

  val navigateToApp = { app: App, index: Int ->
    navigate(
      buildAppViewRoute(app)
        .withItemPosition(index)
        .withBundleMeta(analyticsContext.bundleMeta.ofCategory(categoryName))
    )
  }

  val categoryNativeAd = rememberCategoryListNativeAd(key = nativeAdKey)
  val categoryNativeAdState by categoryNativeAd.uiState.collectAsState()
  val categoryListState = rememberLazyListState()
  NativeAdListSlotEffect(
    viewModel = categoryNativeAd,
    itemCount = (uiState as? AppsListUiState.Idle)?.apps?.size ?: 0,
    listState = categoryListState,
  )
  // A category that pages reads on as its end comes near. Run again whenever the list
  // changes, so that a page that landed with the end still near is followed by the next
  val nearsItsEnd by rememberNearsItsEnd(categoryListState)
  LaunchedEffect(nearsItsEnd, uiState) {
    if ((uiState as? AppsListUiState.Idle)?.asksForMore(nearsItsEnd) == true) onLoadMore()
  }
  when (uiState) {
    is AppsListUiState.Loading -> LoadingView(modifier = modifier)
    is AppsListUiState.Empty -> EmptyView(
      text = stringResource(R.string.empty_category_body),
      modifier = modifier,
    )

    is AppsListUiState.NoConnection -> NoConnectionView(onRetryClick = onError, modifier = modifier)
    is AppsListUiState.Error -> GenericErrorView(onError, modifier = modifier)
    is AppsListUiState.Idle -> {
      // Pages are read at different moments, and a list can come back with the same app
      // on two of them: every row still needs a key of its own
      val keys = remember(uiState.apps) {
        NativeAdListPlan.uniqueKeys(uiState.apps.map { it.packageName })
      }
      CategoryAppsList(
        size = uiState.apps.size,
        state = categoryListState,
        sidePadding = if (compact) 12.dp else 16.dp,
        modifier = modifier,
      ) {
        // One native card after the first organic rows (browse_native_category_position);
        // the apps keep their original index on both sides of it.
        itemsWithNativeAd(
          items = uiState.apps,
          nativeAd = categoryNativeAdState,
          placement = categoryNativeAd.placement,
          key = { index, _ -> keys[index] },
          adContent = { loaded ->
            NativeAdListCard(
              ad = loaded.ad,
              template = categoryNativeAd.placement.template,
              onRender = categoryNativeAd::render,
              modifier = Modifier.padding(vertical = 16.dp),
            )
          },
        ) { index, app ->

          val openAppView = {
            bundleAnalytics.sendAppPromoClick(
              app = app,
              analyticsContext = analyticsContext.copy(itemPosition = index)
            )
            navigateToApp(app, index)
          }
          val installViewShort: @Composable () -> Unit = {
            InstallViewShort(
              app = app,
              onInstallStarted = {},
              onNavigateToAppView = openAppView.reportingCampaignClick(app),
            )
          }
          if (compact) {
            CompactAppItem(
              app = app,
              onClick = openAppView,
            ) {
              installViewShort()
            }
          } else if (index == 0 && firstLarge) {
            LargeAppItem(
              app = app,
              onClick = openAppView
            ) {
              installViewShort()
            }
          } else {
            AppItem(
              app = app,
              onClick = openAppView,
            ) {
              installViewShort()
            }
          }
        }
        moreRowItem(
          row = moreRow(uiState.loadingMore, uiState.loadMoreFailed),
          onRetry = onLoadMore,
        )
      }
    }
  }
}

@Composable
fun CategoryDetailViewContent(content: @Composable ColumnScope.() -> Unit) {
  Column(
    modifier = Modifier
      .fillMaxWidth()
      .fillMaxHeight(),
    horizontalAlignment = Alignment.CenterHorizontally
  ) {
    content()
  }
}

@Composable
fun CategoryAppsList(
  size: Int,
  modifier: Modifier = Modifier,
  state: LazyListState = rememberLazyListState(),
  sidePadding: Dp = 16.dp,
  content: LazyListScope.() -> Unit,
) {
  LazyColumn(
    state = state,
    modifier = modifier
      .semantics { collectionInfo = CollectionInfo(size, 1) }
      .padding(start = sidePadding, end = sidePadding)
      .wrapContentSize(Alignment.TopCenter)
  ) {
    content()
  }
}

@PreviewDark
@Composable
fun CategoryDetailViewPreview(
  @PreviewParameter(AppsListUiStateProvider::class) uiState: AppsListUiState,
) {
  CategoryDetailView(
    title = "Action",
    categoryName = "Action",
    uiState = uiState,
    onError = {},
    navigateBack = {},
    navigate = {},
  )
}
