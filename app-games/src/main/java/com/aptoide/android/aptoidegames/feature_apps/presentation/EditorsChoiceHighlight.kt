package com.aptoide.android.aptoidegames.feature_apps.presentation

import cm.aptoide.pt.feature_apps.data.App
import com.aptoide.android.aptoidegames.appview.showsRating
import com.aptoide.android.aptoidegames.appview.showsSize
import com.aptoide.android.aptoidegames.home.EDITORS_CHOICE_ROW
import com.aptoide.android.aptoidegames.home.homeRowName

// The rules of the highlight arm of the home_editors_choice test (APT-323): which pick is
// shown, when it changes by itself, and what is said under its name. No Compose here.

/** The arm of home_editors_choice that draws one highlighted pick with a strip of icons. */
internal const val EDITORS_CHOICE_HIGHLIGHT_ARM = "highlight"

/**
 * Whether the row tagged [tag] is the Editor's Choice row, the one the test is on: the row
 * named `editors-choice`, on a home of v7 or of the new services, in whichever layout a
 * store's home gives it.
 */
internal fun isEditorsChoiceRow(tag: String): Boolean = homeRowName(tag) == EDITORS_CHOICE_ROW

/** How long a pick stays highlighted before the next one takes its place by itself. */
internal const val EDITORS_CHOICE_ROTATION_MILLIS = 8_000L

/** Whether [arm] draws the highlight. Any other name, an unknown one included, is control. */
internal fun drawsEditorsChoiceHighlight(arm: String): Boolean =
  arm == EDITORS_CHOICE_HIGHLIGHT_ARM

/**
 * The pick to show of [count], given the one [saved] from before: the first when the saved
 * one is no longer in the list (the list came back shorter).
 */
internal fun shownEditorsChoicePick(saved: Int, count: Int): Int =
  if (saved in 0 until count) saved else 0

/**
 * The pick that follows [shown] when the highlight advances by itself: the next one, the first
 * after the last. A [stopped] highlight and a single pick stay where they are.
 */
internal fun nextEditorsChoicePick(shown: Int, count: Int, stopped: Boolean): Int {
  val current = shownEditorsChoicePick(saved = shown, count = count)
  return if (stopped || count <= 1) current else (current + 1) % count
}

/** Whether the strip of icons is drawn: only when there is more than one pick to choose. */
internal fun showsEditorsChoiceStrip(count: Int): Boolean = count > 1

/** A fact said under the name of the highlighted pick, in the order the line says them. */
internal sealed interface EditorsChoiceFact {
  /** The average rating, out of five; 0 when it has none yet. */
  data class Rating(val average: Double) : EditorsChoiceFact

  /** The size of what is downloaded, in bytes. */
  data class Size(val bytes: Long) : EditorsChoiceFact

  /** The game gives the AppCoins bonus on purchases. */
  data object Bonus : EditorsChoiceFact
}

/**
 * What the facts line says of [app]: its rating, its size and the bonus, only those it has,
 * in that order. An app that has none of them gets an empty line.
 */
internal fun editorsChoiceFacts(app: App): List<EditorsChoiceFact> = listOfNotNull(
  EditorsChoiceFact.Rating(app.pRating.avgRating).takeIf { app.showsRating },
  EditorsChoiceFact.Size(app.appSize).takeIf { app.showsSize },
  EditorsChoiceFact.Bonus.takeIf { app.isAppCoins },
)
