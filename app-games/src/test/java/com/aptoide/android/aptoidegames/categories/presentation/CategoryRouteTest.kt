package com.aptoide.android.aptoidegames.categories.presentation

import cm.aptoide.pt.test.gherkin.scenario
import com.aptoide.android.aptoidegames.analytics.dto.BundleMeta
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import java.net.URLDecoder

// The route a category is opened by, whatever the service calls it. What is read back here is
// decoded by the JDK; that the navigation reads the same is seen on a device.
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

  @Test
  fun `A category named with its half travels whole and is read back as it was`() = scenario {
    m Given "the games' sports, named by its half and its slug"

    m When "its route is built and its name read back, as the navigation decodes it"
    val route = buildCategoryDetailRoute(title = "Sports", name = "games/sports")
    val read = route.removePrefix("category/Sports/").let { URLDecoder.decode(it, "UTF-8") }

    m Then "the name is the route's last segment, and the same name once read"
    assertEquals("category/Sports/games%2Fsports", route)
    assertEquals("games/sports", read)
  }

  @Test
  fun `A route built before the half joined the name still names the category`() = scenario {
    m Given "a route kept from before, with the slug alone"
    val route = "category/Sports/sports"

    m When "the name is read back"
    val read = URLDecoder.decode(route.substringAfterLast('/'), "UTF-8")

    m Then "it is the slug, which the category is then asked for by"
    assertEquals(buildCategoryDetailRoute(title = "Sports", name = "sports"), route)
    assertEquals("sports", read)
  }

  @Test
  fun `A download from a category's list is placed by the category's slug`() = scenario {
    m Given "the placement a category screen was opened with"
    val opened = BundleMeta(tag = "categories", bundleSource = "manual")

    m When "the list is one of the new services' sports, of the games or of the applications"
    val placements = listOf("games/sports", "applications/sports", "sports")
      .map { opened.ofCategory(it) }

    m Then "each download is placed under the slug, with the source it had"
    assertEquals(List(3) { BundleMeta(tag = "sports", bundleSource = "manual") }, placements)
    m And "a screen opened with no placement gives none"
    assertEquals(null, (null as BundleMeta?).ofCategory("games/sports"))
  }
}
