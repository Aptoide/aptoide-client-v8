package com.aptoide.android.aptoidegames.home

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import cm.aptoide.pt.feature_categories.presentation.AllCategoriesUiState
import cm.aptoide.pt.feature_categories.presentation.rememberAllCategories

/**
 * The chips of Top Charts in Aptoide Games, a store of games: the whole chart, then each
 * genre of the categories screen. Until the genres are read, and if they cannot be, the
 * whole chart alone: the chart never waits for them.
 */
@Composable
internal fun rememberTopChartsFilters(): List<ChartFilter> {
  val (uiState, _) = rememberAllCategories()
  val genres = (uiState as? AllCategoriesUiState.Idle)?.categories.orEmpty()
  return remember(genres) { genreFilters(genres) }
}
