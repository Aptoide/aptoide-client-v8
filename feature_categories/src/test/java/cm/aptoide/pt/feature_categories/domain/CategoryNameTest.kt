package cm.aptoide.pt.feature_categories.domain

import cm.aptoide.pt.test.gherkin.scenario
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

// A category of the new services is named by the half of the catalog it is in and its slug,
// as the service is asked for it; reports keep naming it by its slug alone.
internal class CategoryNameTest {

  @Test
  fun `A category of a half of the catalog is named by both`() = scenario {
    m Given "the sports of the games and the sports of the applications"
    m When "their names are made"
    val games = newServicesCategoryName(slug = "sports", parent = "games")
    val applications = newServicesCategoryName(slug = "sports", parent = "applications")

    m Then "each says its half before its slug"
    assertEquals("games/sports", games)
    assertEquals("applications/sports", applications)
  }

  @Test
  fun `A category under no half of the catalog is named by its slug`() = scenario {
    m Given "categories with no parent, and with one that is no half of the catalog"
    m When "their names are made"
    val names = listOf(null, "apps", "store").map { newServicesCategoryName("tools", it) }

    m Then "each is its slug, as before"
    assertEquals(listOf("tools", "tools", "tools"), names)
  }

  @Test
  fun `The slug of a name with its half is the slug alone`() = scenario {
    m Given "the names of two categories of the new services"
    m When "their slugs are asked"
    val slugs = listOf("games/sports", "applications/sports").map(::categorySlug)

    m Then "both are the slug the service lists"
    assertEquals(listOf("sports", "sports"), slugs)
  }

  @Test
  fun `Any other name is its own slug`() = scenario {
    m Given "a bare slug, a half of the catalog, a v7 name and one with another slash"
    val names = listOf("action", "games", "applications", "Game Action", "a/b")

    m When "their slugs are asked"
    val slugs = names.map(::categorySlug)

    m Then "each is the name as it is"
    assertEquals(names, slugs)
  }
}
