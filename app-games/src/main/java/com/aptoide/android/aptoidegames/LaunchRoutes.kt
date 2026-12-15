package com.aptoide.android.aptoidegames

import com.aptoide.android.aptoidegames.appview.appViewRoute
import com.aptoide.android.aptoidegames.gamesfeed.presentation.gamesFeedScreenRoute

// The main activity is exported, so whatever is installed on the phone can start it with a
// route in the extras. The app's own notifications are the only ones meant to, and they lead
// to these two screens: the games feed, and the game of a mission that was completed
private val launchScreens = setOf(gamesFeedScreenRoute, appViewRoute.screen())

/** Whether [route], come with the intent that started the app, is one it may open. */
fun isLaunchRoute(route: String): Boolean = route.screen() in launchScreens

// The whole name of the screen and not how it starts: "appReviews/…" is not "app/…"
private fun String.screen() = substringBefore("?").substringBefore("/")
