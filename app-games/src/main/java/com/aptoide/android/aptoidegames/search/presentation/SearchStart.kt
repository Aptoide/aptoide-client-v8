package com.aptoide.android.aptoidegames.search.presentation

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import cm.aptoide.pt.feature_apps.data.App
import cm.aptoide.pt.feature_campaigns.UTMInfo
import cm.aptoide.pt.feature_categories.domain.Category
import com.aptoide.android.aptoidegames.analytics.dto.AnalyticsUIContext
import com.aptoide.android.aptoidegames.analytics.dto.BundleMeta
import com.aptoide.android.aptoidegames.analytics.presentation.withItemPosition
import com.aptoide.android.aptoidegames.analytics.presentation.withNoSearchMeta
import com.aptoide.android.aptoidegames.appview.buildAppViewRoute
import com.aptoide.android.aptoidegames.categories.presentation.buildCategoryDetailRoute
import com.aptoide.android.aptoidegames.feature_apps.analytics.BundleAnalytics

/** The arm of [searchStart][com.aptoide.android.aptoidegames.experiments.searchStart] with apps. */
internal const val SEARCH_START_APPS = "apps"

/** Where the search start screen is, as its exposure is reported. */
internal const val SEARCH_START_SURFACE = "search_start"

/** The most popular apps the start screen shows: two rows of four. */
internal const val POPULAR_APPS_MAX = 8

/** The most rows the popular apps take, however many fit in a row. */
internal const val POPULAR_ROWS_MAX = 2

/** The most genres the start screen offers to browse. */
internal const val BROWSE_CATEGORIES_MAX = 8

/** The narrowest a cell of the popular apps may be for the grid to take four of them a row. */
internal val POPULAR_CELL_MIN_WIDTH = 76.dp

/** The space between two cells of the popular apps. */
internal val POPULAR_CELL_GAP = 8.dp

/** Whether [arm] is the one with apps: any other, an unknown one too, is today's screen. */
internal fun showsApps(arm: String): Boolean = arm == SEARCH_START_APPS

/**
 * How many popular apps a row takes in [width]: four when each of four cells, with the gaps
 * between them, is at least [minCellWidth] wide, else three. [minCellWidth] is never less than
 * [POPULAR_CELL_MIN_WIDTH]; a wider one is asked for when the install button's label is wider.
 */
internal fun popularColumns(width: Dp, minCellWidth: Dp = POPULAR_CELL_MIN_WIDTH): Int {
  val cellOfFour = (width - POPULAR_CELL_GAP * 3) / 4
  return if (cellOfFour >= maxOf(minCellWidth, POPULAR_CELL_MIN_WIDTH)) 4 else 3
}

/**
 * The popular apps to show, in rows of [columns]: at most [POPULAR_APPS_MAX] of them and at
 * most [POPULAR_ROWS_MAX] rows, so a screen that takes three a row shows six.
 */
internal fun popularRows(apps: List<App>, columns: Int): List<List<App>> =
  apps.take(POPULAR_APPS_MAX).chunked(columns).take(POPULAR_ROWS_MAX)

/** The genres to browse: the first [BROWSE_CATEGORIES_MAX], in the order the service gives. */
internal fun browseCategories(categories: List<Category>): List<Category> =
  categories.take(BROWSE_CATEGORIES_MAX)

/** The placement of the popular apps, which is what an install from them is reported under. */
internal val POPULAR_APPS_META = BundleMeta(tag = "search-popular", bundleSource = "app")

/** The placement of the genres to browse, for what is installed from a genre opened there. */
internal val BROWSE_META = BundleMeta(tag = "search-browse", bundleSource = "app")

/** The UTM content of the popular apps. */
internal const val POPULAR_APPS_UTM_CONTENT = "search-popular"

/** The UTM content of the genres to browse. */
internal const val BROWSE_UTM_CONTENT = "search-browse"

/** The place of the popular app in column [column] of row [row], counted along the rows. */
internal fun popularCellIndex(row: Int, column: Int, columns: Int): Int = row * columns + column

/**
 * The page of the genre at [index] of those to browse: it names the genre's place, and no
 * search, whatever the screen it is opened from adds to it on the way. A genre is no result
 * of the term the screen last searched.
 */
internal fun browseCategoryRoute(category: Category, index: Int): String =
  buildCategoryDetailRoute(category.title, category.name)
    .withItemPosition(index)
    .withNoSearchMeta()

/**
 * What the popular app at [index] reports, installed or opened: its place, and no search. The
 * screen holds the last term searched from it even when it shows its start again, after the
 * user came back from that search; the popular apps are not that search's results.
 */
internal fun AnalyticsUIContext.forPopularApp(index: Int): AnalyticsUIContext =
  copy(searchMeta = null, itemPosition = index)

/** The UTM of the popular apps: what the screen has, without the term last searched from it. */
internal fun UTMInfo.withoutSearchTerm(): UTMInfo = copy(utmTerm = null)

/**
 * The page of the popular app at [index]: it names the app's place, and no search, whatever
 * the screen it is opened from adds to it on the way.
 */
internal fun popularAppRoute(app: App, index: Int): String =
  buildAppViewRoute(app).withItemPosition(index).withNoSearchMeta()

/**
 * A tap on the popular app at [index]: reported as a tap on a promoted app, at its place and
 * with no search (it is no search: no search event is sent), and its page opened.
 */
internal fun openPopularApp(
  app: App,
  index: Int,
  analyticsContext: AnalyticsUIContext,
  bundleAnalytics: BundleAnalytics,
  navigate: (String) -> Unit,
) {
  bundleAnalytics.sendAppPromoClick(
    app = app,
    analyticsContext = analyticsContext.forPopularApp(index),
  )
  navigate(popularAppRoute(app, index))
}
