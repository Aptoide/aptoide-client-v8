package com.aptoide.android.aptoidegames.search.presentation

import cm.aptoide.pt.feature_apps.data.App
import com.aptoide.android.aptoidegames.appview.showsDownloads
import com.aptoide.android.aptoidegames.appview.showsRating
import com.aptoide.android.aptoidegames.appview.showsSize
import java.text.Normalizer

/** What the top of the results needs to know of a result: its name and its downloads. */
internal data class SearchCandidate(
  val name: String,
  val downloads: Long?,
)

/**
 * A name or a search as they are compared: trimmed, in lower case, with inner spaces made
 * one, accents dropped ("Pokémon" reads as "pokemon") and the trade mark signs ™ ® © ℠ left
 * out. Other punctuation is kept: it is what tells a subtitle apart.
 */
internal fun normalisedAppName(text: String): String =
  Normalizer.normalize(text, Normalizer.Form.NFD)
    .replace(COMBINING_MARKS, "")
    .replace(TRADE_MARKS, "")
    .lowercase()
    .trim()
    .replace(SPACES, " ")

/**
 * The position of the result the user was looking for, of [results] in the order the server
 * sent them, or null when none stands out. Checked in this order:
 * 1. the first result named as [searchText];
 * 2. the first result, when its name is [searchText] followed by a subtitle: a colon or a
 *    dash, with or without spaces, and more after it;
 * 3. the first result, when it has at least ten times the downloads of the second. Unknown
 *    or zero downloads never do.
 */
internal fun dominantMatchIndex(searchText: String, results: List<SearchCandidate>): Int? {
  val search = normalisedAppName(searchText)
  if (search.isEmpty() || results.isEmpty()) return null

  val named = results.indexOfFirst { normalisedAppName(it.name) == search }
  if (named >= 0) return named

  val first = results.first()
  val rest = normalisedAppName(first.name).takeIf { it.startsWith(search) }
    ?.substring(search.length)
  if (rest != null && SUBTITLE.matches(rest)) return 0

  val firstDownloads = first.downloads?.takeIf { it > 0 } ?: return null
  val secondDownloads = results.getOrNull(1)?.downloads?.takeIf { it > 0 } ?: return null
  return 0.takeIf { firstDownloads >= DOWNLOADS_FACTOR * secondDownloads }
}

/**
 * The results with the dominant match taken out of them, to be shown on top. The others
 * keep their order and the match is not repeated.
 *
 * @property dominant the match, or null when there is none.
 * @property rest the results below it.
 */
internal data class SearchTop<T>(
  val dominant: T?,
  val rest: List<T>,
)

/**
 * The top of these results for [searchText]. Only the first [firstPage] results decide the
 * match, so that a page read later never moves what the user is already looking at.
 */
internal fun <T> List<T>.searchTop(
  searchText: String,
  firstPage: Int,
  candidate: (T) -> SearchCandidate,
): SearchTop<T> {
  val index = dominantMatchIndex(searchText, take(firstPage).map(candidate))
    ?: return SearchTop(dominant = null, rest = this)
  return SearchTop(dominant = get(index), rest = filterIndexed { i, _ -> i != index })
}

/** This result as a candidate: its downloads only when it knows them. */
internal fun App.asSearchCandidate(): SearchCandidate = SearchCandidate(
  name = name,
  downloads = pDownloads.takeIf { showsDownloads && it > 0 }?.toLong(),
)

/** What the card of the dominant match says of it: each fact only when the result has it. */
internal data class MatchCardFacts(
  val rating: Double?,
  val downloads: Int?,
  val size: Long?,
  val bonus: Boolean,
)

/** The facts of this result's card. One it does not carry is null: never shown as a zero. */
internal fun App.matchCardFacts(): MatchCardFacts = MatchCardFacts(
  rating = pRating.avgRating.takeIf { showsRating && it > 0.0 },
  downloads = pDownloads.takeIf { showsDownloads && it > 0 },
  size = appSize.takeIf { showsSize && it > 0 },
  bonus = isAppCoins,
)

private const val DOWNLOADS_FACTOR = 10
private val COMBINING_MARKS = Regex("\\p{Mn}+")
private val TRADE_MARKS = Regex("[™®©℠]")
private val SPACES = Regex("\\s+")
private val SUBTITLE = Regex("\\s*[:\\-–—]\\s*\\S.*")
