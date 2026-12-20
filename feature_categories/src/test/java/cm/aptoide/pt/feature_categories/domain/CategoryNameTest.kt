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
    m Given "a bare slug, a half of the catalog, alone and with nothing after its slash, " +
      "a v7 name, one with another slash and one in capitals"
    val names = listOf(
      "action", "games", "applications", "games/", "applications/", "Game Action", "a/b",
      "Games/Sports",
    )

    m When "their slugs are asked"
    val slugs = names.map(::categorySlug)

    m Then "each is the name as it is"
    assertEquals(names, slugs)
  }

  @Test
  fun `The slug of a category called as a half is that slug`() = scenario {
    m Given "categories of each half whose slug is the name of a half"
    m When "their slugs are asked"
    val slugs = listOf("games/games", "applications/games", "games/applications")
      .map(::categorySlug)

    m Then "each is what follows its half"
    assertEquals(listOf("games", "games", "applications"), slugs)
  }

  @Test
  fun `A name that says no half is one of the half a build lists alone`() = scenario {
    m Given "a build that lists the games alone"
    m When "a bare slug, names that say their half and the halves themselves are asked for"
    val names = listOf("sports", "games/sports", "applications/sports", "games", "applications")
      .map { categoryUnder(parent = "games", name = it) }

    m Then "only the bare slug is put among the games"
    assertEquals(
      listOf("games/sports", "games/sports", "applications/sports", "games", "applications"),
      names,
    )
  }
}
