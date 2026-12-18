package com.aptoide.android.aptoidegames

import android.content.Intent
import com.aptoide.android.aptoidegames.analytics.presentation.withoutExperiment
import com.aptoide.android.aptoidegames.appview.appViewRoute
import com.aptoide.android.aptoidegames.gamesfeed.presentation.gamesFeedScreenRoute
import timber.log.Timber

// The main activity is exported, so whatever is installed on the phone can start it with a
// route in the extras. The app's own notifications are the only ones meant to, and they lead
// to these two screens: the games feed, and the game of a mission that was completed
private val launchScreens = setOf(gamesFeedScreenRoute, appViewRoute.screen())

/** Whether [route], which came with the intent that started the app, is one it may open. */
internal fun isLaunchRoute(route: String): Boolean = route.screen() in launchScreens

// The whole name of the screen and not how it starts: "appReviews/…" is not "app/…"
private fun String.screen() = substringBefore("?").substringBefore("/")

/** Opens [route], which came with a launch, if it is to a screen a launch may open. */
internal inline fun followLaunchRoute(route: String, navigate: (String) -> Unit) {
  if (isLaunchRoute(route)) {
    // Without the arm of a test, if it names one: no notification of the app's does, and
    // what is installed from here was not reached through a tested screen
    fromOutside { navigate(route.withoutExperiment()) }
  } else {
    // Without the route: what it says is not ours
    Timber.w("A launch route to a screen that a launch may not open was not followed")
  }
}

/**
 * What comes with the intent that started the app is not ours: where it leads to no screen
 * of the app, it is passed over and the app stays where it was. Navigation says so with this
 * one exception; any other failure is the app's own and is not hidden.
 */
internal inline fun fromOutside(navigate: () -> Unit) {
  try {
    navigate()
  } catch (e: IllegalArgumentException) {
    Timber.w(e, "A launch route or link that leads to no screen was not followed")
  }
}

// Navigation opens the screen whose id these extras name, whatever the screen, for any intent
// it is given: the way its own notification links work. The app builds no such link
internal val navigationIdExtras = listOf(
  "android-support-nav:controller:deepLinkIds",
  "android-support-nav:controller:deepLinkArgs",
  "android-support-nav:controller:deepLinkExtras",
)

/** Takes off what would have Navigation open a screen by its id, before it sees the intent. */
internal fun Intent.withoutNavigationIds(): Intent = apply {
  navigationIdExtras.forEach(::removeExtra)
}
