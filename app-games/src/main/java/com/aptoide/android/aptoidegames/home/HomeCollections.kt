package com.aptoide.android.aptoidegames.home

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import cm.aptoide.pt.feature_apps.data.App
import cm.aptoide.pt.feature_home.domain.Bundle
import cm.aptoide.pt.feature_home.domain.BundleContent
import cm.aptoide.pt.feature_home.domain.Type
import com.aptoide.android.aptoidegames.analytics.presentation.withItemPosition
import com.aptoide.android.aptoidegames.appview.buildAppViewRoute

/** The arm of [homeCollections] that draws a themed row as lines of apps with a button each. */
internal const val COLLECTIONS_GRID = "grid"

/** Where the themed rows are, as their exposure reports it. */
internal const val COLLECTIONS_SURFACE = "home"

/** How many apps stand side by side on a line of the grid, where four fit. */
internal const val COLLECTION_COLUMNS = 4

/** The space between two apps of a line. */
internal val COLLECTION_CELL_GAP = 8.dp

/**
 * How many apps a line takes in [width]: four when each of four cells, with the gaps between
 * them, is at least [minCellWidth] wide, else three. [minCellWidth] is what the install button
 * needs for its widest label: "Install" fits four to a line on a narrow phone, "Installieren"
 * does not, and a label is not cut.
 */
internal fun collectionColumns(width: Dp, minCellWidth: Dp): Int {
  val cellOfFour = (width - COLLECTION_CELL_GAP * (COLLECTION_COLUMNS - 1)) / COLLECTION_COLUMNS
  return if (cellOfFour >= minCellWidth) COLLECTION_COLUMNS else COLLECTION_COLUMNS - 1
}

// A row with no "See All" shows up to this many lines: the rest of its apps are nowhere else
private const val LINES_WITHOUT_SEE_ALL = 2

// The grids that are charts or the editors' pick, not a theme
private val NOT_COLLECTION_TAGS = setOf(
  "apps-group-trending",
  "apps-group-top-apps",
  "apps-group-top-games",
  "apps-group-editors-choice",
)

/**
 * Whether this is a themed row of the home: a grid of apps that is not a card of a home
 * answered whole, not a genre (the genre selector has those), and not a chart or the editors'
 * choice. The bonus row is no grid: v7 types it [Type.APPC_BANNER].
 */
internal fun Bundle.isCollectionRow(): Boolean =
  type == Type.APP_GRID &&
    content !is BundleContent.Promo &&
    genreKey() == null &&
    tag !in NOT_COLLECTION_TAGS

/**
 * The lines of up to [columns] apps the grid arm shows of [apps], in order: one full line for
 * a row with "See All", where the rest is; up to two for one without, the second as long as
 * the apps go, since what it left out would be nowhere. Null for fewer apps than a line takes:
 * the row is drawn as today.
 */
internal fun collectionGrid(
  apps: List<App>,
  hasSeeAll: Boolean,
  columns: Int = COLLECTION_COLUMNS,
): List<List<App>>? {
  if (apps.size < columns) return null
  val lines = if (hasSeeAll) 1 else LINES_WITHOUT_SEE_ALL
  return apps.take(columns * lines).chunked(columns)
}

/**
 * The place in the row of the app at [column] of [line] of a grid of [columns], all counted
 * from 0: the place it has in today's row, which the grid's lines are cut from in order.
 */
internal fun collectionPosition(line: Int, column: Int, columns: Int): Int =
  line * columns + column

/** The page of [app], opened from its place [index] in the row, with its campaign. */
internal fun collectionAppRoute(app: App, index: Int): String =
  buildAppViewRoute(appSource = app, utmCampaign = app.campaigns?.campaignId)
    .withItemPosition(index)
