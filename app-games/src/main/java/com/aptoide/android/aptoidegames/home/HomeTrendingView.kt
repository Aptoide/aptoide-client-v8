package com.aptoide.android.aptoidegames.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.CollectionInfo
import androidx.compose.ui.semantics.collectionInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import cm.aptoide.pt.extensions.PreviewAll
import cm.aptoide.pt.feature_apps.data.App
import cm.aptoide.pt.feature_apps.data.randomApp
import cm.aptoide.pt.feature_apps.presentation.AppsListUiState
import cm.aptoide.pt.feature_campaigns.toAptoideMMPCampaign
import cm.aptoide.pt.feature_home.domain.Bundle
import cm.aptoide.pt.feature_home.domain.randomBundle
import com.aptoide.android.aptoidegames.analytics.presentation.AnalyticsContext
import com.aptoide.android.aptoidegames.analytics.presentation.SwipeListener
import com.aptoide.android.aptoidegames.experiments.ExperimentSlot
import com.aptoide.android.aptoidegames.experiments.homeTrending
import com.aptoide.android.aptoidegames.feature_apps.presentation.AppsRowView
import com.aptoide.android.aptoidegames.feature_apps.presentation.rememberBundleAnalytics
import com.aptoide.android.aptoidegames.feature_apps.presentation.rememberBundleApps
import com.aptoide.android.aptoidegames.feature_apps.presentation.rememberImpressionTrackingListState
import com.aptoide.android.aptoidegames.feature_rtb.presentation.isRTB
import com.aptoide.android.aptoidegames.installer.presentation.InstallViewShort
import com.aptoide.android.aptoidegames.mmp.UTMContext
import com.aptoide.android.aptoidegames.theme.AptoideTheme

/**
 * A chart row of the home in the slot of [homeTrending]. [row] draws today's row when `ranked`
 * is false: in control, for a user outside the test and while the arm is read, so nothing
 * disappears meanwhile.
 */
@Composable
internal fun TrendingSlot(
  navigate: (String) -> Unit,
  row: @Composable (ranked: Boolean, navigate: (String) -> Unit, modifier: Modifier) -> Unit,
) = ExperimentSlot(
  experiment = homeTrending,
  surface = TRENDING_SURFACE,
  navigate = navigate,
  placeholder = { row(false, navigate, Modifier) },
) { arm, navigateTo, seen ->
  row(arm == TRENDING_RANKED, navigateTo, seen)
}

/**
 * The ranked arm of a chart row: today's header, then the apps in columns of three, each with
 * its place in the chart and an Install button, as a row of Top Charts.
 *
 * [modifier] goes on the row only while it reads its apps and once it shows them, the states
 * in which today's row draws something, so both arms count the same users as seen.
 */
@Composable
internal fun RankedChartBundle(
  bundle: Bundle,
  navigate: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  RealRankedChartBundle(
    bundle = bundle,
    uiState = rememberBundleApps(bundle),
    navigate = navigate,
    modifier = modifier,
  )
}

@Composable
private fun RealRankedChartBundle(
  bundle: Bundle,
  uiState: AppsListUiState,
  navigate: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  Column(modifier = if (uiState.countsAsSeen()) modifier else Modifier) {
    when (uiState) {
      is AppsListUiState.Idle -> {
        BundleHeader(
          title = bundle.title,
          icon = bundle.bundleIcon,
          hasMoreAction = bundle.hasAppsListMoreAction,
          onClick = getSeeMoreRouteNavigation(bundle = bundle, navigate = navigate)
        )
        val columns = remember(uiState.apps, bundle.hasAppsListMoreAction) {
          rankedColumns(apps = uiState.apps, hasSeeAll = bundle.hasAppsListMoreAction)
        }
        if (columns == null) {
          // Too few apps for a column: the row as today
          AppsRowView(appsList = uiState.apps, navigate = navigate)
        } else {
          RankedColumnsView(columns = columns, navigate = navigate)
        }
        Spacer(Modifier.size(SPACE_BELOW))
      }

      AppsListUiState.Empty,
      AppsListUiState.Error,
      AppsListUiState.NoConnection,
        -> Unit

      AppsListUiState.Loading -> {
        LoadingBundleView(height = rankedLoadingHeight())
        Spacer(Modifier.size(SPACE_BELOW))
      }
    }
  }
}

/**
 * The columns of a chart row, scrolled freely sideways, the next column peeking at the end.
 * A tap on an app does what a tap on today's row does, with the app's place in the row.
 */
@Composable
private fun RankedColumnsView(
  columns: List<List<IndexedValue<App>>>,
  navigate: (String) -> Unit,
) {
  val analyticsContext = AnalyticsContext.current
  val utmContext = UTMContext.current
  val bundleAnalytics = rememberBundleAnalytics()
  val lazyListState = rememberImpressionTrackingListState()

  SwipeListener(interactionSource = lazyListState.interactionSource)
  BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
    val columnWidth = rankedColumnWidth(maxWidth)
    LazyRow(
      modifier = Modifier
        .semantics {
          collectionInfo = CollectionInfo(
            rowCount = columns.maxOf { it.size },
            columnCount = columns.size,
          )
        }
        .fillMaxWidth()
        .wrapContentHeight(),
      state = lazyListState,
      contentPadding = PaddingValues(horizontal = RANKED_EDGE),
      horizontalArrangement = Arrangement.spacedBy(RANKED_EDGE),
    ) {
      items(columns, key = { it.first().index }) { column ->
        Column(
          modifier = Modifier.width(columnWidth),
          verticalArrangement = Arrangement.spacedBy(RANKED_ROW_GAP),
        ) {
          column.forEach { (index, app) ->
            val open = {
              app.campaigns?.toAptoideMMPCampaign()?.sendClickEvent(utmContext)
              bundleAnalytics.sendAppPromoClick(
                app = app,
                analyticsContext = analyticsContext.copy(itemPosition = index)
              )
              // A sponsored row opens nothing on a tap, as today's row in the home
              if (!analyticsContext.isRTB()) navigate(rankedAppRoute(app, index))
            }
            ChartsAppItem(
              app = app,
              rank = index + 1,
              onClick = open,
            ) {
              InstallViewShort(app, onNavigateToAppView = open)
            }
          }
        }
      }
    }
  }
}

// The space below the row, as today's row has it (spaceBy = 32)
private val SPACE_BELOW = 32.dp

@PreviewAll
@Composable
private fun RankedChartBundlePreview() {
  AptoideTheme {
    RealRankedChartBundle(
      bundle = randomBundle.copy(title = "Trending"),
      uiState = AppsListUiState.Idle(apps = List(10) { randomApp }),
      navigate = {},
    )
  }
}

@PreviewAll
@Composable
private fun RankedChartBundleLoadingPreview() {
  AptoideTheme {
    RealRankedChartBundle(
      bundle = randomBundle.copy(title = "Trending"),
      uiState = AppsListUiState.Loading,
      navigate = {},
    )
  }
}
