package com.aptoide.android.aptoidegames.search.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import cm.aptoide.pt.extensions.PreviewAll
import cm.aptoide.pt.feature_apps.data.App
import cm.aptoide.pt.feature_apps.data.randomApp
import cm.aptoide.pt.feature_campaigns.toAptoideMMPCampaign
import cm.aptoide.pt.feature_home.domain.Bundle
import cm.aptoide.pt.feature_home.domain.randomBundle
import com.aptoide.android.aptoidegames.R
import com.aptoide.android.aptoidegames.analytics.presentation.AnalyticsContext
import com.aptoide.android.aptoidegames.analytics.presentation.OverrideAnalyticsContext
import com.aptoide.android.aptoidegames.design_system.PrimarySmallOutlinedButton
import com.aptoide.android.aptoidegames.feature_apps.presentation.AppItem
import com.aptoide.android.aptoidegames.feature_apps.presentation.rememberBundleAnalytics
import com.aptoide.android.aptoidegames.feature_apps.presentation.rememberBundleApps
import com.aptoide.android.aptoidegames.feature_apps.presentation.rememberTrendingBundle
import com.aptoide.android.aptoidegames.home.BundleHeader
import com.aptoide.android.aptoidegames.home.LoadingBundleView
import com.aptoide.android.aptoidegames.home.getSeeMoreRouteNavigation
import com.aptoide.android.aptoidegames.installer.presentation.InstallViewShort
import com.aptoide.android.aptoidegames.installer.presentation.reportingCampaignClick
import com.aptoide.android.aptoidegames.mmp.UTMContext
import com.aptoide.android.aptoidegames.mmp.WithUTM
import com.aptoide.android.aptoidegames.theme.AGTypography
import com.aptoide.android.aptoidegames.theme.AptoideTheme
import com.aptoide.android.aptoidegames.theme.Palette

// The least height of a line of apps, as [AppItem] draws it
private val APP_LINE_HEIGHT = 96.dp

// The space between the message, or GameGenie, and the Trending apps
private val TRENDING_TOP_SPACE = 24.dp

/**
 * The screen of a search that found nothing, in the arm with apps: the message in a block,
 * GameGenie, then the Trending apps that today's screen shows in a sideways row, as lines to
 * install from. With no Trending app to show it is today's screen, [EmptySearchView].
 *
 * @param navigate the navigation of the slot it is drawn in: everything opened from here goes
 *   through it.
 * @param modifier goes on the root of what is drawn, whichever of the two it is.
 */
@Composable
internal fun SearchEmptyAppsView(
  searchValue: String,
  navigate: (String) -> Unit,
  modifier: Modifier = Modifier,
  onAskGameGenie: (() -> Unit)? = null,
) {
  val bundle = rememberTrendingBundle()
  val trending = bundle?.let { rememberBundleApps(it) }
  val shown = searchEmptyShown(trending)
  if (shown == SearchEmptyShown.TodaysScreen) {
    EmptySearchView(
      searchValue = searchValue,
      navigate = navigate,
      onAskGameGenie = onAskGameGenie,
      modifier = modifier,
    )
  } else {
    SearchEmptyAppsList(
      searchValue = searchValue,
      bundle = bundle,
      shown = shown,
      navigate = navigate,
      modifier = modifier,
      onAskGameGenie = onAskGameGenie,
    )
  }
}

@Composable
private fun SearchEmptyAppsList(
  searchValue: String,
  bundle: Bundle?,
  shown: SearchEmptyShown,
  navigate: (String) -> Unit,
  modifier: Modifier = Modifier,
  onAskGameGenie: (() -> Unit)? = null,
) {
  // No keys: the lines take the place kept for them, and the list stays where it is
  LazyColumn(
    state = rememberTrendingListState(landed = shown is SearchEmptyShown.Apps),
    modifier = modifier.fillMaxSize(),
    contentPadding = PaddingValues(bottom = 72.dp),
  ) {
    item { SearchEmptyMessage(searchValue = searchValue) }
    onAskGameGenie?.let {
      item {
        PrimarySmallOutlinedButton(
          onClick = it,
          modifier = Modifier.padding(start = 16.dp, top = 16.dp),
          title = stringResource(R.string.gamegenie_search_entry_title),
        )
      }
    }
    item { Spacer(Modifier.height(TRENDING_TOP_SPACE)) }
    if (shown is SearchEmptyShown.Apps && bundle != null) {
      trendingLines(bundle = bundle, apps = shown.apps, navigate = navigate)
    } else {
      // Until the apps land, the space of a few lines is kept for them: what is above does
      // not move, and the lines do not push the bottom of the screen down when they come
      item {
        LoadingBundleView(height = APP_LINE_HEIGHT * SEARCH_EMPTY_LOADING_LINES)
      }
    }
  }
}

/**
 * The state of the list, which is where it was when the user comes back to it. The list's own
 * saved place is not enough: on the way back from an app's page the lines are not there for a
 * frame, the Trending row being read again, and a list that short restarts at its top. So the
 * place is kept apart, only while the lines are [landed], and given back when they land again.
 */
@Composable
private fun rememberTrendingListState(landed: Boolean): LazyListState {
  val state = rememberLazyListState()
  var keptIndex by rememberSaveable { mutableIntStateOf(0) }
  var keptOffset by rememberSaveable { mutableIntStateOf(0) }
  LaunchedEffect(landed) {
    if (landed) {
      // Nothing kept, nothing to give back: a list its user already moved, while the lines
      // were on their way, is left alone
      if (keptIndex != 0 || keptOffset != 0) state.scrollToItem(keptIndex, keptOffset)
      // Only the place the user's own scrolling leaves the list in. The list also moves when
      // the screen grows for a moment on the way to another one, the bottom bar hiding, and a
      // list near its end is then pulled down: that is no place to come back to
      var scrolling = false
      snapshotFlow {
        Triple(
          state.firstVisibleItemIndex,
          state.firstVisibleItemScrollOffset,
          state.isScrollInProgress,
        )
      }.collect { (index, offset, inProgress) ->
        // The last move of a scroll can land with the news that it ended
        if (inProgress || scrolling) {
          keptIndex = index
          keptOffset = offset
        }
        scrolling = inProgress
      }
    }
  }
  return state
}

/**
 * The message of a search that found nothing, in a block the width of the screen. As long as
 * today's at most: a very long search does not push the apps out of sight.
 */
@Composable
private fun SearchEmptyMessage(searchValue: String) {
  Text(
    modifier = Modifier
      .padding(horizontal = 16.dp)
      .fillMaxWidth()
      .background(Palette.GreyDark)
      .padding(16.dp),
    text = stringResource(R.string.search_empty_body, searchValue),
    style = AGTypography.InputsL,
    // Adaptive foreground: light on the dark themes, dark on Vanilla's light theme.
    color = Palette.White,
    textAlign = TextAlign.Start,
    maxLines = SEARCH_EMPTY_MESSAGE_LINES,
    overflow = TextOverflow.Ellipsis,
  )
}

/**
 * The Trending apps under their header, a line each, as the search results draw an ordinary
 * result. A tap and an install report what today's row of Trending apps reports: the screen's
 * placement and search, with the app's place; the install carries the app's campaign, as its
 * page opened from that row does.
 */
private fun LazyListScope.trendingLines(
  bundle: Bundle,
  apps: List<App>,
  navigate: (String) -> Unit,
) {
  item {
    BundleHeader(
      title = bundle.title,
      icon = bundle.bundleIcon,
      hasMoreAction = bundle.hasAppsListMoreAction,
      onClick = getSeeMoreRouteNavigation(bundle = bundle, navigate = navigate),
    )
  }
  itemsIndexed(apps) { index, app ->
    TrendingLine(app = app, index = index, navigate = navigate)
  }
}

@Composable
private fun TrendingLine(
  app: App,
  index: Int,
  navigate: (String) -> Unit,
) {
  val analyticsContext = AnalyticsContext.current
  val utmContext = UTMContext.current
  val bundleAnalytics = rememberBundleAnalytics()
  // Through the screen's own navigation and UTM, as today's row opens the app's page
  val openAppView = {
    openTrendingApp(
      app = app,
      index = index,
      analyticsContext = analyticsContext,
      bundleAnalytics = bundleAnalytics,
      reportCampaignClick = {
        app.campaigns?.toAptoideMMPCampaign()?.sendClickEvent(utmContext)
      },
      navigate = navigate,
    )
  }
  val openAppViewForInstall: (() -> Unit)? = { openTrendingAppForInstall(app, index, navigate) }
  // An install from the button reports the app's place, with the app's campaign
  WithUTM(campaign = trendingAppUtmCampaign(app), navigate = navigate) { navigateWithUtm ->
    OverrideAnalyticsContext(
      transform = { it.forTrendingApp(index) },
      navigate = navigateWithUtm,
    ) {
      AppItem(
        modifier = Modifier.padding(horizontal = 16.dp),
        app = app,
        onClick = openAppView,
      ) {
        // An install handed over to the app's page is no tap on the line: it opens the page
        // and reports no tap, so that taps count the same in both arms. A build that hands
        // every install over reports the campaign click the install itself would have sent
        InstallViewShort(
          app = app,
          onNavigateToAppView = openAppViewForInstall.reportingCampaignClick(app),
        )
      }
    }
  }
}

@PreviewAll
@Composable
private fun SearchEmptyAppsListPreview() {
  AptoideTheme {
    SearchEmptyAppsList(
      searchValue = "gta 5",
      bundle = randomBundle,
      shown = SearchEmptyShown.Apps(List(4) { randomApp }),
      navigate = {},
      onAskGameGenie = {},
    )
  }
}

@PreviewAll
@Composable
private fun SearchEmptyAppsLoadingPreview() {
  AptoideTheme {
    SearchEmptyAppsList(
      searchValue = "gta 5",
      bundle = null,
      shown = SearchEmptyShown.Loading,
      navigate = {},
      onAskGameGenie = {},
    )
  }
}
