package com.aptoide.android.aptoidegames.categories.presentation

import cm.aptoide.pt.feature_categories.domain.Category
import com.aptoide.android.aptoidegames.analytics.dto.AnalyticsUIContext
import java.text.NumberFormat
import java.util.Locale

/** The arm of [browseCategories] that shows the genres beside the games of the one picked. */
internal const val TWO_COLUMNS = "two_columns"

/** Where the categories screen is, as its exposure reports it. */
internal const val CATEGORIES_SURFACE = "categories"

/** The screen name the category screen reports, and a genre's list of games as it. */
internal const val CATEGORY_SCREEN = "CategoryView"

/**
 * The genre the two columns show: the one the user [picked], else the first. A name that is
 * no longer in the list, as after the genres are read again, counts as none. Null only when
 * there is no genre at all.
 */
internal fun List<Category>.selectedGenre(picked: String?): Category? =
  find { it.name == picked } ?: firstOrNull()

/** How many games a genre lists, to be shown: [quantity] picks the plural, [formatted] is said. */
internal data class GamesCount(val quantity: Int, val formatted: String)

/**
 * The count a genre's header shows: none when the backend does not know it, and none for an
 * empty genre either, since "0 games" over a list that may still fill reads as broken.
 */
internal fun gamesCount(appCount: Int?, locale: Locale): GamesCount? =
  appCount?.takeIf { it > 0 }?.let {
    GamesCount(quantity = it, formatted = NumberFormat.getIntegerInstance(locale).format(it))
  }

/**
 * What the list of the genre shown reports, drawn inside [this] screen: the category screen
 * the list stands for, as if a tap on the grid's tile at [selectedIndex] had opened it from
 * here. A download from the list then reads as one from that screen does in the grid.
 */
internal fun AnalyticsUIContext.forGenreList(selectedIndex: Int): AnalyticsUIContext = copy(
  currentScreen = CATEGORY_SCREEN,
  previousScreen = currentScreen,
  itemPosition = selectedIndex
)
