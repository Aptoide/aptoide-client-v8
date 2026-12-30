package com.aptoide.android.aptoidegames.ads.competitive

/**
 * A screen that can show the card.
 *
 * @property key what the live-ops document and its counters call it.
 * @property tag what the analytics and the attribution of an install call it.
 */
internal enum class CompetitiveSurface(val key: String, val tag: String) {
  SEARCH(key = "search", tag = "search"),
  APP_VIEW(key = "app_view", tag = "appview");

  companion object {
    fun of(key: String): CompetitiveSurface? = entries.find { it.key == key }
  }
}

/**
 * The sentence that names the competitor. The document only picks one of these: the words are
 * the store's own string resources, so that nothing written on a server is shown as a claim
 * about another company's app.
 */
internal enum class CompetitiveHeadline(val key: String) {
  SWITCH("switch"),
  LIKE("like"),
  ALTERNATIVE("alternative");

  companion object {
    fun of(key: String): CompetitiveHeadline? = entries.find { it.key == key }
  }
}

/** How a term is looked for in a search. */
internal enum class CompetitiveMatch(val key: String) {
  EXACT("exact"),
  PREFIX("prefix"),
  WORD("word");

  companion object {
    fun of(key: String): CompetitiveMatch? = entries.find { it.key == key }
  }
}

internal data class CompetitiveTerm(val text: String, val match: CompetitiveMatch)

/** How often one promoted game may be shown to one phone. */
internal data class CompetitiveCaps(
  val perDay: Int = DEFAULT_PER_DAY,
  val perWeek: Int = DEFAULT_PER_WEEK,
) {
  companion object {
    const val DEFAULT_PER_DAY = 3
    const val DEFAULT_PER_WEEK = 8
  }
}

/**
 * One rule of the live-ops document: on the search or the page of a competitor, promote a game.
 *
 * @property headline null when the document names one this build does not have: such a rule is
 *   written for a later version, and is skipped.
 * @property tagline the line under the game's name, by language tag.
 * @property share the percentage of phones the rule is for.
 * @property startsAt when the rule starts, in epoch milliseconds; null for already.
 * @property endsAt when it ends, not included; null for never.
 */
internal data class CompetitiveRule(
  val id: String,
  val campaign: String,
  val priority: Int,
  val promotedPackage: String,
  val competitorName: String,
  val packages: List<String>,
  val terms: List<CompetitiveTerm>,
  val surfaces: Set<CompetitiveSurface>,
  val headline: CompetitiveHeadline?,
  val tagline: Map<String, String>,
  val share: Int,
  val includedGeos: Set<String>,
  val excludedGeos: Set<String>,
  val startsAt: Long?,
  val endsAt: Long?,
  val minStoreBuild: Int,
)

/** The live-ops document, with only the rules this build could read. */
internal data class CompetitiveRuleset(
  val version: Long,
  val ttlSeconds: Long,
  val caps: CompetitiveCaps,
  val rules: List<CompetitiveRule>,
)

/** What the user did that a rule may answer to. */
internal sealed interface CompetitiveTrigger {
  val surface: CompetitiveSurface

  data class Search(val query: String) : CompetitiveTrigger {
    override val surface = CompetitiveSurface.SEARCH
  }

  data class Page(val packageName: String) : CompetitiveTrigger {
    override val surface = CompetitiveSurface.APP_VIEW
  }
}

/**
 * Why no card is shown. In the order the gates are asked, so that of several rules that do not
 * show the one that came closest gives the reason.
 */
internal enum class CompetitiveSkipReason {
  UNAVAILABLE,
  NO_RULES,
  SURFACE,
  UNKNOWN_HEADLINE,
  STORE_BUILD,
  NOT_NOW,
  GEO,
  NO_TRIGGER,
  INSTALLED,
  OWN_PAGE,
  CAPPED,
  SHARE,
}

internal sealed interface CompetitiveDecision {
  data class Show(val rule: CompetitiveRule) : CompetitiveDecision
  data class None(val reason: CompetitiveSkipReason) : CompetitiveDecision
}
