package com.aptoide.android.aptoidegames.home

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

/** How many apps stand side by side on a line of the grid. */
internal const val COLLECTION_COLUMNS = 4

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
 * The lines of four apps the grid arm shows of [apps], in order: one line for a row with
 * "See All", where the rest is; up to two for one without, the second only when full. Null
 * for fewer than four apps: the row is drawn as today.
 */
internal fun collectionGrid(apps: List<App>, hasSeeAll: Boolean): List<List<App>>? {
  if (apps.size < COLLECTION_COLUMNS) return null
  val lines = if (hasSeeAll) 1 else LINES_WITHOUT_SEE_ALL
  return apps.chunked(COLLECTION_COLUMNS)
    .filter { it.size == COLLECTION_COLUMNS }
    .take(lines)
}

/** The page of [app], opened from its place [index] in the row, with its campaign. */
internal fun collectionAppRoute(app: App, index: Int): String =
  buildAppViewRoute(appSource = app, utmCampaign = app.campaigns?.campaignId)
    .withItemPosition(index)
