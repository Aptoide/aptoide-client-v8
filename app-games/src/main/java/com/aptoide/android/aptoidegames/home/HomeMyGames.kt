package com.aptoide.android.aptoidegames.home

import cm.aptoide.pt.feature_apps.data.MyGamesApp
import cm.aptoide.pt.feature_home.domain.Bundle
import cm.aptoide.pt.feature_home.domain.BundleContent
import cm.aptoide.pt.feature_home.domain.Type
import com.aptoide.android.aptoidegames.feature_apps.presentation.MyGamesBundleUiState

/** The arm of the My Games experiment that draws the row as a thin strip of small icons. */
internal const val MY_GAMES_STRIP = "strip"

/** Where the row is, as its exposure reports it. */
internal const val MY_GAMES_SURFACE = "home"

/** The space above the strip's title line. */
internal const val MY_GAMES_STRIP_TOP_DP = 8

/** The strip's title line: the title and "See All". */
internal const val MY_GAMES_STRIP_HEADER_DP = 24

/** The space between the title line and the icons. */
internal const val MY_GAMES_STRIP_GAP_DP = 8

/** The side of a game's icon in the strip, and its touch target. */
internal const val MY_GAMES_STRIP_ICON_DP = 48

/** The space under the icons, where no GameGenie line follows them. */
internal const val MY_GAMES_STRIP_BOTTOM_DP = 8

/** The space between two icons of the strip. */
internal const val MY_GAMES_STRIP_ICON_SPACING_DP = 12

/**
 * The strip's height without the GameGenie line: its top space, title line, gap, icons and
 * the space under them. It is the height the strip holds while the games are read.
 */
internal const val MY_GAMES_STRIP_HEIGHT_DP = MY_GAMES_STRIP_TOP_DP +
  MY_GAMES_STRIP_HEADER_DP +
  MY_GAMES_STRIP_GAP_DP +
  MY_GAMES_STRIP_ICON_DP +
  MY_GAMES_STRIP_BOTTOM_DP

/**
 * Whether this is the My Games row: a row of the My Games type that is not a card of a home
 * answered whole. A home without one (the Aptoide brand) is drawn as it is, with no
 * experiment.
 */
internal fun Bundle.isMyGamesRow(): Boolean =
  type == Type.MY_GAMES && content !is BundleContent.Promo

/** What the strip draws. */
internal sealed interface StripContent {
  /** The band with [games], in the order and number of today's list. */
  data class Band(val games: List<MyGamesApp>) : StripContent

  /** The band's place, empty, while the games are read. */
  data object Placeholder : StripContent

  /** Nothing to see: no game is installed. */
  data object Hidden : StripContent
}

/** What the strip draws for the installed games in [state]. */
internal fun stripShows(state: MyGamesBundleUiState): StripContent = when (state) {
  is MyGamesBundleUiState.AppsList -> StripContent.Band(state.installedAppsList)
  MyGamesBundleUiState.Loading -> StripContent.Placeholder
  MyGamesBundleUiState.Empty -> StripContent.Hidden
}
