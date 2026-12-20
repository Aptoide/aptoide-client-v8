package com.aptoide.android.aptoidegames.newservices

import cm.aptoide.pt.device_api.catalog.CatalogVariant
import cm.aptoide.pt.device_api.error.DeviceApiException
import cm.aptoide.pt.device_api.generated.api.CategoriesApi
import cm.aptoide.pt.device_api.generated.model.CategoriesResponse
import cm.aptoide.pt.device_api.generated.model.CategoryResponse
import cm.aptoide.pt.feature_categories.data.CategoriesRepository
import cm.aptoide.pt.feature_categories.data.deviceapi.DeviceApiCategoriesDataSource
import cm.aptoide.pt.feature_categories.domain.AppCategory
import cm.aptoide.pt.feature_categories.domain.Category
import cm.aptoide.pt.feature_flags.domain.FeatureFlags
import cm.aptoide.pt.test.gherkin.coScenario
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import retrofit2.HttpException
import retrofit2.Response

// The categories of the direct builds. The list of them is the new services' while their
// switch and the app view's say so: all the service lists for Aptoide, the games half only
// for Aptoide Games, which is a games store. The categories installed apps belong to are a
// v7 notion and stay v7's.
@ExperimentalCoroutinesApi
internal class SwitchedCategoriesRepositoryTest {

  private val listed = listOf(
    CategoryResponse(slug = "communication", title = "Communication", parent = "applications"),
    CategoryResponse(slug = "tools", title = "Tools", parent = "applications"),
    CategoryResponse(slug = "action", title = "Action", parent = "games"),
  )

  @Test
  fun `The categories are the new services', all of them, as listed`() = coScenario { scope ->
    m Given "new services listing application and game categories"
    val world = World(scope, listed = listed)

    m When "the categories are read, by the url v7 would be asked with"
    val categories = world.repository.getCategoriesList(V7_URL)

    m Then "every one comes back, applications and games alike, in the service's order"
    assertEquals(
      listOf("applications/communication", "applications/tools", "games/action"),
      categories.map { it.name },
    )
    assertEquals(listOf("Communication", "Tools", "Action"), categories.map { it.title })
    m And "they were read within the catalog of the build"
    assertEquals(listOf<String?>(null), world.service.variants)
    m And "v7 is not asked"
    assertTrue(world.v7.calls.isEmpty())
  }

  @Test
  fun `A row of categories on the home reads what the categories screen reads`() =
    coScenario { scope ->
      // A tile opens the category screen by its slug wherever the tile is shown, and a slug
      // is only good for the backend that listed it: so every list of categories switches
      // with the category screen, the home's row included
      m Given "new services listing application and game categories"
      val world = World(scope, listed = listed)

      m When "the categories are read by the url of a home row and by the screen's"
      val row = world.repository.getCategoriesList("store/groups/get/widget_id=home-row")
      val screen = world.repository.getCategoriesList(V7_URL)

      m Then "both are the new services' list, and v7 is not asked for either"
      assertEquals(screen.map { it.name }, row.map { it.name })
      assertEquals(
        listOf("applications/communication", "applications/tools", "games/action"),
        row.map { it.name },
      )
      assertTrue(world.v7.calls.isEmpty())
    }

  @Test
  fun `Sent back to v7, the categories come from v7 by the url asked`() = coScenario { scope ->
    m Given "the categories sent back to v7"
    val world = World(scope, flags = mapOf("v1_categories" to false), listed = listed)

    m When "the categories are read"
    val categories = world.repository.getCategoriesList(V7_URL)

    m Then "v7 answers, with the url it was asked with"
    assertSame(world.v7.categories, categories)
    assertEquals(listOf("list:$V7_URL"), world.v7.calls)
    assertTrue(world.service.variants.isEmpty())
  }

  @Test
  fun `The categories read v7 while the app view does`() = coScenario { scope ->
    m Given "the app view sent back to v7 and the categories left on the new services"
    val world = World(scope, flags = mapOf("v1_appview" to false), listed = listed)

    m When "the categories are read"
    world.repository.getCategoriesList(V7_URL)

    m Then "v7 answers"
    assertEquals(listOf("list:$V7_URL"), world.v7.calls)
    assertTrue(world.service.variants.isEmpty())
  }

  @ParameterizedTest(name = "in the {0} catalog")
  @ValueSource(strings = ["aptoide-games", "google-certified"])
  fun `A games store lists the game categories only`(catalog: String) = coScenario { scope ->
    // Its catalog holds some applications, and the service lists their categories too.
    // Aptoide Games on Google Play has a repository of its own and the same rule
    m Given "the catalog of a games store, with everything on the new services"
    val variant = when (catalog) {
      "aptoide-games" -> CatalogVariant.AptoideGames
      else -> CatalogVariant.GoogleCertified
    }
    val world = World(
      scope,
      catalog = variant,
      listed = listed + CategoryResponse(slug = "misc", title = "Misc"),
    )

    m When "the categories are read"
    val categories = world.repository.getCategoriesList(V7_URL)

    m Then "the new services answer, asked within that catalog, with the games' half alone"
    assertEquals(listOf("games/action"), categories.map { it.name })
    assertEquals(listOf("Action"), categories.map { it.title })
    assertEquals(listOf<String?>(catalog), world.service.variants)
    m And "v7 is not asked"
    assertTrue(world.v7.calls.isEmpty())
  }

  @Test
  fun `Aptoide Games leaves out a game category known to hold no games`() =
    coScenario { scope ->
      m Given "the catalog of Aptoide Games, listing game categories with and without games"
      val world = World(
        scope,
        catalog = CatalogVariant.AptoideGames,
        listed = listOf(
          CategoryResponse(slug = "action", title = "Action", parent = "games", appCount = 12),
          CategoryResponse(slug = "trivia", title = "Trivia", parent = "games", appCount = 0),
          CategoryResponse(slug = "puzzle", title = "Puzzle", parent = "games"),
        ),
      )

      m When "the categories are read"
      val categories = world.repository.getCategoriesList(V7_URL)

      m Then "the empty one is gone, and one of unknown size stays, in the service's order"
      assertEquals(listOf("games/action", "games/puzzle"), categories.map { it.name })
    }

  @Test
  fun `On Aptoide Games the home's row of categories is the games' too`() = coScenario { scope ->
    m Given "the catalog curated for Aptoide Games, with everything on the new services"
    val world = World(scope, catalog = CatalogVariant.AptoideGames, listed = listed)

    m When "the categories are read by the url of a home row and by the screen's"
    val row = world.repository.getCategoriesList("store/groups/get/widget_id=home-row")
    val screen = world.repository.getCategoriesList(V7_URL)

    m Then "both list the game categories alone: no tile opens what the screen does not list"
    assertEquals(listOf("games/action"), row.map { it.name })
    assertEquals(screen.map { it.name }, row.map { it.name })
  }

  @Test
  fun `Aptoide lists a category known to hold no apps, as the service does`() =
    coScenario { scope ->
      m Given "the whole catalog, listing a category with no apps under each half"
      val world = World(
        scope,
        listed = listOf(
          CategoryResponse(slug = "tools", title = "Tools", parent = "applications", appCount = 0),
          CategoryResponse(slug = "trivia", title = "Trivia", parent = "games", appCount = 0),
        ),
      )

      m When "the categories are read"
      val categories = world.repository.getCategoriesList(V7_URL)

      m Then "both come back: what Aptoide lists is the service's to decide"
      assertEquals(listOf("applications/tools", "games/trivia"), categories.map { it.name })
    }

  @Test
  fun `Sent back to v7, the categories of Aptoide Games are v7's`() = coScenario { scope ->
    m Given "the catalog curated for Aptoide Games, with the categories sent back to v7"
    val world = World(
      scope,
      catalog = CatalogVariant.AptoideGames,
      flags = mapOf("v1_categories" to false),
      listed = listed,
    )

    m When "the categories are read"
    val categories = world.repository.getCategoriesList(V7_URL)

    m Then "v7 answers, by the url asked, and the new services are not asked"
    assertSame(world.v7.categories, categories)
    assertEquals(listOf("list:$V7_URL"), world.v7.calls)
    assertTrue(world.service.variants.isEmpty())
  }

  @Test
  fun `A catalog listing no category is an answer, not a reason to ask v7`() =
    coScenario { scope ->
      m Given "new services listing nothing"
      val world = World(scope, listed = emptyList())

      m When "the categories are read"
      val categories = world.repository.getCategoriesList(V7_URL)

      m Then "there are none, and v7 is not asked"
      assertTrue(categories.isEmpty())
      assertTrue(world.v7.calls.isEmpty())
    }

  @Test
  fun `A failure of the new services reaches the reader, and v7 is not tried`() =
    coScenario { scope ->
      m Given "new services whose source is down"
      val world = World(scope, failure = http(502))

      m When "the categories are read"
      val failure = runCatching { world.repository.getCategoriesList(V7_URL) }.exceptionOrNull()

      m Then "it fails as the service said, with v7 left alone"
      assertInstanceOf(DeviceApiException.Upstream::class.java, failure)
      assertTrue(world.v7.calls.isEmpty())
    }

  @Test
  fun `What only v7 knows stays v7's, exactly as asked`() = coScenario { scope ->
    m Given "everything on the new services"
    val world = World(scope, listed = listed)

    m When "the categories of every store and those of installed apps are read"
    val global = world.repository.getGlobalCategoriesList("store/groups/get/x")
    val ofApps = world.repository.getAppsCategories(listOf("a.game", "b.app"))

    m Then "v7 answers both"
    assertSame(world.v7.categories, global)
    assertSame(world.v7.appCategories, ofApps)
    assertEquals(listOf("global:store/groups/get/x", "apps:a.game,b.app"), world.v7.calls)
    m And "the new services are not asked"
    assertTrue(world.service.variants.isEmpty())
  }

  private fun http(status: Int) = HttpException(
    Response.error<Any>(status, "{}".toResponseBody("application/problem+json".toMediaType()))
  )

  /** A direct build with its catalog, its v7 and its config. */
  private class World(
    scope: TestScope,
    catalog: CatalogVariant = CatalogVariant.Whole,
    flags: Map<String, Boolean> = emptyMap(),
    listed: List<CategoryResponse> = emptyList(),
    failure: Throwable? = null,
  ) {
    val service = Service(listed, failure)
    val v7 = V7()
    val flagsRead = mutableListOf<String>()
    val repository = SwitchedCategoriesRepository(
      v7 = v7,
      catalog = catalog,
      categories = DeviceApiCategoriesDataSource(
        api = service,
        variant = catalog,
        locale = { null },
        dispatcher = StandardTestDispatcher(scope.testScheduler),
      ),
      surfaces = SurfaceBackend(
        object : FeatureFlags {
          override suspend fun getFlag(key: String, default: Boolean): Boolean {
            flagsRead += key
            return flags[key] ?: default
          }
        },
        forced = null,
      ),
    )
  }

  private class Service(
    private val listed: List<CategoryResponse>,
    private val failure: Throwable?,
  ) : CategoriesApi {
    val variants = mutableListOf<String?>()

    override suspend fun listCategories(
      locale: String?,
      variant: String?,
      refresh: Int?,
    ): CategoriesResponse {
      variants += variant
      failure?.let { throw it }
      return CategoriesResponse(listed)
    }
  }

  private class V7 : CategoriesRepository {
    val categories = listOf(Category(id = 1, name = "v7-group", title = "From v7"))
    val appCategories = listOf(AppCategory(name = "a.game", type = "GAME"))
    val calls = mutableListOf<String>()

    override suspend fun getCategoriesList(url: String): List<Category> {
      calls += "list:$url"
      return categories
    }

    override suspend fun getGlobalCategoriesList(url: String): List<Category> {
      calls += "global:$url"
      return categories
    }

    override suspend fun getAppsCategories(packageNames: List<String>): List<AppCategory> {
      calls += "apps:${packageNames.joinToString(",")}"
      return appCategories
    }
  }

  private companion object {
    const val V7_URL = "store/groups/get/store_name=apps/groups_depth=1/group_name=games"
  }
}
