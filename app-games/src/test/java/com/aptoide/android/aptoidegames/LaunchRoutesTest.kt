package com.aptoide.android.aptoidegames

import cm.aptoide.pt.feature_apps.domain.AppSource
import cm.aptoide.pt.test.gherkin.scenario
import com.aptoide.android.aptoidegames.account.accountDeletionRoute
import com.aptoide.android.aptoidegames.account.accountEmailSignInRoute
import com.aptoide.android.aptoidegames.account.accountSignInRoute
import com.aptoide.android.aptoidegames.appview.buildAppViewRoute
import com.aptoide.android.aptoidegames.appview.buildReviewFormRoute
import com.aptoide.android.aptoidegames.play_and_earn.presentation.notifications.missionCompletedRoute
import com.aptoide.android.aptoidegames.settings.settingsRoute
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource

// The main activity is exported: whatever is installed on the phone can start it with a route
// in the extras. Only the app's own notifications are meant to, and they lead to two screens.
internal class LaunchRoutesTest {

  @ParameterizedTest
  @ValueSource(strings = ["gamesFeed", "gamesFeed?package_name=com.example.game"])
  fun `The games feed opens from a launch route`(route: String) = scenario {
    m Given "the route the games feed notification carries, $route"

    m When "it is asked whether a launch may open it"
    val opens = isLaunchRoute(route)

    m Then "it may"
    assertTrue(opens)
  }

  @Test
  fun `The game of a completed mission opens from a launch route`() = scenario {
    m Given "the route the mission completed notification carries"
    val route = missionCompletedRoute("com.example.game")

    m When "it is asked whether a launch may open it"
    val opens = isLaunchRoute(route)

    m Then "it may"
    assertTrue(opens)
  }

  @Test
  fun `An app view opens from a launch route`() = scenario {
    m Given "the route of an app view, as the app builds it"
    val route = buildAppViewRoute(
      appSource = AppSource.of(appId = null, packageName = "com.example.game"),
      utmSource = "notification",
    )

    m When "it is asked whether a launch may open it"
    val opens = isLaunchRoute(route)

    m Then "it may"
    assertTrue(opens)
  }

  @Test
  fun `The account screens do not open from a launch route`() = scenario {
    m Given "the routes of the sign-in and deletion screens"
    val routes = listOf(accountSignInRoute, accountEmailSignInRoute, accountDeletionRoute)

    m When "each is asked whether a launch may open it"
    val open = routes.filter(::isLaunchRoute)

    m Then "none may"
    assertTrue(open.isEmpty())
  }

  @Test
  fun `The review form does not open from a launch route`() = scenario {
    m Given "the route of the review form of an app"
    val route = buildReviewFormRoute("com.example.game")

    m When "it is asked whether a launch may open it"
    val opens = isLaunchRoute(route)

    m Then "it may not"
    assertFalse(opens)
  }

  @ParameterizedTest
  @ValueSource(
    strings = [
      "appReviews/com.example.game",
      settingsRoute,
      "noSuchScreen",
      "",
      "?package_name=com.example.game",
      "/",
    ]
  )
  fun `Any other screen does not open from a launch route`(route: String) = scenario {
    m Given "a route to another screen, or to none: \"$route\""

    m When "it is asked whether a launch may open it"
    val opens = isLaunchRoute(route)

    m Then "it may not"
    assertFalse(opens)
  }

  @ParameterizedTest
  @ValueSource(
    strings = [
      "gamesFeedX",
      "gamesfeed",
      "apple/package_name=com.example.game",
      "App/package_name=com.example.game",
      "appview/package_name=com.example.game",
    ]
  )
  fun `A screen named almost like one of the two does not open`(route: String) = scenario {
    m Given "a route whose screen is not the games feed nor the app view: $route"

    m When "it is asked whether a launch may open it"
    val opens = isLaunchRoute(route)

    m Then "it may not"
    assertFalse(opens)
  }
}
