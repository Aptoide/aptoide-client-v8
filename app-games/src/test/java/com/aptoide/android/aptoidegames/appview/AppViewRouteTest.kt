package com.aptoide.android.aptoidegames.appview

import cm.aptoide.pt.feature_apps.domain.AppSource
import cm.aptoide.pt.test.gherkin.scenario
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

// AND-914: the appview route's query must start with a parameter, never with "?&": Navigation
// then leaves the first parameter unparsed (is_gamified read as false, the store appended, 404 for
// a game outside the brand store).
internal class AppViewRouteTest {

  @Test
  fun `A gamified package route carries is_gamified as its first query parameter`() = scenario {
    m Given "a Play & Earn game known by package name"
    val source = AppSource.of(appId = null, packageName = "com.example.game")

    m When "its gamified appview route is built"
    val route = buildAppViewRoute(appSource = source, isGamified = true)

    m Then "the query starts right after the ? with the parameter"
    assertEquals("app/package_name=com.example.game?is_gamified=true", route)
  }

  @Test
  fun `A route with UTMs keeps them in order with no empty query token`() = scenario {
    m Given "an app known by id and a campaign"
    val source = AppSource.of(appId = 42, packageName = "com.example.game")

    m When "its appview route is built with UTMs and gamified"
    val route = buildAppViewRoute(
      appSource = source,
      utmCampaign = "c",
      utmMedium = "m",
      utmContent = "x",
      utmSource = "s",
      isGamified = true,
      opensByPackage = true,
    )

    m Then "every parameter follows the previous one with a single separator"
    assertEquals(
      "app/app_id=42?utm_campaign=c&utm_medium=m&utm_content=x&utm_source=s&is_gamified=true" +
        "&app_package=com.example.game",
      route,
    )
    assertFalse(route.contains("?&") || route.contains("&&"))
  }

  @Test
  fun `A plain route has no query at all`() = scenario {
    m Given "an app known by id and nothing else"
    val source = AppSource.of(appId = 42, packageName = null)

    m When "its appview route is built"
    val route = buildAppViewRoute(appSource = source)

    m Then "it is the path alone, with is_gamified=false as the only parameter"
    assertEquals("app/app_id=42?is_gamified=false", route)
  }

  // APT-274: the new services know an app by its package and not by its v7 id, so a route
  // built from a v7 card says both, and the screen picks the one its backend understands.
  @Test
  fun `An app known by id and package says its package too`() = scenario {
    m Given "a card of a v7 list, which knows the id and the package of its app"
    val source = AppSource.of(appId = 42, packageName = "com.example.game")

    m When "its appview route is built on a build that opens apps by package"
    val route = buildAppViewRoute(appSource = source, opensByPackage = true)

    m Then "the id stays the source and the package follows the other parameters"
    assertEquals("app/app_id=42?is_gamified=false&app_package=com.example.game", route)
  }

  @Test
  fun `A build that does not open by package says the id alone`() = scenario {
    m Given "a card of a v7 list, which knows the id and the package of its app"
    val source = AppSource.of(appId = 42, packageName = "com.example.game")

    m When "its appview route is built on a build that opens apps by id, as the Play build"
    val route = buildAppViewRoute(appSource = source, opensByPackage = false)

    m Then "the route is the one it always was"
    assertEquals("app/app_id=42?is_gamified=false", route)
  }

  @Test
  fun `An app known by package alone says it once`() = scenario {
    m Given "an app of the new services, which has no v7 id"
    val source = AppSource.of(appId = 0, packageName = "com.example.game")

    m When "its appview route is built"
    val route = buildAppViewRoute(appSource = source)

    m Then "the package is the source and is not repeated"
    assertEquals("app/package_name=com.example.game?is_gamified=false", route)
  }

  @Test
  fun `A link kept outside the app is the one it always was`() = scenario {
    m Given "an app a notification will open, known by id and package"
    val source = AppSource.of(appId = 42, packageName = "com.example.game")

    m When "its deep link is built"
    val link = buildAppViewDeepLinkUri(source)

    // The pattern links are matched against names no such parameter: what is stored in a
    // notification stays what every version of the app can open
    m Then "it names the id alone"
    assertTrue(link.endsWith("app/app_id=42?is_gamified=false"))
  }
}
