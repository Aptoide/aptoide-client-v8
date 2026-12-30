package com.aptoide.android.aptoidegames.theme

import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Shape of a game's feature graphic and of everything drawn around it (border, scrim).
 * Brand-specific like [BrandPrimary]: Aptoide Games = square corners.
 */
internal val FeatureGraphicShape: Shape = RectangleShape

/** Shape of the "Earn $X" badge drawn inside the feature graphic's corner. */
internal val RewardBadgeShape: Shape = RectangleShape

/** Shape of the Play & Earn progress bars, same brand rule as [FeatureGraphicShape]. */
internal val ProgressBarShape: Shape = RectangleShape

/** Outline of the compact sponsored result of a search, like the banner it stands for. */
internal val SponsoredResultShape: Shape = RectangleShape

/** Shape of the card of a search's dominant match, like the sponsored result below it. */
internal val MatchCardShape: Shape = RectangleShape

/** Shape of a chip that filters a list, same brand rule as the buttons. */
internal val ChipShape: Shape = RectangleShape

/** Shape of a card that holds an app, as on the Top Charts podium. */
internal val CardShape: Shape = RectangleShape

/** Shape of the install stage cards on a game's Rewards tab (AND-1005). */
internal val PaEStageCardShape: Shape = RectangleShape

/**
 * Width of the coloured edge of a promoted game's card in a search.
 * Brand-specific like [BrandPrimary]: Aptoide Games = a line.
 */
internal val PromotedCardAccentWidth: Dp = 4.dp
