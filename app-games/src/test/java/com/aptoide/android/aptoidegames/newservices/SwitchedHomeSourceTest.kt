package com.aptoide.android.aptoidegames.newservices

import cm.aptoide.pt.device_api.catalog.CatalogVariant
import cm.aptoide.pt.device_api.error.DeviceApiException
import cm.aptoide.pt.device_api.generated.api.CardsApi
import cm.aptoide.pt.device_api.generated.api.HomeApi
import cm.aptoide.pt.device_api.generated.model.AppCollectionSectionResponse
import cm.aptoide.pt.device_api.generated.model.AppSummaryResponse
import cm.aptoide.pt.device_api.generated.model.CardsResponse
import cm.aptoide.pt.device_api.generated.model.CategoryGridSectionResponse
import cm.aptoide.pt.device_api.generated.model.CategoryResponse
import cm.aptoide.pt.device_api.generated.model.HomeResponse
import cm.aptoide.pt.device_api.union.HomeSection
import cm.aptoide.pt.feature_flags.domain.FeatureFlags
import cm.aptoide.pt.feature_home.data.deviceapi.DeviceApiHomeDataSource
import cm.aptoide.pt.feature_home.domain.BundleContent
import cm.aptoide.pt.feature_home.domain.Type
import cm.aptoide.pt.test.gherkin.coScenario
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import retrofit2.HttpException
import retrofit2.Response

// The home of a direct build: of the new services when its switch, the articles' and the
// app view's all say so, of v7 otherwise.
@ExperimentalCoroutinesApi
internal class SwitchedHomeSourceTest {

  @Test
  fun `The home is the new services' when nothing sends it back`() = coScenario { scope ->
    m Given "a config with no word on any surface"
    val world = World(scope)

    m When "the home is read, and then read anew by the person"
    val rows = world.source.bundles(refresh = false)
    world.source.bundles(refresh = true)

    m Then "its rows are the sections of the new services"
    assertEquals(listOf("home-app_collection-1", "home-category_grid-2"), rows?.map { it.tag })
    m And "only the second read asked for a fresh home"
    assertEquals(listOf(null, 1), world.service.refreshes)
  }

  @ParameterizedTest(name = "with {0} sent back, the home is left to v7")
  @ValueSource(strings = ["v1_home", "v1_editorial", "v1_appview"])
  fun `The home is left to v7 when it, the articles or the app view are sent back`(
    key: String,
  ) = coScenario { scope ->
    m Given "a config that sends one of the three back to v7"
    val world = World(scope, flags = mapOf(key to false))

    m When "the home is read"
    val rows = world.source.bundles(refresh = false)

    m Then "this source serves nothing, and the new services were not asked"
    assertNull(rows)
    assertEquals(0, world.service.refreshes.size)
    m And "their client was not even built"
    assertEquals(0, world.built)
  }

  @Test
  fun `What the new services fail is not read from v7 instead`() = coScenario { scope ->
    m Given "a home the new services fail to answer"
    val world = World(scope, failure = refusal(502))

    m When "the home is read"
    val failed = runCatching { world.source.bundles(refresh = false) }.exceptionOrNull()

    m Then "the read fails as theirs, instead of answering that v7 should be read"
    assertInstanceOf(DeviceApiException::class.java, failed)
  }

  @Test
  fun `The whole catalog shows the categories its section lists`() =
    coScenario { scope ->
      m Given "the whole catalog, whose section lists application and game categories"
      val world = World(scope, catalog = CatalogVariant.Whole, categories = bothHalves)

      m When "the home is read"
      val row = world.source.bundles(refresh = false)!!.single { it.type == Type.CATEGORIES }

      m Then "the categories row holds all the section lists, and asks v7 for nothing"
      val listed = (row.content as BundleContent.Categories).categories
      assertEquals(listOf("applications/tools", "games/action", "puzzle"), listed.map { it.name })
      assertNull(row.view)
    }

  @ParameterizedTest(name = "in the {0} catalog")
  @ValueSource(strings = ["aptoide-games", "google-certified"])
  fun `A games store shows the game categories its section lists, and no other`(
    catalog: String,
  ) = coScenario { scope ->
    // A category of the curated catalog opens in the new services, as one of any other.
    // The categories screen of a games store lists the games' alone: so does this row
    m Given "the catalog of a games store, whose section lists both kinds of categories"
    val world = World(scope, catalog = gamesStore(catalog), categories = bothHalves)

    m When "the home is read"
    val rows = world.source.bundles(refresh = false)!!

    m Then "the categories row is where the service put it, with its title"
    assertEquals(listOf(Type.APP_GRID, Type.CATEGORIES), rows.map { it.type })
    val row = rows.last()
    assertEquals("Browse", row.title)
    m And "it holds the game categories alone, and asks v7 for nothing"
    val listed = (row.content as BundleContent.Categories).categories
    assertEquals(listOf("games/action"), listed.map { it.name })
    assertNull(row.view)
  }

  @Test
  fun `On a games store the row leaves out a game category known to hold no games`() =
    coScenario { scope ->
      // The categories screen does not list it either: a tile would open an empty list
      m Given "the Aptoide Games catalog, whose section lists game categories with and without"
      val world = World(
        scope,
        catalog = CatalogVariant.AptoideGames,
        categories = listOf(
          CategoryResponse(slug = "action", title = "Action", parent = "games", appCount = 12),
          CategoryResponse(slug = "trivia", title = "Trivia", parent = "games", appCount = 0),
          CategoryResponse(slug = "puzzle", title = "Puzzle", parent = "games"),
        ),
      )

      m When "the home is read"
      val row = world.source.bundles(refresh = false)!!.single { it.type == Type.CATEGORIES }

      m Then "the empty one is gone, and one of unknown size stays, in the section's order"
      val listed = (row.content as BundleContent.Categories).categories
      assertEquals(listOf("games/action", "games/puzzle"), listed.map { it.name })
    }

  @Test
  fun `On a games store a grid of application categories alone is no row`() =
    coScenario { scope ->
      m Given "the Aptoide Games catalog, whose section lists application categories only"
      val world = World(
        scope,
        catalog = CatalogVariant.AptoideGames,
        categories = listOf(
          CategoryResponse(slug = "tools", title = "Tools", parent = "applications")
        ),
      )

      m When "the home is read"
      val rows = world.source.bundles(refresh = false)!!

      m Then "there is no categories row: it would have nothing to show"
      assertEquals(listOf(Type.APP_GRID), rows.map { it.type })
    }

  @Test
  fun `With its categories sent back to v7, Aptoide Games reads them from v7 in the home too`() =
    coScenario { scope ->
      m Given "the Aptoide Games catalog, with the categories sent back to v7"
      val world = World(
        scope,
        catalog = CatalogVariant.AptoideGames,
        flags = mapOf("v1_categories" to false),
      )

      m When "the home is read"
      val row = world.source.bundles(refresh = false)!!.single { it.type == Type.CATEGORIES }

      m Then "the row keeps its place, holds nothing, and reads the categories of its store"
      assertNull(row.content)
      assertEquals(
        "store/groups/get/store_name=aptoide-games/groups_depth=1/group_name=games" +
          "/hide_empty=1/hide_not_foreign=1/sort=score",
        row.view,
      )
    }

  @Test
  fun `Categories sent back to v7 are read from v7 in the home too`() = coScenario { scope ->
    m Given "the whole catalog, with the categories sent back to v7"
    val world = World(scope, catalog = CatalogVariant.Whole, flags = mapOf("v1_categories" to false))

    m When "the home is read"
    val row = world.source.bundles(refresh = false)!!.single { it.type == Type.CATEGORIES }

    m Then "the row keeps its place and reads v7"
    assertNull(row.content)
    assertEquals(true, row.view?.startsWith("store/groups/get/store_name=aptoide-games/"))
  }

  @Test
  fun `A grid that lists nothing still marks the place of the categories read from v7`() =
    coScenario { scope ->
      // Only the place is taken from the section then: what it lists does not matter
      m Given "categories sent back to v7, and a grid of categories that lists none"
      val world = World(
        scope,
        catalog = CatalogVariant.AptoideGames,
        flags = mapOf("v1_categories" to false),
        categories = emptyList(),
      )

      m When "the home is read"
      val rows = world.source.bundles(refresh = false)!!

      m Then "the categories row is in its place, to read v7"
      assertEquals(listOf(Type.APP_GRID, Type.CATEGORIES), rows.map { it.type })
      assertNull(rows.last().content)
      assertEquals(true, rows.last().view?.startsWith("store/groups/get/"))
    }

  @ParameterizedTest(name = "in the {0} catalog")
  @ValueSource(strings = ["whole", "aptoide-games"])
  fun `A grid that lists nothing is no row where its categories are what is shown`(
    catalog: String,
  ) = coScenario { scope ->
    m Given "a catalog whose categories read the new services, and a grid that lists none"
    val variant = if (catalog == "whole") CatalogVariant.Whole else CatalogVariant.AptoideGames
    val world = World(scope, catalog = variant, categories = emptyList())

    m When "the home is read"
    val rows = world.source.bundles(refresh = false)!!

    m Then "there is no categories row"
    assertEquals(listOf(Type.APP_GRID), rows.map { it.type })
  }

  // A category under each half of the catalog, and one the service gave no half and no app
  private val bothHalves = listOf(
    CategoryResponse(slug = "tools", title = "Tools", parent = "applications"),
    CategoryResponse(slug = "action", title = "Action", parent = "games"),
    CategoryResponse(slug = "puzzle", title = "Puzzle", appCount = 0),
  )

  private fun gamesStore(slug: String): CatalogVariant = when (slug) {
    "google-certified" -> CatalogVariant.GoogleCertified
    else -> CatalogVariant.AptoideGames
  }

  private class World(
    scope: TestScope,
    flags: Map<String, Boolean> = emptyMap(),
    catalog: CatalogVariant = CatalogVariant.Whole,
    failure: Throwable? = null,
    categories: List<CategoryResponse> = listOf(CategoryResponse(slug = "action", title = "Action")),
  ) {
    val service = Service(failure, categories)
    var built = 0
    val source = SwitchedHomeSource(
      home = {
        built++
        DeviceApiHomeDataSource(
          home = service,
          cards = service.cards,
          variant = catalog,
          storeName = "aptoide-games",
          campaignRepository = null,
          locale = { null },
          dispatcher = StandardTestDispatcher(scope.testScheduler),
        )
      },
      surfaces = SurfaceBackend(
        object : FeatureFlags {
          override suspend fun getFlag(key: String, default: Boolean): Boolean =
            flags[key] ?: default
        },
        forced = null,
      ),
      catalog = catalog,
      storeName = "aptoide-games",
    )
  }

  private class Service(
    private val failure: Throwable?,
    private val categories: List<CategoryResponse>,
  ) : HomeApi {
    val refreshes = mutableListOf<Int?>()

    override suspend fun getHome(
      variant: String?,
      locale: String?,
      country: String?,
      refresh: Int?,
    ): HomeResponse {
      refreshes += refresh
      failure?.let { throw it }
      return HomeResponse(
        sections = listOf(
          HomeSection.AppCollection(
            AppCollectionSectionResponse(
              title = "Row",
              apps = listOf(AppSummaryResponse(packageName = "com.roblox.client", name = "Roblox")),
            )
          ),
          HomeSection.CategoryGrid(
            CategoryGridSectionResponse(title = "Browse", categories = categories)
          ),
        )
      )
    }

    val cards = object : CardsApi {
      override suspend fun getCards(
        locale: String?,
        variant: String?,
        country: String?,
        refresh: Int?,
      ): CardsResponse = CardsResponse()
    }
  }
}

private fun refusal(status: Int) = HttpException(
  Response.error<Any>(status, "{}".toResponseBody("application/problem+json".toMediaType()))
)
