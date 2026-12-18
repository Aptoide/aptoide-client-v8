package com.aptoide.android.aptoidegames

import androidx.navigation.NavController
import cm.aptoide.pt.feature_apps.domain.AppSource
import cm.aptoide.pt.test.gherkin.scenario
import com.aptoide.android.aptoidegames.account.accountDeletionRoute
import com.aptoide.android.aptoidegames.account.accountEmailSignInRoute
import com.aptoide.android.aptoidegames.account.accountSignInRoute
import com.aptoide.android.aptoidegames.appview.buildAppViewRoute
import com.aptoide.android.aptoidegames.appview.buildReviewFormRoute
import com.aptoide.android.aptoidegames.gamesfeed.presentation.buildGamesFeedRoute
import com.aptoide.android.aptoidegames.play_and_earn.presentation.notifications.missionCompletedRoute
import com.aptoide.android.aptoidegames.settings.settingsRoute
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource

// The main activity is exported: whatever is installed on the phone can start it with a route
// in the extras. Only the app's own notifications are meant to, and they lead to two screens.
internal class LaunchRoutesTest {

  @Test
  fun `The games feed opens from a launch route`() = scenario {
    m Given "the routes the games feed notification carries, with a game first and without"
    val routes = listOf(buildGamesFeedRoute(), buildGamesFeedRoute("com.example.game"))

    m When "each is asked whether a launch may open it"
    val open = routes.filter(::isLaunchRoute)

    m Then "both may, and they are the routes of the games feed screen"
    assertEquals(listOf("gamesFeed", "gamesFeed?package_name=com.example.game"), open)
  }

  @Test
  fun `A game named with the signs of a route stays one parameter of the games feed`() = scenario {
    m Given "a package name, come from outside, that holds the signs a route is cut at"
    val packageName = "com.example&previousScreen=x/y?z#w"

    m When "the route of the games feed with that game first is built"
    val route = buildGamesFeedRoute(packageName)

    m Then "none of the signs is left in it, and a launch may open it"
    assertEquals(
      "gamesFeed?package_name=com.example%26previousScreen%3Dx%2Fy%3Fz%23w",
      route,
    )
    assertTrue(isLaunchRoute(route))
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

  @Test
  fun `A launch route to another screen is not followed`() = scenario {
    m Given "a route to the deletion screen, come with a launch"
    val followed = mutableListOf<String>()

    m When "it is to be followed"
    followLaunchRoute(accountDeletionRoute) { followed += it }

    m Then "nothing is opened"
    assertTrue(followed.isEmpty())
  }

  @Test
  fun `A launch route to the games feed is followed as it came`() = scenario {
    m Given "the route of the games feed with a game first, come with a launch"
    val route = buildGamesFeedRoute("com.example.game")
    val followed = mutableListOf<String>()

    m When "it is to be followed"
    followLaunchRoute(route) { followed += it }

    m Then "it is opened, once"
    assertEquals(listOf(route), followed)
  }

  @Test
  fun `A launch route cannot put what it opens in the arm of a test`() = scenario {
    m Given "a route of the games feed, come with a launch, that claims an arm of a test"
    val route = buildGamesFeedRoute("com.example.game") + "&abTest=home_suggested%3Acolumns"
    val followed = mutableListOf<String>()

    m When "it is to be followed"
    followLaunchRoute(route) { followed += it }

    m Then "it is opened without the arm"
    assertEquals(listOf(buildGamesFeedRoute("com.example.game")), followed)
  }

  @Test
  fun `A launch route that leads to no screen is passed over`() = scenario {
    m Given "a route of the app view shape that the graph does not know"
    var asked = 0

    m When "following it fails as Navigation fails for a place it cannot find"
    followLaunchRoute("app") {
      asked++
      throw IllegalArgumentException("Navigation destination that matches route app not found")
    }

    m Then "it was tried and the failure went no further"
    assertEquals(1, asked)
  }

  @Test
  fun `A link from outside that leads to no screen is passed over`() = scenario {
    m Given "a link that came with a launch"
    var asked = 0

    m When "following it fails as Navigation fails for a place it cannot find"
    fromOutside {
      asked++
      throw IllegalArgumentException("Navigation destination that matches request not found")
    }

    m Then "it was tried and the failure went no further"
    assertEquals(1, asked)
  }

  @Test
  fun `A failure that is not about where a link leads is not hidden`() = scenario {
    m Given "a navigation that fails for a reason of the app's own"

    m When "a link from outside is followed"
    val failure = assertThrows(IllegalStateException::class.java) {
      fromOutside { throw IllegalStateException("no graph") }
    }

    m Then "the failure is the one that happened"
    assertEquals("no graph", failure.message)
  }

  @Suppress("RestrictedApi")
  @Test
  fun `The extras Navigation would open any screen for are the ones taken off a launch`() =
    scenario {
      m Given "the extras by which Navigation is told a screen by its id"
      val ofNavigation = setOf(
        NavController.KEY_DEEP_LINK_IDS,
        NavController.KEY_DEEP_LINK_ARGS,
        NavController.KEY_DEEP_LINK_EXTRAS,
      )

      m When "the extras taken off every launch are read"
      val taken = navigationIdExtras.toSet()

      m Then "they are those: a new version of Navigation that names them otherwise shows here"
      assertEquals(ofNavigation, taken)
    }
}
