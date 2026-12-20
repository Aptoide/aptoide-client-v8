package com.aptoide.android.aptoidegames.home

import cm.aptoide.pt.feature_home.domain.HomeRowLayouts
import cm.aptoide.pt.feature_home.domain.Type

/**
 * How a home of the new services draws the rows this build's home of v7 draws its own way,
 * when the curator sent no layout with them, by their names: the charts in a grid and Just
 * Arrived as a carousel of large cards, as both brands' homes do, and Editors' Choice as the
 * brand's does ([EDITORS_CHOICE_LAYOUT]). The experiments on these rows take today's look for
 * their control. Every other row sent no layout is drawn by the kind of its section.
 */
internal val NAMED_ROW_LAYOUTS = HomeRowLayouts(
  mapOf(
    TRENDING_ROW to Type.APP_GRID,
    TOP_APPS_ROW to Type.APP_GRID,
    TOP_GAMES_ROW to Type.APP_GRID,
    JUST_ARRIVED_ROW to Type.CAROUSEL_LARGE,
    EDITORS_CHOICE_ROW to EDITORS_CHOICE_LAYOUT,
  )
)
