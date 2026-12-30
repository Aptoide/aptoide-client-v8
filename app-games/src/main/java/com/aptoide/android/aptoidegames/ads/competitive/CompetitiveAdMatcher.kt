package com.aptoide.android.aptoidegames.ads.competitive

import java.text.Normalizer
import java.util.Locale

/**
 * Whether a search, or a page, is one a rule was written for. The live-ops console previews
 * rules with the same reading of a search, held to the same test vectors: changing it here
 * alone would make the preview lie.
 */
internal object CompetitiveAdMatcher {

  /** Shorter searches match nothing: two letters start the name of too many apps. */
  private const val MIN_QUERY_LENGTH = 3

  private val MARKS = Regex("\\p{M}+")
  private val NOT_LETTER_NOR_DIGIT = Regex("[^\\p{L}\\p{Nd}]+")

  /** [text] in lower case, without accents or punctuation, its words one space apart. */
  fun normalise(text: String): String =
    Normalizer.normalize(text.lowercase(Locale.ROOT), Normalizer.Form.NFD)
      .replace(MARKS, "")
      .replace(NOT_LETTER_NOR_DIGIT, " ")
      .trim()

  fun matches(term: CompetitiveTerm, query: String): Boolean {
    val searched = normalise(query)
    val wanted = normalise(term.text)
    if (searched.length < MIN_QUERY_LENGTH || wanted.isEmpty()) return false
    return when (term.match) {
      CompetitiveMatch.EXACT -> searched == wanted
      CompetitiveMatch.PREFIX -> searched.startsWith(wanted)
      CompetitiveMatch.WORD -> " $searched ".contains(" $wanted ")
    }
  }

  fun matchesPackage(rule: CompetitiveRule, packageName: String): Boolean =
    packageName in rule.packages
}
