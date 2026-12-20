package com.aptoide.android.aptoidegames.home

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceAtMost
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max
import androidx.compose.ui.unit.min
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

/** The chart row of both apps, on a home of v7. */
internal const val CHART_TRENDING_TAG = "$APPS_GROUP_PREFIX$TRENDING_ROW"

/** The chart row of the top apps, on the Aptoide brand's home of v7. */
internal const val CHART_TOP_APPS_TAG = "$APPS_GROUP_PREFIX$TOP_APPS_ROW"

/** The chart row of the top games, on the Aptoide brand's home of v7. */
internal const val CHART_TOP_GAMES_TAG = "$APPS_GROUP_PREFIX$TOP_GAMES_ROW"

/** The apps of a ranked column. */
internal const val RANKED_PER_COLUMN = 3

/** The most apps the ranked columns show of a row that has See All: five columns. */
internal const val RANKED_MAX_APPS = 15

/** The padding at both ends of the columns, and the gap between two of them. */
internal val RANKED_EDGE = 16.dp

/** The gap between the apps of a column. */
internal val RANKED_ROW_GAP = 8.dp

// How much of the next column shows at the end of the screen, so the row reads as scrolling.
// A narrow phone gives up a part of it, down to NARROW_PEEK, to keep a column COMFORTABLE
// wide: the name of an app is what is left of the column, and it is the first to go.
private val NEXT_COLUMN_PEEK = 40.dp
private val NARROW_PEEK = 16.dp
private val COMFORTABLE_COLUMN = 296.dp
private val MAX_COLUMN = 360.dp

// The line of ChartsAppItem: its height, and what it gives the icon, the paddings beside the
// text, the rank, the gap after the rank and the Install button. The rank and the button are
// as wide as their text: 16 dp is "15", 68 dp is the button reading "Install" as measured on
// a phone. A longer word ("Installieren") takes its extra width from the name.
private val CHART_ITEM_HEIGHT = 64.dp
private val CHART_ITEM_ICON = 64.dp
private val CHART_ITEM_TEXT_PADDING = 32.dp
private val CHART_ITEM_RANK = 16.dp
private val CHART_ITEM_RANK_GAP = 8.dp
private val CHART_ITEM_BUTTON = 68.dp

// BundleHeader: a line of AGTypography.Title (26 sp) and its padding of 16 dp below
private val BUNDLE_HEADER_HEIGHT = 42.dp

/**
 * Whether this is a chart row of the home: a grid of apps named trending, top apps or top
 * games (see [CHART_ROWS]), on a home of v7 or of the new services, that is not a card of a
 * home answered whole. Every other row is drawn as it is.
 */
internal fun Bundle.isChartRow(): Boolean =
  type == Type.APP_GRID && content !is BundleContent.Promo && rowName in CHART_ROWS

/**
 * The apps of a chart row in columns of [perColumn], in the row's order, each with its index
 * in the row: the rank shown is the index plus one, the item position reported is the index.
 *
 * With See All ([hasSeeAll]) at most [max] apps and only full columns are drawn: the rest is
 * behind See All. Without it every app of the row is drawn and the last column may be short,
 * as what was left out would be nowhere. Null for a row of fewer than [perColumn] apps, or
 * when [max] has no room for a full column: the row is then drawn as today.
 */
internal fun rankedColumns(
  apps: List<App>,
  hasSeeAll: Boolean,
  perColumn: Int = RANKED_PER_COLUMN,
  max: Int = RANKED_MAX_APPS,
): List<List<IndexedValue<App>>>? {
  if (apps.size < perColumn) return null
  val columns = apps.withIndex().chunked(perColumn)
  if (!hasSeeAll) return columns
  return columns.filter { it.size == perColumn }.take(max / perColumn).takeIf { it.isNotEmpty() }
}

/**
 * The width of a ranked column on a screen [viewport] wide: what is left after the padding at
 * the start, the gap to the next column and 40 dp of that column peeking at the end, at most
 * 360 dp. On a phone where that is under 296 dp the column takes from the peek what it lacks,
 * leaving at least 16 dp of the next column in sight.
 */
internal fun rankedColumnWidth(viewport: Dp): Dp {
  val beside = viewport - RANKED_EDGE - RANKED_EDGE
  val narrow = min(beside - NARROW_PEEK, COMFORTABLE_COLUMN)
  return max(beside - NEXT_COLUMN_PEEK, narrow).coerceAtMost(MAX_COLUMN)
}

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
