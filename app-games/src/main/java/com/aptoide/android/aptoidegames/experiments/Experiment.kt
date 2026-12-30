package com.aptoide.android.aptoidegames.experiments

import com.aptoide.android.aptoidegames.ads.competitive.COMPETITIVE_CARD_ARM

/**
 * An A/B test: a slot of the app that shows one of several [arms], with [control] being the
 * screen as it is without the test. A user outside the test sees control as well, and is in
 * no arm.
 *
 * The [key] and the arms are written in the config service, kept on the device, sent through
 * routes and reported to the BI, so they are held to lowercase letters, digits and
 * underscores, and renaming one orphans what was written under the old name. Each is at most
 * 24 characters: two tests on one path are reported in one value, and Firebase keeps 100
 * characters of a value.
 *
 * @property key names the experiment: in its config key, [configKey], and in every report.
 * @property arms what the slot can show, the control among them.
 * @property control the arm that is today's screen.
 */
internal data class Experiment(
  val key: String,
  val arms: List<String>,
  val control: String,
) {
  init {
    require(NAME.matches(key)) { "'$key' is no experiment key: $NAME" }
    require(arms.size >= 2) { "'$key' needs a control and at least one other arm" }
    arms.forEach { require(NAME.matches(it)) { "'$it' is no arm name: $NAME" } }
    require(arms.none { it in COMMANDS }) { "'$key' has an arm named as a command: $COMMANDS" }
    require(arms.distinct() == arms) { "'$key' names an arm twice: $arms" }
    require(control in arms) { "'$key' has no arm called '$control': $arms" }
  }

  /** The key of the config service that answers this experiment's arm for a user. */
  val configKey: String get() = CONFIG_PREFIX + key

  /** The experiment and one of its arms as they are reported: `key:arm`. */
  fun tag(arm: String): String = "$key$TAG_SEPARATOR$arm"

  // Held by the class and not by the file: an experiment declared in this file is built
  // while the file is read, top to bottom, before any value written below it exists.
  private companion object {
    val NAME = Regex("[a-z][a-z0-9_]{0,23}")
    val COMMANDS = setOf("off", "ship")
  }
}

/**
 * What an [experiment]'s slot shows to this user: [arm].
 *
 * @property enrolled whether the user is in the test, in that arm. Only then is the user
 *   counted as exposed and the arm reported with what is installed from the slot. A user the
 *   test does not reach sees the control, and one shown an arm that was shipped to everyone
 *   sees that arm: neither is in the test.
 */
internal data class Assignment(
  val experiment: Experiment,
  val arm: String,
  val enrolled: Boolean,
) {
  /** The arm as it is reported, `key:arm`, or null for a user who is not in the test. */
  val reportedTag: String? get() = experiment.tag(arm).takeIf { enrolled }
}

/**
 * The sponsored block of the Aptoide Games home (APT-314): today's row of icons, against
 * columns of three rows with an install label, titled "Suggested for you", without or with a
 * "Sponsored" label by the title.
 */
internal val homeSuggested = Experiment(
  key = "home_suggested",
  arms = listOf("row", "columns", "columns_sponsored"),
  control = "row",
)

/**
 * The top of the search results: today's sponsored banner above the results (banner), or the
 * result the user was looking for first, as a card, with the sponsored result as a compact
 * row below it (match_first).
 */
internal val searchTop = Experiment(
  key = "search_top",
  arms = listOf("banner", "match_first"),
  control = "banner",
)

/**
 * The categories screen: today's grid of genres (`grid`), or the genres in a rail beside the
 * games of the one picked (`two_columns`). Declared above [declaredExperiments]: a file's
 * values are set in the order they are written.
 */
internal val browseCategories = Experiment(
  key = "browse_categories",
  arms = listOf("grid", "two_columns"),
  control = "grid",
)

/**
 * Top Charts: today's list against one that leaves out the apps already on the phone, crowns
 * the first three on a podium and filters by chips.
 *
 * Declared above [declaredExperiments]: a file's values are set in the order they are written.
 */
internal val topCharts = Experiment(
  key = "top_charts",
  arms = listOf("list", "podium"),
  control = "list",
)

/**
 * The Editor's Choice row of the home (APT-323): today's carousel, against one highlighted
 * pick that changes by itself until touched, with a strip of every pick's icon under it.
 */
internal val homeEditorsChoice = Experiment(
  key = "home_editors_choice",
  arms = listOf("carousel", "highlight"),
  control = "carousel",
)

/**
 * The search start screen: today's recent and popular search terms against a screen to
 * install from: the recent searches as chips, the popular apps with their install buttons and
 * the genres to browse.
 */
internal val searchStart = Experiment(
  key = "search_start",
  arms = listOf("terms", "apps"),
  control = "terms",
)

/**
 * A category's list: in today's fixed order (`fixed`), or under chips that sort it by Top, New
 * or A to Z (`chips`), on the category screen and beside the genres of the two columns.
 *
 * Declared above [declaredExperiments]: a file's values are set in the order they are written.
 */
internal val categorySort = Experiment(
  key = "category_sort",
  arms = listOf("fixed", "chips"),
  control = "fixed",
)

/**
 * The genres of the home: today's row per genre against one module where the first genre row
 * was, a chip per genre and three apps of the chosen one.
 *
 * Declared above [declaredExperiments]: a file's values are set in the order they are written.
 */
internal val homeGenres = Experiment(
  key = "home_genres",
  arms = listOf("rows", "selector"),
  control = "rows",
)

/**
 * The screen shown while a search is typed: today's suggested and popular search terms
 * against the same with, above them, the first apps the search finds for what is typed, to
 * install from where they are.
 */
internal val searchTyping = Experiment(
  key = "search_typing",
  arms = listOf("terms", "apps"),
  control = "terms",
)

/**
 * The line under the name of an ordinary search result: today's rating (rating), or what is
 * known of the result in one line, its rating, size, bonus and, on Aptoide, whether it is
 * trusted (facts).
 */
internal val searchRows = Experiment(
  key = "search_rows",
  arms = listOf("rating", "facts"),
  control = "rating",
)

/**
 * The Just Arrived row of the home: today's items against ones labelled with how many days ago
 * the app arrived and with its rating, size and developer under the name.
 *
 * Declared above [declaredExperiments]: a file's values are set in the order they are written.
 */
internal val homeJustArrived = Experiment(
  key = "home_just_arrived",
  arms = listOf("plain", "dated"),
  control = "plain",
)

/**
 * The screen of a search that found nothing: today's message over a sideways row of Trending
 * apps against the message in a block, then the same Trending apps as lines to install from.
 */
internal val searchEmpty = Experiment(
  key = "search_empty",
  arms = listOf("message", "apps"),
  control = "message",
)

/**
 * The themed rows of the home: today's sideways row against lines of four apps, each with its
 * name and an install button.
 *
 * Declared above [declaredExperiments]: a file's values are set in the order they are written.
 */
internal val homeCollections = Experiment(
  key = "home_collections",
  arms = listOf("row", "grid"),
  control = "row",
)

/**
 * The Editorial row of the home: today's sideways cards against one card as wide as the
 * screen, with the app its article is about and that app's Install button under it.
 *
 * Declared above [declaredExperiments]: a file's values are set in the order they are written.
 */
internal val homeEditorial = Experiment(
  key = "home_editorial",
  arms = listOf("cards", "app_card"),
  control = "cards",
)

/**
 * The My Games row of the home: today's tall block against a thin strip of small icons.
 *
 * Declared above [declaredExperiments]: a file's values are set in the order they are written.
 */
internal val homeMyGames = Experiment(
  key = "home_my_games",
  arms = listOf("tall", "strip"),
  control = "tall",
)

/**
 * The results of a search for a genre ("racing", "racing games", "chess"): today's list against
 * the same with, first, a line that opens that genre.
 */
internal val searchCategory = Experiment(
  key = "search_category",
  arms = listOf("none", "shortcut"),
  control = "none",
)

/**
 * The chart rows of the home (trending, top apps, top games): today's row of icons against
 * ranked columns of three, each app with its place in the chart and an Install button.
 *
 * Declared above [declaredExperiments]: a file's values are set in the order they are written.
 */
internal val homeTrending = Experiment(
  key = "home_trending",
  arms = listOf("row", "ranked"),
  control = "row",
)

/**
 * The rows of the home with a last day in the config: today's rows against ones that say
 * under their title when they end and are not drawn after their last day.
 *
 * Declared above [declaredExperiments]: a file's values are set in the order they are written.
 */
internal val homeSeasonal = Experiment(
  key = "home_seasonal",
  arms = listOf("plain", "dated"),
  control = "plain",
)

/**
 * What a guest reads in Play & Earn (AND-1035): today's "Earn" and sign-in titles (`units`),
 * against the same naming an amount of money (`money`). A signed-in user is never in its slots.
 * Its arm is a user property as well, see [tellArm].
 *
 * Declared above [declaredExperiments]: a file's values are set in the order they are written.
 */
internal val paeMoneyFirst = Experiment(
  key = "pae_money_first",
  arms = listOf("units", PAE_MONEY_ARM),
  control = "units",
)

/** The arm of [paeMoneyFirst] that names the amount. */
internal const val PAE_MONEY_ARM = "money"

/**
 * What a guest sees on the Play & Earn sign-in screens (AND-1039): today's screen (`plain`),
 * against one that shows the way to a reward: the welcome bonus and the three steps of the
 * Rewards screen (`steps`). It is the outer slot of those screens and [paeMoneyFirst], which
 * keeps the titles, the inner one. Its arm is a user property as well, see [tellArm].
 *
 * Declared above [declaredExperiments]: a file's values are set in the order they are written.
 */
internal val paeSignInInfo = Experiment(
  key = "pae_sign_in_info",
  arms = listOf("plain", PAE_SIGN_IN_STEPS_ARM),
  control = "plain",
)

/** The arm of [paeSignInInfo] that shows the steps to a reward. */
internal const val PAE_SIGN_IN_STEPS_ARM = "steps"

/**
 * The ad of a search for a competitor of a promoted game, and of that competitor's page:
 * today's ad (`ad`), against a card with the game under a sentence that names the competitor
 * (`card`). Only a screen that a live-ops rule applies to is in it: on any other, both arms
 * would show the same.
 *
 * One experiment for both screens and with a short name: the results already report three
 * tests, and what is installed from a page opened there has to name them all in the 100
 * characters Firebase keeps.
 *
 * Declared above [declaredExperiments]: a file's values are set in the order they are written.
 */
internal val competitiveAd = Experiment(
  key = "comp_ad",
  arms = listOf("ad", COMPETITIVE_CARD_ARM),
  control = "ad",
)

/**
 * The experiments this build can run. One is added here by the change that builds its arms,
 * and removed by the release that makes the winner the only screen.
 */
internal val declaredExperiments: List<Experiment> = listOf(
  homeSuggested,
  searchTop,
  browseCategories,
  topCharts,
  homeEditorsChoice,
  searchStart,
  categorySort,
  homeGenres,
  searchTyping,
  searchRows,
  homeJustArrived,
  searchEmpty,
  homeCollections,
  homeEditorial,
  homeMyGames,
  searchCategory,
  homeTrending,
  homeSeasonal,
  paeMoneyFirst,
  paeSignInInfo,
  competitiveAd,
)

/**
 * The arms a build was told to show: null when it was told nothing, else an arm per
 * experiment named, as `key:arm,key:arm`. A name that is no declared experiment or none of
 * its arms fails, so that a typo does not pass as the control.
 */
internal fun forcedExperiments(
  told: String,
  declared: List<Experiment>,
): Map<Experiment, String>? {
  val names = told.split(',').map { it.trim() }.filter { it.isNotEmpty() }
  if (names.isEmpty()) return null
  val known = declared.associateBy { it.key }
  val forced = names.map { name ->
    val parts = name.split(TAG_SEPARATOR)
    require(parts.size == 2) { "'$name' does not read as key${TAG_SEPARATOR}arm" }
    val (key, arm) = parts
    val experiment = requireNotNull(known[key]) {
      "No experiment is called '$key': there are ${known.keys}"
    }
    require(arm in experiment.arms) {
      "'$key' has no arm called '$arm': there are ${experiment.arms}"
    }
    experiment to arm
  }
  require(forced.map { it.first }.distinct().size == forced.size) {
    "An experiment is told two arms: $told"
  }
  return forced.toMap()
}

/**
 * This list of reported arms with [tag] in it. A screen inside two tests reports both, the
 * outer first, as `key:arm,key:arm`.
 */
internal fun String?.withExperimentTag(tag: String): String {
  val tags = this?.split(TAGS_SEPARATOR).orEmpty().filter { it.isNotEmpty() }
  return (tags + tag).distinct().joinToString(TAGS_SEPARATOR)
}

/**
 * Of this list of reported arms, the ones the app could have written: an experiment
 * [declared] by this build with one of its arms. Null when there is none. A route can come
 * from outside the app, and what it claims is not reported as the result of a test.
 */
internal fun String.knownExperimentTags(
  declared: List<Experiment> = declaredExperiments,
): String? {
  val known = declared.flatMap { experiment -> experiment.arms.map(experiment::tag) }
  return split(TAGS_SEPARATOR).filter { it in known }.distinct()
    .joinToString(TAGS_SEPARATOR).takeIf { it.isNotEmpty() }
}

private const val CONFIG_PREFIX = "exp_"
private const val TAG_SEPARATOR = ":"
private const val TAGS_SEPARATOR = ","
