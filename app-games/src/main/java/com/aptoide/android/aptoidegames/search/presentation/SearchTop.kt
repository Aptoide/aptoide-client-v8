package com.aptoide.android.aptoidegames.search.presentation

import cm.aptoide.pt.feature_apps.data.App
import com.aptoide.android.aptoidegames.appview.showsDownloads
import com.aptoide.android.aptoidegames.feature_apps.presentation.AppFacts
import com.aptoide.android.aptoidegames.feature_apps.presentation.facts
import java.text.Normalizer

/** What the top of the results needs to know of a result: its name and its downloads. */
internal data class SearchCandidate(
  val name: String,
  val downloads: Long?,
)

/**
 * A name or a search as they are compared: trimmed, in lower case, with inner spaces made
 * one, the accents of Latin letters dropped ("Pokémon" reads as "pokemon") and the trade
 * mark signs ™ ® © ℠ left out. Other punctuation is kept: it is what tells a subtitle apart.
 */
internal fun normalisedAppName(text: String): String =
  text.withoutLatinAccents()
    .replace(TRADE_MARKS, "")
    .lowercase()
    .trim()
    .replace(SPACES, " ")

/**
 * This text without the accents its Latin letters carry. A mark on a letter of another
 * script stays: there it makes another letter (が is not か, й is not и), and so another word.
 */
private fun String.withoutLatinAccents(): String {
  val kept = StringBuilder(length)
  var afterLatinLetter = false
  Normalizer.normalize(this, Normalizer.Form.NFD).forEach { char ->
    val accent = char in LATIN_ACCENTS
    if (!accent || !afterLatinLetter) kept.append(char)
    if (!accent) {
      afterLatinLetter = Character.UnicodeScript.of(char.code) == Character.UnicodeScript.LATIN
    }
  }
  return Normalizer.normalize(kept, Normalizer.Form.NFC)
}

/**
 * The position of the result the user was looking for, of [results] in the order the server
 * sent them, or null when none stands out. Checked in this order:
 * 1. the first result named as [searchText];
 * 2. the first result, when its name is [searchText] followed by a subtitle: a colon, or a
 *    dash set apart by spaces, and more after it. A hyphen inside a name is part of the
 *    name: who searches "spider" did not ask for "Spider-Man" by name;
 * 3. the first result, when it has at least ten times the downloads of the second. Unknown
 *    or zero downloads never do, so a single result is the match only by its name.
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
 * @property dominantIndex where the server had put the match, or null when there is none.
 */
internal data class SearchTop<T>(
  val dominant: T?,
  val rest: List<T>,
  val dominantIndex: Int? = null,
)

/**
 * Where a clicked result was, as the click reports it. The two arms of search_top are
 * compared by it: on the searches that had a match, and by the place the server gave.
 *
 * @property position its place on screen among the results, the first being 0.
 * @property serverPosition its place in the order the server sent.
 * @property dominantMatch whether the search had a dominant match, shown on top or not.
 */
data class SearchResultPlace(
  val position: Int,
  val serverPosition: Int,
  val dominantMatch: Boolean,
)

/** The place of the match when it is shown on top. */
internal fun SearchTop<*>.placeOfDominant() = SearchResultPlace(
  position = 0,
  serverPosition = dominantIndex ?: 0,
  dominantMatch = dominantIndex != null,
)

/**
 * The place of the result at [index] of [SearchTop.rest] when the match is shown on top:
 * one lower on screen than its place below the match, and for the server one further when
 * the match was above it.
 */
internal fun SearchTop<*>.placeOfRest(index: Int): SearchResultPlace {
  val matchIndex = dominantIndex
    ?: return SearchResultPlace(position = index, serverPosition = index, dominantMatch = false)
  return SearchResultPlace(
    position = index + 1,
    serverPosition = if (index < matchIndex) index else index + 1,
    dominantMatch = true,
  )
}

/** The place of the result at [index] of today's list, which shows the server's order. */
internal fun SearchTop<*>.placeInServerOrder(index: Int) = SearchResultPlace(
  position = index,
  serverPosition = index,
  dominantMatch = dominantIndex != null,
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
  return SearchTop(
    dominant = get(index),
    rest = filterIndexed { i, _ -> i != index },
    dominantIndex = index,
  )
}

/** This result as a candidate: its downloads only when it knows them. */
internal fun App.asSearchCandidate(): SearchCandidate = SearchCandidate(
  name = name,
  downloads = pDownloads.takeIf { showsDownloads && it > 0 }?.toLong(),
)

/**
 * What the card of the dominant match says of it: each fact only when the result has it.
 *
 * @param art the address of the result's art, when the card shows art and the result has some.
 */
internal data class MatchCardFacts(
  val rating: Double?,
  val downloads: Int?,
  val size: Long?,
  val bonus: Boolean,
  val developer: String?,
  val art: String?,
)

/**
 * The facts of this result's card. One it does not carry is null: never shown as a zero, an
 * empty name or a broken picture.
 *
 * @param showsArt whether the card shows art at all: [MATCH_CARD_SHOWS_ART], by brand.
 */
internal fun App.matchCardFacts(showsArt: Boolean = MATCH_CARD_SHOWS_ART): MatchCardFacts {
  val facts = facts(withDownloads = true, showsTrusted = false)
  return MatchCardFacts(
    rating = facts.rating,
    downloads = facts.downloads,
    size = facts.size,
    bonus = facts.bonus,
    developer = developerName?.trim()?.takeIf { it.isNotEmpty() },
    // A v7 result with no art carries the text "null" for its address
    art = featureGraphic.trim().takeIf { showsArt && it.isNotEmpty() && it != NO_ART },
  )
}

/** What the card's line under the name states: never the trusted mark. */
internal val MatchCardFacts.line: AppFacts
  get() = AppFacts(rating = rating, downloads = downloads, size = size, bonus = bonus)

private const val DOWNLOADS_FACTOR = 10
private const val NO_ART = "null"
private val LATIN_ACCENTS = '\u0300'..'\u036F'
private val TRADE_MARKS = Regex("[™®©℠]")
private val SPACES = Regex("\\s+")
private val SUBTITLE = Regex("\\s*:\\s*\\S.*|\\s+[-–—]\\s+\\S.*")
