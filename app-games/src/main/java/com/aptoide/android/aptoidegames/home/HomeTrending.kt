package com.aptoide.android.aptoidegames.home

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.unit.dp
import cm.aptoide.pt.feature_apps.data.App
import cm.aptoide.pt.feature_home.domain.Bundle
import cm.aptoide.pt.feature_home.domain.BundleContent
import cm.aptoide.pt.feature_home.domain.Type
import com.aptoide.android.aptoidegames.analytics.presentation.withItemPosition
import com.aptoide.android.aptoidegames.appview.buildAppViewRoute

/** The arm of the trending experiment that draws a chart row as ranked columns. */
internal const val TRENDING_RANKED = "ranked"

/** Where the chart rows are, as their exposure reports it. */
internal const val TRENDING_SURFACE = "home"

/** The chart row of both apps. */
internal const val CHART_TRENDING_TAG = "apps-group-trending"

/** The chart row of the top apps, on the Aptoide brand. */
internal const val CHART_TOP_APPS_TAG = "apps-group-top-apps"

/** The chart row of the top games, on the Aptoide brand. */
internal const val CHART_TOP_GAMES_TAG = "apps-group-top-games"

/** The apps of a ranked column. */
internal const val RANKED_PER_COLUMN = 3

/** The most apps the ranked columns show: five columns. */
internal const val RANKED_MAX_APPS = 15

/** The padding at both ends of the columns, and the gap between two of them. */
internal val RANKED_EDGE = 16.dp

/** The gap between the apps of a column. */
internal val RANKED_ROW_GAP = 8.dp

private val CHART_TAGS = setOf(CHART_TRENDING_TAG, CHART_TOP_APPS_TAG, CHART_TOP_GAMES_TAG)

// How much of the next column shows at the end of the screen, so the row reads as scrolling
private val NEXT_COLUMN_PEEK = 40.dp
private val MIN_COLUMN = 240.dp
private val MAX_COLUMN = 360.dp

// The line of ChartsAppItem: its height, and what it gives the icon, the paddings beside the
// text, the rank ("15" in InputsM), the gap after the rank and the Install button (16 dp of
// padding at each side of "Install" in InputsS, rounded up). The button and the rank are
// measured by their text: these are estimates of the usual case, for the arithmetic only.
private val CHART_ITEM_HEIGHT = 64.dp
private val CHART_ITEM_ICON = 64.dp
private val CHART_ITEM_TEXT_PADDING = 32.dp
private val CHART_ITEM_RANK = 20.dp
private val CHART_ITEM_RANK_GAP = 8.dp
private val CHART_ITEM_BUTTON = 88.dp

// BundleHeader: a line of AGTypography.Title (26 sp) and its padding of 16 dp below
private val BUNDLE_HEADER_HEIGHT = 42.dp

/**
 * Whether this is a chart row of the home: a grid of apps with the trending, top apps or top
 * games tag that is not a card of a home answered whole. Every other row is drawn as it is.
 */
internal fun Bundle.isChartRow(): Boolean =
  type == Type.APP_GRID && content !is BundleContent.Promo && tag in CHART_TAGS

/**
 * The apps of a chart row in columns of [perColumn], in the row's order, each with its index
 * in the row: the rank shown is the index plus one, the item position reported is the index.
 *
 * At most [max] apps. With See All ([hasSeeAll]) only full columns are drawn: the rest is
 * behind See All. Without it the last column may be short, as what it left out would be
 * nowhere. Null for a row of fewer than [perColumn] apps, which is drawn as today.
 */
internal fun rankedColumns(
  apps: List<App>,
  hasSeeAll: Boolean,
  perColumn: Int = RANKED_PER_COLUMN,
  max: Int = RANKED_MAX_APPS,
): List<List<IndexedValue<App>>>? {
  if (apps.size < perColumn) return null
  val columns = apps.take(max).withIndex().toList().chunked(perColumn)
  return if (hasSeeAll) columns.filter { it.size == perColumn } else columns
}

/**
 * The width of a ranked column on a screen [viewport] wide: what is left after the padding at
 * the start, the gap to the next column and a part of that column peeking at the end, held
 * within 240 and 360 dp.
 */
internal fun rankedColumnWidth(viewport: Dp): Dp =
  (viewport - RANKED_EDGE - RANKED_EDGE - NEXT_COLUMN_PEEK).coerceIn(MIN_COLUMN, MAX_COLUMN)

/**
 * The room the name of an app has in a column [column] wide: the column less the icon, the
 * paddings of the text, the rank and its gap, and the Install button.
 */
internal fun rankedNameWidth(column: Dp): Dp = column - CHART_ITEM_ICON -
  CHART_ITEM_TEXT_PADDING - CHART_ITEM_RANK - CHART_ITEM_RANK_GAP - CHART_ITEM_BUTTON

/** The height of a column of [rows] chart rows and the gaps between them. */
internal fun rankedColumnHeight(rows: Int = RANKED_PER_COLUMN): Dp =
  CHART_ITEM_HEIGHT * rows + RANKED_ROW_GAP * (rows - 1)

/**
 * The height of the row while it reads its apps: its header and a full column, so the rows
 * below stay where they are when the apps arrive. Today's row does the same with its own
 * height.
 */
internal fun rankedLoadingHeight(): Dp = BUNDLE_HEADER_HEIGHT + rankedColumnHeight()

/**
 * Where a tap on the app at [index] of a chart row leads: the app view, with the campaign of
 * the app and its place in the row, as a tap on today's row of icons.
 */
internal fun rankedAppRoute(app: App, index: Int): String =
  buildAppViewRoute(appSource = app, utmCampaign = app.campaigns?.campaignId)
    .withItemPosition(index)
