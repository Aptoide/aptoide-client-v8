package com.aptoide.android.aptoidegames.appview

import cm.aptoide.pt.feature_apps.domain.AppSource
import cm.aptoide.pt.test.gherkin.scenario
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

// What a card's route says on this distribution, left to itself
internal class AppViewRouteDirectTest {

  @Test
  fun `A direct build says the package of an app beside its id`() = scenario {
    m Given "a card of a v7 list, which knows the id and the package of its app"
    val source = AppSource.of(appId = 42, packageName = "com.example.game")

    m When "its appview route is built"
    val route = buildAppViewRoute(appSource = source)

    m Then "the route is this distribution's"
    assertEquals("app/app_id=42?is_gamified=false&app_package=com.example.game", route)
  }
}
