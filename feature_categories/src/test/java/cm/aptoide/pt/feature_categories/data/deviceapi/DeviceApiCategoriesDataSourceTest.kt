package cm.aptoide.pt.feature_categories.data.deviceapi

import cm.aptoide.pt.device_api.catalog.CatalogVariant
import cm.aptoide.pt.device_api.error.DeviceApiException
import cm.aptoide.pt.device_api.generated.api.CategoriesApi
import cm.aptoide.pt.device_api.generated.model.CategoriesResponse
import cm.aptoide.pt.device_api.generated.model.CategoryResponse
import cm.aptoide.pt.test.gherkin.coScenario
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import retrofit2.HttpException
import retrofit2.Response

// The device API answers with every category of the catalog at once, apps and games alike. A
// category is browsed by its half of the catalog and its slug, `games/sports`, so that is what
// has to end up as the category's name: one slug can be listed under both halves.
@ExperimentalCoroutinesApi
internal class DeviceApiCategoriesDataSourceTest {

  private val all = listOf(
    CategoryResponse(slug = "business", title = "Business", parent = "apps", appCount = 9),
    CategoryResponse(slug = "game_action", title = "Action", parent = "games", appCount = 5),
    CategoryResponse(slug = "game_puzzle", title = "Puzzle", parent = "games", appCount = 3),
  )

  // The same slug under the two halves of a catalog, as the service lists sports
  private val sportsTwice = listOf(
    CategoryResponse(slug = "sports", title = "Sports", parent = "applications", appCount = 30),
    CategoryResponse(slug = "sports", title = "Sports games", parent = "games", appCount = 12),
    CategoryResponse(slug = "action", title = "Action", parent = "games", appCount = 5),
  )

  @Test
  fun `Only the categories of the asked parent are returned`() = coScenario { scope ->
    m Given "a catalog with app and game categories"
    val dataSource = dataSource(FakeCategoriesService(all), scope)

    m When "the game categories are read"
    val categories = dataSource.categories(parent = "games")

    m Then "only those come back, in the order the service sent them"
    assertEquals(listOf("games/game_action", "games/game_puzzle"), categories.map { it.name })
  }

  @Test
  fun `Every category comes back when no parent is asked for`() = coScenario { scope ->
    m Given "a catalog with app and game categories"
    val dataSource = dataSource(FakeCategoriesService(all), scope)

    m When "all the categories are read"
    val categories = dataSource.allCategories()

    m Then "apps and games come back alike, in the order the service sent them"
    assertEquals(
      listOf("business", "games/game_action", "games/game_puzzle"),
      categories.map { it.name },
    )
    assertEquals(listOf("Business", "Action", "Puzzle"), categories.map { it.title })
  }

  @Test
  fun `Reading every category drops none for the apps it counts`() = coScenario { scope ->
    // What a catalog offers is the service's to say: a build that shows all of it shows it
    // as listed
    m Given "a catalog where one category counts no apps"
    val service = FakeCategoriesService(
      listOf(
        CategoryResponse(slug = "game_card", title = "Card", parent = "games", appCount = 0),
        CategoryResponse(slug = "tools", title = "Tools", parent = "apps", appCount = 7),
      )
    )
    val dataSource = dataSource(service, scope)

    m When "all the categories are read"
    val categories = dataSource.allCategories()

    m Then "both come back"
    assertEquals(listOf("games/game_card", "tools"), categories.map { it.name })
  }

  @Test
  fun `Reading every category still leaves out what could not be browsed`() =
    coScenario { scope ->
      m Given "a catalog with a category without a slug, an odd slug and one listed twice"
      val service = FakeCategoriesService(
        listOf(
          CategoryResponse(slug = null, title = "Nameless", parent = "apps", appCount = 4),
          CategoryResponse(slug = "a/b=1", title = "Odd", parent = "apps", appCount = 4),
          CategoryResponse(slug = "tools", title = "Tools", parent = "apps", appCount = 4),
          CategoryResponse(slug = "tools", title = "Tools", parent = "apps", appCount = 4),
        )
      )
      val dataSource = dataSource(service, scope)

      m When "all the categories are read"
      val categories = dataSource.allCategories()

      m Then "only the one that can be browsed comes back, once"
      assertEquals(listOf("tools"), categories.map { it.name })
    }

  @Test
  fun `A category is named by its half and slug and titled as the service says`() =
    coScenario { scope ->
      m Given "a catalog with the action category"
      val dataSource = dataSource(FakeCategoriesService(all), scope)

      m When "the game categories are read"
      val action = dataSource.categories(parent = "games").first()

      m Then "half and slug are the name it is browsed by, and the title is what is shown"
      assertEquals("games/game_action", action.name)
      assertEquals("Action", action.title)
    }

  @Test
  fun `Categories get distinct ids`() = coScenario { scope ->
    m Given "a catalog with two game categories"
    val dataSource = dataSource(FakeCategoriesService(all), scope)

    m When "the game categories are read"
    val ids = dataSource.categories(parent = "games").map { it.id }

    m Then "their ids differ, as lists key on them"
    assertNotEquals(ids[0], ids[1])
  }

  @Test
  fun `A category known to be empty is left out`() = coScenario { scope ->
    m Given "a catalog where one game category has no apps and another does not say"
    val service = FakeCategoriesService(
      listOf(
        CategoryResponse(slug = "game_card", title = "Card", parent = "games", appCount = 0),
        CategoryResponse(slug = "game_word", title = "Word", parent = "games", appCount = null),
      )
    )
    val dataSource = dataSource(service, scope)

    m When "the game categories are read"
    val categories = dataSource.categories(parent = "games")

    m Then "the empty one is left out and the unknown one is kept"
    assertEquals(listOf("games/game_word"), categories.map { it.name })
  }

  @Test
  fun `A category without a slug is left out`() = coScenario { scope ->
    m Given "a catalog where one game category has no slug"
    val service = FakeCategoriesService(
      listOf(CategoryResponse(slug = null, title = "Nameless", parent = "games", appCount = 4))
    )
    val dataSource = dataSource(service, scope)

    m When "the game categories are read"
    val categories = dataSource.categories(parent = "games")

    m Then "it is left out, as it could not be browsed"
    assertEquals(emptyList<String>(), categories.map { it.name })
  }

  @Test
  fun `A slug that is not a plain identifier is left out`() = coScenario { scope ->
    m Given "a catalog where one game category's slug could not be used as an identifier"
    val service = FakeCategoriesService(
      listOf(
        CategoryResponse(slug = "game/action=1", title = "Odd", parent = "games", appCount = 4),
        CategoryResponse(slug = "game_word", title = "Word", parent = "games", appCount = 4),
      )
    )
    val dataSource = dataSource(service, scope)

    m When "the game categories are read"
    val categories = dataSource.categories(parent = "games")

    m Then "only the plain one comes back, as slugs become urls and tags"
    assertEquals(listOf("games/game_word"), categories.map { it.name })
  }

  @Test
  fun `A slug listed twice comes back once`() = coScenario { scope ->
    m Given "a catalog listing the same game category twice"
    val service = FakeCategoriesService(
      listOf(
        CategoryResponse(slug = "game_word", title = "Word", parent = "games", appCount = 4),
        CategoryResponse(slug = "game_word", title = "Word", parent = "games", appCount = 4),
      )
    )
    val dataSource = dataSource(service, scope)

    m When "the game categories are read"
    val categories = dataSource.categories(parent = "games")

    m Then "it comes back once, as rows key on it"
    assertEquals(listOf("games/game_word"), categories.map { it.name })
  }

  @Test
  fun `A slug listed under both halves of the catalog is two categories`() =
    coScenario { scope ->
      // As the catalogue lists sports: a bare slug asks the service for one of them only
      m Given "a catalog listing sports under the applications and under the games"
      val dataSource = dataSource(FakeCategoriesService(sportsTwice), scope)

      m When "all the categories are read"
      val categories = dataSource.allCategories()

      m Then "both come back, each named by its half and its slug"
      assertEquals(
        listOf("applications/sports", "games/sports", "games/action"),
        categories.map { it.name },
      )
      m And "each keeps its own title, parent and count"
      assertEquals(listOf("Sports", "Sports games", "Action"), categories.map { it.title })
      assertEquals(listOf("applications", "games", "games"), categories.map { it.parent })
      assertEquals(listOf(30, 12, 5), categories.map { it.appCount })
      m And "their ids differ, as lists key on them"
      assertEquals(3, categories.map { it.id }.distinct().size)
    }

  @Test
  fun `The categories of one half hold that half's slug alone`() = coScenario { scope ->
    m Given "a catalog listing sports under the applications and under the games"
    val dataSource = dataSource(FakeCategoriesService(sportsTwice), scope)

    m When "the game categories are read"
    val categories = dataSource.categories(parent = "games")

    m Then "only the games' sports comes back, with the other game categories"
    assertEquals(listOf("games/sports", "games/action"), categories.map { it.name })
  }

  @Test
  fun `A category without a title is titled by its slug`() = coScenario { scope ->
    m Given "a catalog where one game category has a blank title"
    val service = FakeCategoriesService(
      listOf(CategoryResponse(slug = "game_word", title = " ", parent = "games", appCount = 4))
    )
    val dataSource = dataSource(service, scope)

    m When "the game categories are read"
    val category = dataSource.categories(parent = "games").single()

    m Then "the slug stands in for the title"
    assertEquals("game_word", category.title)
  }

  @Test
  fun `A category keeps its parent and the apps it counts`() = coScenario { scope ->
    m Given "a catalog with an app and a game category"
    val dataSource = dataSource(FakeCategoriesService(all), scope)

    m When "all the categories are read"
    val categories = dataSource.allCategories()

    m Then "each says which half of the catalog it is in and how many apps it lists"
    assertEquals(listOf("apps", "games", "games"), categories.map { it.parent })
    assertEquals(listOf(9, 5, 3), categories.map { it.appCount })
  }

  @Test
  fun `A category that does not count its apps stays unknown`() = coScenario { scope ->
    m Given "a catalog where a category does not say how many apps it lists"
    val service = FakeCategoriesService(
      listOf(CategoryResponse(slug = "game_word", title = "Word", parent = null, appCount = null))
    )
    val dataSource = dataSource(service, scope)

    m When "all the categories are read"
    val category = dataSource.allCategories().single()

    m Then "count and parent are unknown, not a zero a screen would print"
    assertNull(category.appCount)
    assertNull(category.parent)
  }

  @Test
  fun `A parent that is no plain name reads as unknown`() = coScenario { scope ->
    m Given "a catalog whose categories name parents that could not be browsed by"
    val service = FakeCategoriesService(
      listOf("", " ", "Games", "a/b").mapIndexed { index, parent ->
        CategoryResponse(slug = "game_$index", title = "Game", parent = parent, appCount = 1)
      }
    )
    val dataSource = dataSource(service, scope)

    m When "all the categories are read"
    val categories = dataSource.allCategories()

    m Then "each is kept, without a parent"
    assertEquals(listOf<String?>(null, null, null, null), categories.map { it.parent })
  }

  @Test
  fun `An answer without categories reads as none`() = coScenario { scope ->
    m Given "a service answering with no list at all"
    val dataSource = dataSource(FakeCategoriesService(categories = null), scope)

    m When "the game categories are read"
    val categories = dataSource.categories(parent = "games")

    m Then "there are none"
    assertEquals(emptyList<String>(), categories.map { it.name })
  }

  @Test
  fun `The categories are read within the catalog`() = coScenario { scope ->
    m Given "a data source for the google-certified catalog"
    val service = FakeCategoriesService(all)
    val dataSource = dataSource(service, scope)

    m When "the game categories are read"
    dataSource.categories(parent = "games")

    m Then "the catalog is sent"
    assertEquals(listOf("google-certified"), service.variants)
  }

  @Test
  fun `A service failure reaches the caller typed`() = coScenario { scope ->
    m Given "a service whose source is down"
    val failure = HttpException(
      Response.error<Any>(502, "{}".toResponseBody("application/problem+json".toMediaType()))
    )
    val dataSource = dataSource(FakeCategoriesService(all, failure), scope)

    m When "the game categories are read"
    val thrown = runCatching { dataSource.categories(parent = "games") }.exceptionOrNull()

    m Then "the failure says the source is down"
    assertInstanceOf(DeviceApiException.Upstream::class.java, thrown)
  }

  @Test
  fun `A category shows the icon the service says`() = coScenario { scope ->
    m Given "a catalog whose categories come with their icons"
    val service = FakeCategoriesService(
      listOf(
        CategoryResponse(
          slug = "action",
          title = "Action",
          parent = "games",
          iconUrl = "https://pool.img.aptoide.com/aptoide-games/action_icon.png",
        ),
        CategoryResponse(
          slug = "board",
          title = "Board",
          parent = "games",
          iconUrl = " https://pool.img.aptoide.com/aptoide-games/board_icon.png ",
        ),
      )
    )
    val dataSource = dataSource(service, scope)

    m When "all the categories are read"
    val categories = dataSource.allCategories()

    m Then "each keeps its own, without the spaces around it"
    assertEquals(
      listOf(
        "https://pool.img.aptoide.com/aptoide-games/action_icon.png",
        "https://pool.img.aptoide.com/aptoide-games/board_icon.png",
      ),
      categories.map { it.icon },
    )
  }

  @Test
  fun `A category without an icon, or with one that is no web address, has none`() =
    coScenario { scope ->
      // The tile then draws the app's own default. An image loader reads a file or another
      // app's content as readily as the web, so only a web address is handed to it
      m Given "categories with no icon, an empty one, a file and another app's content"
      val service = FakeCategoriesService(
        listOf(
          CategoryResponse(slug = "tools", title = "Tools", parent = "apps", iconUrl = null),
          CategoryResponse(slug = "music", title = "Music", parent = "apps", iconUrl = "  "),
          CategoryResponse(
            slug = "video",
            title = "Video",
            parent = "apps",
            iconUrl = "file:///data/data/cm.aptoide.pt/shared_prefs/a.xml",
          ),
          CategoryResponse(
            slug = "social",
            title = "Social",
            parent = "apps",
            iconUrl = "content://com.other.app/secret",
          ),
          CategoryResponse(
            slug = "news",
            title = "News",
            parent = "apps",
            iconUrl = "https://pool.img.aptoide.com/a b.png",
          ),
        )
      )
      val dataSource = dataSource(service, scope)

      m When "all the categories are read"
      val categories = dataSource.allCategories()

      m Then "all are listed and none has an icon"
      assertEquals(listOf("tools", "music", "video", "social", "news"), categories.map { it.name })
      assertEquals(List(5) { null }, categories.map { it.icon })
    }

  private fun dataSource(api: CategoriesApi, scope: TestScope) =
    DeviceApiCategoriesDataSource(
      api = api,
      variant = CatalogVariant.GoogleCertified,
      locale = { null },
      dispatcher = StandardTestDispatcher(scope.testScheduler),
    )
}

private class FakeCategoriesService(
  private val categories: List<CategoryResponse>?,
  private val failure: Throwable? = null,
) : CategoriesApi {

  val variants = mutableListOf<String?>()

  override suspend fun listCategories(
    locale: String?,
    variant: String?,
    refresh: Int?,
  ): CategoriesResponse {
    variants += variant
    failure?.let { throw it }
    return CategoriesResponse(categories)
  }
}
