package com.aptoide.android.aptoidegames.home

import androidx.annotation.StringRes
import cm.aptoide.pt.feature_apps.presentation.AppsListUiState
import cm.aptoide.pt.feature_home.domain.Bundle
import cm.aptoide.pt.feature_home.domain.BundleContent
import cm.aptoide.pt.feature_home.domain.Type
import cm.aptoide.pt.feature_home.domain.WidgetActionType
import com.aptoide.android.aptoidegames.R

/** The arm of [homeGenres] that puts every genre row in one module. */
internal const val GENRES_SELECTOR = "selector"

/** Where the genres are, as their exposure reports it. */
internal const val GENRES_SURFACE = "home"

/** The tag of the module that stands in the list where the first genre row was. */
internal const val GENRES_TAG = "home-genres"

/** How many apps of the chosen genre the module shows. */
internal const val GENRE_APPS = 3

// A home with fewer genre rows than this keeps them as rows, with no experiment
private const val MIN_GENRE_ROWS = 3

// The rows that show a list of apps read by their tag: what a genre row is
private val GENRE_ROW_TYPES = setOf(Type.APP_GRID, Type.CAROUSEL, Type.CAROUSEL_LARGE)

// <genre>-games, the genre in lowercase words joined by hyphens. A word is not a number alone:
// a number is a place, as in the names the new home gives by kind and place
private val GENRE_NAME = Regex("((?:[a-z0-9]*[a-z][a-z0-9]*)(?:-[a-z0-9]*[a-z][a-z0-9]*)*)-games")

/**
 * The genre of this row, as its name says it (`<genre>-games`, on a home of v7
 * `apps-group-<genre>-games` and on one of the new services `home-<genre>-games`), or null
 * for a row that is no genre: one with another name or none, one that is no list of apps, or
 * a card of a home answered whole. The top games chart reads as the genre "top", on both.
 */
internal fun Bundle.genreKey(): String? = rowName
  ?.takeIf { type in GENRE_ROW_TYPES && content !is BundleContent.Promo }
  ?.let { GENRE_NAME.matchEntire(it) }
  ?.groupValues?.get(1)

/**
 * Whether this is the module that stands in the list for the genre rows: the row the genres
 * experiment puts there, which holds nothing. A section of the new services named "genres"
 * has the same tag and holds its apps: it is a row like any other.
 */
internal fun Bundle.isGenresModule(): Boolean = tag == GENRES_TAG && content == null

/**
 * The genre rows of a home, in its order, and the home the selector arm draws: the first genre
 * row replaced by the module and the others left out.
 */
internal data class GenreHome(
  val genres: List<Bundle>,
  val selectorBundles: List<Bundle>,
)

/**
 * This home's genres, or null for a home with too few for a module of its own: such a home is
 * drawn as it is, with no experiment.
 */
internal fun List<Bundle>.groupGenres(): GenreHome? {
  // A genre the home repeats is one genre, the first of its rows: a chip each
  val genres = filter { it.genreKey() != null }.distinctBy { it.genreKey() }
  if (genres.size < MIN_GENRE_ROWS) return null
  val first = indexOfFirst { it.genreKey() != null }
  val selectorBundles = mapIndexedNotNull { index, bundle ->
    when {
      index == first -> genresBundle(bundle)
      bundle.genreKey() != null -> null
      else -> bundle
    }
  }
  return GenreHome(genres = genres, selectorBundles = selectorBundles)
}

// Stands in the list for the module. A list of apps to the ads, which keep clear of sponsored
// rows only; it is drawn by its tag and never as a grid.
private fun genresBundle(first: Bundle) = Bundle(
  title = "",
  actions = emptyList(),
  type = Type.APP_GRID,
  tag = GENRES_TAG,
  timestamp = first.timestamp,
)

/**
 * What the See All of this genre reads, by its tag in the urls cache: a row of v7 reads its
 * own list, kept under its tag; a row of the new services holds its apps and has no list of
 * its own, and reads the rest of its collection, which its offer to see all keeps. Null for
 * one that offers none: it has no See All.
 */
internal fun Bundle.genreSeeAllTag(): String? = if (content == null) {
  tag
} else {
  actions.firstOrNull {
    it.type == WidgetActionType.BUTTON && it.tag.endsWith(MORE_SUFFIX) && LIST_OF_APPS in it.url
  }?.tag
}

// The end of the tag of an offer to see all of a row, and what the url of a list of apps has
private const val MORE_SUFFIX = "-more"
private const val LIST_OF_APPS = "listApps/"

/** How a chip names a genre: by a string of the app, or by its key made readable. */
internal sealed interface GenreName {
  data class Known(@StringRes val res: Int) : GenreName
  data class Made(val name: String) : GenreName
}

/**
 * The name of the genre [key]: the app's word for it, or else the key with its words in
 * capitals (`tower-defense` is "Tower Defense").
 */
internal fun genreName(key: String): GenreName = GENRE_NAMES[key]
  ?.let { GenreName.Known(it) }
  ?: GenreName.Made(
    key.split('-').filter { it.isNotEmpty() }
      .joinToString(" ") { word -> word.replaceFirstChar { it.uppercaseChar() } }
  )

private val GENRE_NAMES = mapOf(
  "simulation" to R.string.home_genre_simulation,
  "idle-and-clicker" to R.string.home_genre_idle_and_clicker,
  "mmorpgs" to R.string.home_genre_mmorpgs,
  "action" to R.string.home_genre_action,
  "card-and-board" to R.string.home_genre_card_and_board,
  "fantasy" to R.string.home_genre_fantasy,
  "strategy" to R.string.home_genre_strategy,
  "horror" to R.string.home_genre_horror,
  "anime-inspired" to R.string.home_genre_anime_inspired,
  "casual" to R.string.home_genre_casual,
  "rpg" to R.string.home_genre_rpg,
  "battle-royale" to R.string.home_genre_battle_royale,
)

/** Of these genre rows, the one with the genre [key], or the first when none has it. */
internal fun List<Bundle>.selectedGenre(key: String?): Bundle =
  firstOrNull { key != null && it.genreKey() == key } ?: first()

/**
 * How far a row of chips scrolls so that the chip from [start] to [end] is whole between the
 * row's edges, [visibleStart] and [visibleEnd]: 0 when it already is.
 */
internal fun chipScrollDelta(start: Int, end: Int, visibleStart: Int, visibleEnd: Int): Int =
  when {
    start < visibleStart -> start - visibleStart
    end > visibleEnd -> end - visibleEnd
    else -> 0
  }

/**
 * Whether the module counts as seen while the chosen genre's apps are in this state. A genre
 * row of today's home counts while it reads its apps and once it shows them, and draws nothing
 * when it has none or cannot read them: the module counts in the same states, so both arms
 * count the same users.
 */
internal fun AppsListUiState.countsAsSeen(): Boolean =
  this is AppsListUiState.Idle || this == AppsListUiState.Loading
