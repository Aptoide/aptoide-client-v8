package com.aptoide.android.aptoidegames.search.presentation

import cm.aptoide.pt.feature_apps.data.App
import cm.aptoide.pt.feature_apps.presentation.AppsListUiState
import com.aptoide.android.aptoidegames.analytics.dto.AnalyticsUIContext
import com.aptoide.android.aptoidegames.analytics.presentation.withItemPosition
import com.aptoide.android.aptoidegames.appview.buildAppViewRoute
import com.aptoide.android.aptoidegames.feature_apps.analytics.BundleAnalytics

/**
 * The arm of [searchEmpty][com.aptoide.android.aptoidegames.experiments.searchEmpty] with
 * apps.
 */
internal const val SEARCH_EMPTY_APPS = "apps"

/** Where the screen of a search that found nothing is, as its exposure is reported. */
internal const val SEARCH_EMPTY_SURFACE = "search_empty"

/** How many lines of apps the space kept for the Trending apps holds while they load. */
internal const val SEARCH_EMPTY_LOADING_LINES = 3

/** The most lines the message takes, as today's screen: a longer search is cut at its end. */
internal const val SEARCH_EMPTY_MESSAGE_LINES = 4

/** Whether [arm] is the one with apps: any other, an unknown one too, is today's screen. */
internal fun showsEmptyApps(arm: String): Boolean = arm == SEARCH_EMPTY_APPS

/** What the arm with apps draws, from the state of the Trending apps. */
internal sealed interface SearchEmptyShown {
  /** The apps are on their way: the message, and the space of a few lines kept for them. */
  data object Loading : SearchEmptyShown

  /** The message, then [apps], one line each. */
  data class Apps(val apps: List<App>) : SearchEmptyShown

  /** No app to show: today's screen, so that the user is not left with a bare sentence. */
  data object TodaysScreen : SearchEmptyShown
}

/**
 * What the arm with apps draws for the state of the [trending] apps: null while the Trending
 * row itself is not known yet, which it is a moment after the screen is first drawn. All the
 * apps the row holds are shown, in its order; with none, today's screen is.
 */
internal fun searchEmptyShown(trending: AppsListUiState?): SearchEmptyShown = when (trending) {
  null, AppsListUiState.Loading -> SearchEmptyShown.Loading
  is AppsListUiState.Idle -> if (trending.apps.isEmpty()) {
    SearchEmptyShown.TodaysScreen
  } else {
    SearchEmptyShown.Apps(trending.apps)
  }

  AppsListUiState.Empty,
  AppsListUiState.Error,
  AppsListUiState.NoConnection,
    -> SearchEmptyShown.TodaysScreen
}

/**
 * What the Trending app at [index] reports, installed or opened: its place, and the rest of the
 * screen's context as it is, the search that found nothing and the screen's placement among it,
 * as today's row of Trending apps reports.
 */
internal fun AnalyticsUIContext.forTrendingApp(index: Int): AnalyticsUIContext =
  copy(itemPosition = index)

/**
 * The page of the Trending app at [index]: the route today's row of Trending apps opens, with
 * the app's campaign and its place.
 */
internal fun trendingAppRoute(app: App, index: Int): String =
  buildAppViewRoute(appSource = app, utmCampaign = trendingAppUtmCampaign(app))
    .withItemPosition(index)

/**
 * The UTM campaign an install from the line of [app] carries: the one its page, opened from
 * today's row, is given.
 */
internal fun trendingAppUtmCampaign(app: App): String? = app.campaigns?.campaignId

/**
 * A tap on the Trending app at [index], as today's row reports it: the app's campaign click,
 * [reportCampaignClick], a tap on a promoted app at its place, and its page opened.
 */
internal fun openTrendingApp(
  app: App,
  index: Int,
  analyticsContext: AnalyticsUIContext,
  bundleAnalytics: BundleAnalytics,
  reportCampaignClick: () -> Unit,
  navigate: (String) -> Unit,
) {
  reportCampaignClick()
  bundleAnalytics.sendAppPromoClick(
    app = app,
    analyticsContext = analyticsContext.forTrendingApp(index),
  )
  navigate(trendingAppRoute(app, index))
}

/**
 * The page of the Trending app at [index] opened for an install handed over to it (a build
 * that installs from the page only, or an install the phone refused). Nobody tapped the line,
 * so no tap is reported: the page of [openTrendingApp], and that alone.
 */
internal fun openTrendingAppForInstall(
  app: App,
  index: Int,
  navigate: (String) -> Unit,
) {
  navigate(trendingAppRoute(app, index))
}
