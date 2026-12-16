package com.aptoide.android.aptoidegames.categories.presentation

import cm.aptoide.pt.feature_categories.domain.Category
import com.aptoide.android.aptoidegames.analytics.dto.AnalyticsUIContext
import java.text.NumberFormat
import java.util.Locale

/** The arm of [browseCategories] that shows the genres beside the games of the one picked. */
internal const val TWO_COLUMNS = "two_columns"

/** Where the categories screen is, as its exposure reports it. */
internal const val CATEGORIES_SURFACE = "categories"

/** The screen name a category's list of games reports, as the category screen does. */
internal const val CATEGORY_SCREEN = "CategoryView"

/**
 * The genre the two columns show: the one the user picked ([saved]), else the one the screen
 * was opened with ([openedWith]), else the first. A name that is not in the list, as a route
 * can carry, counts as none. Null only when there is no genre at all.
 */
internal fun List<Category>.selectedGenre(saved: String?, openedWith: String?): Category? =
  find { it.name == saved } ?: find { it.name == openedWith } ?: firstOrNull()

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

/** Where an entry point of the home or of the grid leads. */
internal sealed interface CategoriesEntry {
  /** Every category: the categories screen, under [title] when the row has one. */
  data class All(val title: String?) : CategoriesEntry

  /** One category: [title] is what is shown, [name] the slug it is browsed by. */
  data class One(val title: String, val name: String, val rowTitle: String? = null) :
    CategoriesEntry
}

/**
 * The route [entry] opens for a user in [arm] of [browseCategories] (null while undecided,
 * which is control). The categories screen draws its own arm, so every arm opens it alike;
 * one category opens the two columns with it picked, or its own screen in control.
 */
internal fun CategoriesEntry.route(arm: String?): String = when (this) {
  is CategoriesEntry.All -> buildAllCategoriesRoute(categoriesBundleTitle = title)
  is CategoriesEntry.One -> when (arm) {
    TWO_COLUMNS -> buildAllCategoriesRoute(categoriesBundleTitle = rowTitle, genre = name)
    else -> buildCategoryDetailRoute(title = title, name = name)
  }
}

/**
 * What the list of the picked genre reports, drawn inside [this] screen: the category screen
 * the list stands for, as if it had been opened from here at [selectedIndex]. The genre the
 * screen was opened with ([openedWith]) reports as the category screen reached from where
 * this one was, so that a download looks as it did when the same entry opened that screen.
 */
internal fun AnalyticsUIContext.forGenreList(
  selectedIndex: Int,
  openedWith: Boolean,
): AnalyticsUIContext = when {
  openedWith -> copy(currentScreen = CATEGORY_SCREEN)
  else -> copy(
    currentScreen = CATEGORY_SCREEN,
    previousScreen = currentScreen,
    itemPosition = selectedIndex
  )
}
