package com.aptoide.android.aptoidegames.home

import androidx.compose.runtime.Composable
import com.aptoide.android.aptoidegames.R

/**
 * The chips of Top Charts in Aptoide, a store of apps and games: the whole chart, the apps
 * alone and the games alone. Both are categories of the catalog, each the parent of its own.
 */
internal val parentFilters: List<ChartFilter> = listOf(
  allFilter,
  ChartFilter(
    id = "applications",
    category = "applications",
    titleRes = R.string.top_charts_filter_apps,
  ),
  ChartFilter(
    id = "games",
    category = "games",
    titleRes = R.string.top_charts_filter_games,
  ),
)

@Composable
internal fun rememberTopChartsFilters(): List<ChartFilter> = parentFilters
