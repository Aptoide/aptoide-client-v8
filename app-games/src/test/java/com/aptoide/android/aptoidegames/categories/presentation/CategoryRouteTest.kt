package com.aptoide.android.aptoidegames.categories.presentation

import cm.aptoide.pt.test.gherkin.scenario
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

// The route a category is opened by, whatever the service calls it
internal class CategoryRouteTest {

  @Test
  fun `A title is carried whole, whatever characters it has`() = scenario {
    m Given "titles with characters a route gives a meaning to"
    val titles = listOf("Health & Fitness", "Audio/Video", "What's new?", "#1", "100%", "Café")

    m When "the route of each category is built"
    val routes = titles.map { buildCategoryDetailRoute(title = it, name = "a-slug") }

    m Then "each title is one segment of it, percent-encoded"
    assertEquals(
      listOf(
        "category/Health%20%26%20Fitness/a-slug",
        "category/Audio%2FVideo/a-slug",
        "category/What%27s%20new%3F/a-slug",
        "category/%231/a-slug",
        "category/100%25/a-slug",
        "category/Caf%C3%A9/a-slug",
      ),
      routes,
    )
  }

  @Test
  fun `A plain title and its slug travel as they always did`() = scenario {
    m Given "a title of letters and a slug of letters and hyphens"

    m When "the route is built"
    val route = buildCategoryDetailRoute(title = "Communication", name = "role-playing")

    m Then "it holds both as they are"
    assertEquals("category/Communication/role-playing", route)
  }

  @Test
  fun `A name that is no plain slug cannot add segments to the route`() = scenario {
    m Given "a category name with a slash and a question mark, as v7 could send"

    m When "the route is built"
    val route = buildCategoryDetailRoute(title = "Games", name = "a/b?c")

    m Then "the name is still its last segment"
    assertEquals("category/Games/a%2Fb%3Fc", route)
  }
}
