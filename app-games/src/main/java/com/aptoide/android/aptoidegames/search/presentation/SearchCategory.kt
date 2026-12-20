package com.aptoide.android.aptoidegames.search.presentation

import cm.aptoide.pt.feature_categories.domain.Category
import cm.aptoide.pt.feature_categories.domain.categorySlug
import com.aptoide.android.aptoidegames.analytics.dto.AnalyticsUIContext
import com.aptoide.android.aptoidegames.analytics.dto.BundleMeta
import com.aptoide.android.aptoidegames.analytics.presentation.withItemPosition
import com.aptoide.android.aptoidegames.categories.analytics.CategoriesAnalytics
import com.aptoide.android.aptoidegames.categories.presentation.buildCategoryDetailRoute
import java.text.Normalizer
import java.util.Locale

/**
 * The arm of [searchCategory][com.aptoide.android.aptoidegames.experiments.searchCategory]
 * with the shortcut to the genre.
 */
internal const val SEARCH_CATEGORY_SHORTCUT = "shortcut"

/** Where the results of a search are, as the exposure of the shortcut's test is reported. */
internal const val SEARCH_CATEGORY_SURFACE = "search_results"

/** The placement of the shortcut, for what is installed from the genre opened from it. */
internal val SEARCH_CATEGORY_META = BundleMeta(tag = "search-category", bundleSource = "app")

/** The UTM content of the shortcut. */
internal const val SEARCH_CATEGORY_UTM_CONTENT = "search-category"

/** The place the shortcut reports: it is the first line of the results. */
private const val SHORTCUT_POSITION = 0

// Set before the tables below, which are normalised as the file is read, top to bottom.
// Accents, once split from their letters, and the marks that are not seen (the direction
// marks a right-to-left keyboard adds, zero-width spaces)
private val MARKS = Regex("[\\p{Mn}\\p{Cf}]+")

// Spaces of every kind (a no-break or an ideographic one too), hyphens, underscores, ampersands
private val SEPARATORS = Regex("[-_&\\s\\p{Z}]+")

/** The generic words for "games" left out at the end of a search, before a space. */
private val GENERIC_ENDINGS = listOf("games", "game", "apps", "app")

/**
 * The generic words for "games" left out at the start of a search, after a space. Longer
 * ones first, so that "juegos de" is left out whole and not as "juegos".
 */
private val GENERIC_STARTS = listOf(
  "juegos de", "juego de", "juegos",
  "jogos de", "jogo de", "jogos",
  "jeux de", "jeu de", "jeux",
  "العاب", "ألعاب",
).map(::normalisedTerm)

/**
 * Words people search for a genre by that are none of its names, from the benchmark's search
 * data: the word, normalised, and the name of the genre it means, as the services name it. A
 * word whose genre the app does not list means nothing. The table is the experiment's: it
 * goes when the experiment goes, or to the services if it stays.
 */
private val GENRE_WORDS = mapOf(
  "chess" to "board",
  "ludo" to "board",
  "slot" to "casino",
  "slots" to "casino",
  "poker" to "card",
  "cards" to "card",
  "football" to "sports-games",
  "soccer" to "sports-games",
  "sports" to "sports-games",
  "simulator" to "simulation",
  "bus simulator" to "simulation",
  "rpg" to "role-playing",
)

/** Whether [arm] is the one with the shortcut: any other, an unknown one too, is today's. */
internal fun showsCategoryShortcut(arm: String): Boolean = arm == SEARCH_CATEGORY_SHORTCUT

/**
 * [text] as it is compared: trimmed, lowercase, without accents or marks that are not seen,
 * and with hyphens, underscores, ampersands and runs of spaces of any kind as one space.
 * "Cards & Casino", "cards-casino" and "Cárds  casino" all read "cards casino".
 */
internal fun normalisedTerm(text: String): String =
  Normalizer.normalize(text.trim().lowercase(Locale.ROOT), Normalizer.Form.NFD)
    .replace(MARKS, "")
    .replace(SEPARATORS, " ")
    .trim()

/**
 * The forms of a search to match, normalised: as it is, then without one generic word for
 * "games" at its end or at its start, when it has more than that word.
 */
private fun termForms(term: String): List<String> {
  val text = normalisedTerm(term)
  val withoutGeneric = GENERIC_ENDINGS.firstOrNull { text.endsWith(" $it") }
    ?.let { text.removeSuffix(" $it").trim() }
    ?: GENERIC_STARTS.firstOrNull { text.startsWith("$it ") }
      ?.let { text.removePrefix("$it ").trim() }
  return listOfNotNull(text, withoutGeneric).filter { it.isNotEmpty() }
}

/**
 * The genre a search for [term] means, of [categories] (in the order the app lists them): the
 * first whose title or name equals the search, as it is or without a generic word for
 * "games"; else the genre a word of [GENRE_WORDS] means, when the app lists it. Equal, never
 * contained: "racing rivals" means no genre. Null when the search means none.
 */
internal fun categoryFor(term: String, categories: List<Category>): Category? {
  val forms = termForms(term)
  if (forms.isEmpty() || categories.isEmpty()) return null
  // By the slug: the name of a genre of the new services starts with its parent
  val named = categories.map { normalisedTerm(it.title) to normalisedTerm(categorySlug(it.name)) }
  forms.forEach { form ->
    val index = named.indexOfFirst { (title, name) -> title == form || name == form }
    if (index >= 0) return categories[index]
  }
  return forms.firstNotNullOfOrNull { form ->
    GENRE_WORDS[form]?.let { name -> categories.firstOrNull { categorySlug(it.name) == name } }
  }
}

/**
 * The page of [category] opened from the shortcut: it names the shortcut's place, and keeps
 * the search the screen adds on the way. Unlike a genre to browse, this one is an answer to
 * that search, and what is installed there is attributed to the term.
 */
internal fun searchCategoryRoute(category: Category): String =
  buildCategoryDetailRoute(category.title, category.name).withItemPosition(SHORTCUT_POSITION)

/**
 * A tap on the shortcut to [category]: reported as a tap on a genre at the shortcut's place,
 * as a genre to browse is, and its page opened.
 */
internal fun openSearchCategory(
  category: Category,
  analyticsContext: AnalyticsUIContext,
  categoriesAnalytics: CategoriesAnalytics,
  navigate: (String) -> Unit,
) {
  categoriesAnalytics.sendCategoryClick(
    categoryName = category.name,
    analyticsContext = analyticsContext.copy(itemPosition = SHORTCUT_POSITION),
  )
  navigate(searchCategoryRoute(category))
}
