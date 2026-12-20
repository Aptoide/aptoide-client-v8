package com.aptoide.android.aptoidegames.home

import cm.aptoide.pt.feature_home.domain.Bundle
import cm.aptoide.pt.feature_home.domain.WHOLE_HOME_TAG_PREFIX

/** What the tag of a row of a home of v7 starts with: `apps-group-<name>`. */
internal const val APPS_GROUP_PREFIX = "apps-group-"

/** The chart of what is trending, on both apps. */
internal const val TRENDING_ROW = "trending"

/** The chart of the top apps, on Aptoide. */
internal const val TOP_APPS_ROW = "top-apps"

/** The chart of the top games, on Aptoide. */
internal const val TOP_GAMES_ROW = "top-games"

/** The newest games, on Aptoide Games. */
internal const val JUST_ARRIVED_ROW = "just-arrived"

/** The editors' picks, on both apps. */
internal const val EDITORS_CHOICE_ROW = "editors-choice"

/** The games that give the AppCoins bonus, on Aptoide Games. */
internal const val FEATURED_APPCOINS_ROW = "featured-appcoins"

/** The controller of HMD phones, shown only on those. */
internal const val HMD_CONTROLLER_ROW = "hmd-controller"

/** The rows that are charts: drawn in a grid, ranked by the trending experiment. */
internal val CHART_ROWS = setOf(TRENDING_ROW, TOP_APPS_ROW, TOP_GAMES_ROW)

// What the tag of an offer to see all of a row ends with
private const val MORE_SUFFIX = "-more"

// What the new home names its row of ads
private const val AD_ROW_NAME = "rtb-promo"

// What the new home names a promo card, `card-<kind>-<place>`, and what could be read as one:
// a kind is one word, which may have underscores (`new_app`). A name of more words after
// `card-` is a row's (`card-and-board-games`)
private val CARD_NAME = Regex("card-[a-z0-9_]+(-[0-9]+)?")

// A name as both homes write one: lowercase letters and digits in words joined by hyphens.
// What the new home names by kind and place has an underscore in the kind
private val ROW_NAME = Regex("[a-z0-9]+(-[a-z0-9]+)*")

/**
 * The name of the row tagged [tag], whichever service its home came from: `<name>` for a row
 * of v7 (`apps-group-<name>`) and for one of the new services (`home-<name>`), as the curated
 * homes of the new services name their sections after the rows of v7.
 *
 * Null for what has no name: a tag of neither kind; an offer to see all of a row, which is
 * no row (see [seeAllRowName]); and on the new home a row named by its kind and place
 * (`home-app_collection-3`), a promo card (`home-card-news-1`), the row of ads
 * (`home-rtb-promo`), and the genres module, which the genres experiment puts in the list
 * with the tag [GENRES_TAG] and is no row named "genres".
 */
internal fun homeRowName(tag: String): String? {
  if (tag.endsWith(MORE_SUFFIX)) return null
  val name = when {
    tag.startsWith(APPS_GROUP_PREFIX) -> tag.removePrefix(APPS_GROUP_PREFIX)
    tag == GENRES_TAG -> return null
    tag.startsWith(WHOLE_HOME_TAG_PREFIX) -> tag.removePrefix(WHOLE_HOME_TAG_PREFIX)
      .takeUnless { it.matches(CARD_NAME) || it == AD_ROW_NAME || it.isATag() }

    else -> null
  }
  return name?.takeIf { it.matches(ROW_NAME) }
}

// A name is never itself a tag of either home
private fun String.isATag() =
  startsWith(APPS_GROUP_PREFIX) || startsWith(WHOLE_HOME_TAG_PREFIX)

/**
 * The name of the row an offer to see all of it, tagged [actionTag] (`<row tag>-more`), is
 * of: see [homeRowName]. A tag without the end is taken for the row's own.
 */
internal fun seeAllRowName(actionTag: String): String? =
  homeRowName(actionTag.removeSuffix(MORE_SUFFIX))

/** This row's name: see [homeRowName]. */
internal val Bundle.rowName: String? get() = homeRowName(tag)

/** Whether this is the row of the HMD controller. */
internal fun Bundle.isHmdControllerRow(): Boolean = rowName == HMD_CONTROLLER_ROW
