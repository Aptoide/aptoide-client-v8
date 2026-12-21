package com.aptoide.android.aptoidegames.feature_rtb.presentation

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.unit.dp

// The rules of the home_suggested test (APT-314): the sponsored row of the home drawn as
// today's row, or as columns of three rows with an install label, with or without a
// "Sponsored" label by the title. Drawing lives in RTBSuggestedColumnsView.kt.

/** What a home_suggested arm shows of the sponsored block. */
internal data class HomeSuggestedLook(
  /** Columns of rows instead of today's row of icons. */
  val columns: Boolean,
  /** The block is titled "Suggested for you" instead of with the bundle's own title. */
  val suggestedTitle: Boolean,
  /** A "Sponsored" label is drawn by the title. */
  val sponsoredLabel: Boolean,
)

/** What [arm] shows. An arm this build does not know shows today's row, as control does. */
internal fun homeSuggestedLook(arm: String): HomeSuggestedLook = when (arm) {
  "columns" -> HomeSuggestedLook(columns = true, suggestedTitle = true, sponsoredLabel = false)
  "columns_sponsored" ->
    HomeSuggestedLook(columns = true, suggestedTitle = true, sponsoredLabel = true)

  else -> TODAY
}

/**
 * The ads received, cut into columns of [SUGGESTED_ROWS_PER_COLUMN] from top to bottom, at
 * most [SUGGESTED_MAX_ADS] of them: the one place that limits them. Each keeps its place in
 * the list received, which is the position its click and its impression report.
 */
internal fun <T> suggestedColumns(ads: List<T>): List<List<IndexedValue<T>>> =
  ads.take(SUGGESTED_MAX_ADS).withIndex().chunked(SUGGESTED_ROWS_PER_COLUMN)

/** The places of the ads in [column] of [columns]: none for a column that is not there. */
internal fun <T> List<List<IndexedValue<T>>>.adsIn(column: Int): List<Int> =
  getOrNull(column).orEmpty().map { it.index }

/**
 * Whether a column laid out from [start] and [size] wide counts as seen in a list that shows
 * what lies between [viewportStart] and [viewportEnd]: at least half of it is inside. A
 * column holds three ads, and the one that only peeks at the end shows none of them to read;
 * today's row counts an icon as soon as any of it shows, and an icon is one ad.
 */
internal fun showsEnough(start: Int, size: Int, viewportStart: Int, viewportEnd: Int): Boolean {
  val inside = minOf(start + size, viewportEnd) - maxOf(start, viewportStart)
  return size > 0 && inside * 2 >= size
}

/**
 * How wide a column is in a list [viewport] wide: narrower than the list by the start padding,
 * the gap between columns and [SUGGESTED_PEEK], so that the next column shows at the end and
 * says the list scrolls. Never wider than [SUGGESTED_MAX_COLUMN_WIDTH], so that a tablet shows
 * several columns instead of a few long rows.
 */
internal fun suggestedColumnWidth(viewport: Dp): Dp =
  (viewport - SUGGESTED_SIDE_PADDING - SUGGESTED_COLUMN_GAP - SUGGESTED_PEEK)
    .coerceIn(SUGGESTED_MIN_COLUMN_WIDTH, SUGGESTED_MAX_COLUMN_WIDTH)

internal const val SUGGESTED_MAX_ADS = 20
internal const val SUGGESTED_ROWS_PER_COLUMN = 3

internal val SUGGESTED_SIDE_PADDING = 16.dp
internal val SUGGESTED_COLUMN_GAP = 16.dp
internal val SUGGESTED_PEEK = 40.dp
internal val SUGGESTED_MIN_COLUMN_WIDTH = 240.dp
internal val SUGGESTED_MAX_COLUMN_WIDTH = 360.dp

private val TODAY =
  HomeSuggestedLook(columns = false, suggestedTitle = false, sponsoredLabel = false)
