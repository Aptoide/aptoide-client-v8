package com.aptoide.android.aptoidegames.newservices

import cm.aptoide.pt.device_api.catalog.CatalogVariant
import cm.aptoide.pt.device_api.error.DeviceApiException
import cm.aptoide.pt.device_api.generated.api.AppsApi
import cm.aptoide.pt.device_api.generated.api.CollectionsApi
import cm.aptoide.pt.device_api.generated.model.AppSummaryResponse
import cm.aptoide.pt.device_api.generated.model.CollectionResponse
import cm.aptoide.pt.device_api.generated.model.ListingSort
import cm.aptoide.pt.device_api.generated.model.SearchResponse
import cm.aptoide.pt.device_api.network.DeviceProfile
import cm.aptoide.pt.device_api.paging.Pager
import cm.aptoide.pt.feature_apps.data.App
import cm.aptoide.pt.feature_apps.data.AppsListRepository
import cm.aptoide.pt.feature_apps.data.deviceapi.DeviceApiAppsDataSource
import cm.aptoide.pt.feature_apps.data.deviceapi.DeviceApiCollectionsDataSource
import cm.aptoide.pt.feature_apps.data.randomApp
import cm.aptoide.pt.feature_apps.domain.AppOrigin
import cm.aptoide.pt.feature_flags.domain.FeatureFlags
import cm.aptoide.pt.test.fakes.notFaked
import cm.aptoide.pt.test.gherkin.coScenario
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import retrofit2.HttpException
import retrofit2.Response
import java.io.IOException

// The lists of apps of the direct builds. Two of them have an address in the new services:
// the chart of the catalog, and the apps of a category. Each answers to its own switch, and
// both take the app view reading the new services too. Everything else a list can be asked
// for is addressed the v7 way and stays v7's, exactly as asked.
@ExperimentalCoroutinesApi
internal class SwitchedAppsListRepositoryTest {

  // The chart

  @Test
  fun `The chart is read from the new services, by the sort closest to the one asked`() =
    coScenario { scope ->
      m Given "new services charting two apps"
      val world = World(scope, listing = listOf("a.first", "b.second"))

      m When "the fifty most downloaded apps are read, named the v7 way"
      val apps = world.repository.getSortedAppsList(sort = "pdownloads", limit = 50)

      m Then "they are the new services', in their order"
      assertEquals(listOf("a.first", "b.second"), apps.map { it.packageName })
      assertTrue(apps.all { it.origin == AppOrigin.DEVICE_API })
      m And "they were asked for by downloads alone: no category, no query"
      assertEquals(
        listOf(Listing(category = null, sort = "downloads", limit = 50)),
        world.catalog.listings,
      )
      m And "v7 is not asked"
      assertTrue(world.v7.calls.isEmpty())
    }

  @Test
  fun `Sent back to v7, the chart comes from v7 as asked`() = coScenario { scope ->
    m Given "the charts sent back to v7"
    val world = World(scope, flags = mapOf("v1_listings" to false))

    m When "the chart is read"
    val apps = world.repository.getSortedAppsList(sort = "pdownloads", limit = 50)

    m Then "v7 answers it, with the sort and the size it was asked with"
    assertSame(world.v7.apps, apps)
    assertEquals(listOf("sorted:pdownloads:50"), world.v7.calls)
    assertTrue(world.catalog.listings.isEmpty())
  }

  @Test
  fun `The chart reads v7 while the app view does`() = coScenario { scope ->
    m Given "the app view sent back to v7 and the charts left on the new services"
    val world = World(scope, flags = mapOf("v1_appview" to false))

    m When "the chart is read"
    world.repository.getSortedAppsList(sort = "pdownloads", limit = 50)

    m Then "v7 answers it"
    assertEquals(listOf("sorted:pdownloads:50"), world.v7.calls)
    assertTrue(world.catalog.listings.isEmpty())
  }

  @ParameterizedTest(name = "{0} stays on v7")
  @ValueSource(strings = ["appc_billing_pdownloads", "appc"])
  fun `A chart of the apps with AppCoins is always v7's`(sort: String) = coScenario { scope ->
    // The new services chart no such thing outside a category
    m Given "everything on the new services"
    val world = World(scope)

    m When "the apps with AppCoins are charted"
    val apps = world.repository.getSortedAppsList(sort = sort, limit = 50)

    m Then "v7 answers, and neither the new services nor the config are asked"
    assertSame(world.v7.apps, apps)
    assertEquals(listOf("sorted:$sort:50"), world.v7.calls)
    assertTrue(world.catalog.listings.isEmpty())
    assertTrue(world.flagsRead.isEmpty())
  }

  @Test
  fun `A failure of the new services reaches the reader, and v7 is not tried`() =
    coScenario { scope ->
      m Given "new services whose source is down"
      val world = World(scope, failure = http(502))

      m When "the chart is read"
      val failure = runCatching {
        world.repository.getSortedAppsList(sort = "pdownloads", limit = 50)
      }.exceptionOrNull()

      m Then "it fails as the service said, with v7 left alone"
      assertInstanceOf(DeviceApiException.Upstream::class.java, failure)
      assertTrue(world.v7.calls.isEmpty())
    }

  @Test
  fun `No connection reaches the reader as it is`() = coScenario { scope ->
    m Given "new services that cannot be reached"
    val world = World(scope, failure = IOException("timeout"))

    m When "the chart is read"
    val failure = runCatching {
      world.repository.getSortedAppsList(sort = "pdownloads", limit = 50)
    }.exceptionOrNull()

    m Then "the failure is the connection's, so the screen can tell it apart"
    assertInstanceOf(IOException::class.java, failure)
    assertTrue(world.v7.calls.isEmpty())
  }

  @Test
  fun `A chart with nothing in it is an answer, not a reason to ask v7`() = coScenario { scope ->
    m Given "new services charting nothing"
    val world = World(scope, listing = emptyList())

    m When "the chart is read"
    val apps = world.repository.getSortedAppsList(sort = "pdownloads", limit = 50)

    m Then "it is empty, and v7 is not asked"
    assertTrue(apps.isEmpty())
    assertTrue(world.v7.calls.isEmpty())
  }

  // The apps of a category

  @Test
  fun `The apps of a category are read from the new services, by its slug`() =
    coScenario { scope ->
      m Given "a catalog with everything on the new services"
      val world = World(scope, listing = listOf("a.first", "b.second"))

      m When "the apps of a category are read"
      val apps = world.repository.getCategoryAppsList("communication")

      m Then "they are the new services', the most downloaded first, as many as v7 gave"
      assertEquals(listOf("a.first", "b.second"), apps.map { it.packageName })
      assertEquals(
        listOf(Listing(category = "communication", sort = "downloads", limit = 50)),
        world.catalog.listings,
      )
      m And "v7 is not asked"
      assertTrue(world.v7.calls.isEmpty())
    }

  @Test
  fun `Sent back to v7, the apps of a category come from v7`() = coScenario { scope ->
    m Given "the categories sent back to v7"
    val world = World(scope, flags = mapOf("v1_categories" to false))

    m When "the apps of a category are read"
    val apps = world.repository.getCategoryAppsList("communication")

    m Then "v7 answers"
    assertSame(world.v7.apps, apps)
    assertEquals(listOf("category:communication"), world.v7.calls)
    assertTrue(world.catalog.listings.isEmpty())
  }

  @Test
  fun `The apps of a category read v7 while the app view does`() = coScenario { scope ->
    m Given "the app view sent back to v7 and the categories left on the new services"
    val world = World(scope, flags = mapOf("v1_appview" to false))

    m When "the apps of a category are read"
    world.repository.getCategoryAppsList("communication")

    m Then "v7 answers"
    assertEquals(listOf("category:communication"), world.v7.calls)
    assertTrue(world.catalog.listings.isEmpty())
  }

  @Test
  fun `A category of the catalog curated for Aptoide Games is read from the new services`() =
    coScenario { scope ->
      // The service lists, inside a curated catalog, its apps of a category
      m Given "the curated catalog, with everything on the new services"
      val world = World(scope, catalog = CatalogVariant.AptoideGames, listing = listOf("a.game"))

      m When "the apps of a category are read"
      val apps = world.repository.getCategoryAppsList("action")

      m Then "the new services answer, asked for that category within that catalog"
      assertEquals(listOf("a.game"), apps.map { it.packageName })
      assertEquals(
        listOf(Listing(category = "action", sort = "downloads", limit = 50)),
        world.catalog.listings,
      )
      assertEquals(listOf<String?>("aptoide-games"), world.catalog.variants)
      m And "v7 is not asked"
      assertTrue(world.v7.calls.isEmpty())
    }

  @Test
  fun `Sent back to v7, a category of Aptoide Games is v7's`() = coScenario { scope ->
    m Given "the curated catalog, with the categories sent back to v7"
    val world = World(
      scope,
      catalog = CatalogVariant.AptoideGames,
      flags = mapOf("v1_categories" to false),
    )

    m When "the apps of a category are read"
    val apps = world.repository.getCategoryAppsList("action")

    m Then "v7 answers and the new services are not asked"
    assertSame(world.v7.apps, apps)
    assertEquals(listOf("category:action"), world.v7.calls)
    assertTrue(world.catalog.listings.isEmpty())
  }

  @Test
  fun `The curated catalog still charts on the new services`() = coScenario { scope ->
    m Given "the curated catalog, with everything on the new services"
    val world = World(scope, catalog = CatalogVariant.AptoideGames, listing = listOf("a.game"))

    m When "the chart is read"
    val apps = world.repository.getSortedAppsList(sort = "downloads", limit = 50)

    m Then "the new services answer"
    assertEquals(listOf("a.game"), apps.map { it.packageName })
    assertTrue(world.v7.calls.isEmpty())
  }

  // The apps of a category, a page at a time

  @Test
  fun `The apps of a category are served a page at a time, by the cursor of the page before`() =
    coScenario { scope ->
      m Given "a category with two pages of apps"
      val world = World(
        scope,
        pages = mapOf(
          null to page("a.first", "b.second", next = "cursor-2"),
          "cursor-2" to page("c.third"),
        ),
      )

      m When "its apps are walked to their end"
      val pager = world.repository.categoryAppsPager("communication")
      val first = pager?.next()
      val second = pager?.next()
      val end = pager?.next()

      m Then "each page comes from the new services, the second by the cursor of the first"
      assertEquals(listOf("a.first", "b.second"), first?.items?.map { it.packageName })
      assertEquals(listOf("c.third"), second?.items?.map { it.packageName })
      assertNull(end)
      assertEquals(listOf(null, "cursor-2"), world.catalog.cursors)
      m And "every page was asked for the same way: the category, by downloads, fifty apps"
      assertEquals(
        List(2) { Listing(category = "communication", sort = "downloads", limit = 50) },
        world.catalog.listings,
      )
      m And "v7 is not asked"
      assertTrue(world.v7.calls.isEmpty())
    }

  @ParameterizedTest(name = "with {0} sent back to v7 a category has no pages")
  @ValueSource(strings = ["v1_categories", "v1_appview"])
  fun `Sent back to v7, the apps of a category do not page`(key: String) = coScenario { scope ->
    m Given "that surface sent back to v7"
    val world = World(scope, flags = mapOf(key to false))

    m When "the pages of a category are asked for"
    val pager = world.repository.categoryAppsPager("communication")

    m Then "there are none: v7 answers a category all at once"
    assertNull(pager)
    assertTrue(world.catalog.listings.isEmpty())
  }

  @Test
  fun `A category of the catalog curated for Aptoide Games pages within that catalog`() =
    coScenario { scope ->
      m Given "the curated catalog, and a category with two pages of its apps"
      val world = World(
        scope,
        catalog = CatalogVariant.AptoideGames,
        pages = mapOf(
          null to page("a.first", next = "cursor-2"),
          "cursor-2" to page("b.second"),
        ),
      )

      m When "its apps are walked to their end"
      val pager = world.repository.categoryAppsPager("action")
      val first = pager?.next()
      val second = pager?.next()

      m Then "each page comes from the new services"
      assertEquals(listOf("a.first"), first?.items?.map { it.packageName })
      assertEquals(listOf("b.second"), second?.items?.map { it.packageName })
      m And "every page was asked for within that catalog"
      assertEquals(listOf<String?>("aptoide-games", "aptoide-games"), world.catalog.variants)
    }

  @Test
  fun `The charts and the categories are sent back one without the other`() =
    coScenario { scope ->
      m Given "the charts sent back to v7 and the categories left on the new services"
      val world = World(scope, flags = mapOf("v1_listings" to false))

      m When "the chart and the apps of a category are read"
      world.repository.getSortedAppsList(sort = "pdownloads", limit = 50)
      world.repository.getCategoryAppsList("communication")

      m Then "v7 answers the chart and the new services the category"
      assertEquals(listOf("sorted:pdownloads:50"), world.v7.calls)
      assertEquals(listOf("communication"), world.catalog.listings.map { it.category })
    }

  // The apps of a category in an order the user picked

  @Test
  fun `A category in the order picked is read from the new services in their own sort`() =
    coScenario { scope ->
      m Given "a catalog that can be browsed by category"
      val world = World(scope, listing = listOf("a.first"))

      m When "the newest apps and then the apps from A to Z of a category are read"
      world.repository.getCategoryAppsList("communication", sort = "latest")
      world.repository.getCategoryAppsList("communication", sort = "alpha")

      m Then "the new services are asked for each in their sort, as many as v7 gave"
      assertEquals(
        listOf(
          Listing(category = "communication", sort = "latest", limit = 50),
          Listing(category = "communication", sort = "alpha", limit = 50),
        ),
        world.catalog.listings,
      )
      m And "v7 is not asked"
      assertTrue(world.v7.calls.isEmpty())
    }

  @Test
  fun `A category in the order picked pages in that order, by the cursor of the page before`() =
    coScenario { scope ->
      m Given "a category with two pages of apps"
      val world = World(
        scope,
        pages = mapOf(
          null to page("a.first", next = "cursor-2"),
          "cursor-2" to page("b.second"),
        ),
      )

      m When "its apps from A to Z are walked to their end"
      val pager = world.repository.categoryAppsPager("communication", sort = "alpha")
      pager?.next()
      pager?.next()

      m Then "every page was asked for alphabetically, the second by the cursor of the first"
      assertEquals(
        List(2) { Listing(category = "communication", sort = "alpha", limit = 50) },
        world.catalog.listings,
      )
      assertEquals(listOf(null, "cursor-2"), world.catalog.cursors)
    }

  @Test
  fun `Sent back to v7, a category in the order picked is v7's, in v7's words`() =
    coScenario { scope ->
      m Given "the categories sent back to v7"
      val world = World(scope, flags = mapOf("v1_categories" to false))

      m When "the newest apps of a category are read, all at once and in pages"
      val apps = world.repository.getCategoryAppsList("communication", sort = "latest")
      world.repository.categoryAppsPager("communication", sort = "latest")

      m Then "v7 answers both, asked with the sort as it was given"
      assertSame(world.v7.apps, apps)
      assertEquals(
        listOf("category:communication:latest", "pager:communication:latest"),
        world.v7.calls,
      )
      assertTrue(world.catalog.listings.isEmpty())
    }

  // A category named by its half of the catalog, as the new services list it: one slug can be
  // listed under both halves, and the bare slug asks the service for one of them only

  @Test
  fun `A category named with its half is asked for by both, page after page`() =
    coScenario { scope ->
      m Given "the sports of the games, in two pages"
      val world = World(
        scope,
        pages = mapOf(
          null to page("a.first", next = "cursor-2"),
          "cursor-2" to page("b.second"),
        ),
      )

      m When "its first apps are read, then its pages walked"
      world.repository.getCategoryAppsList("games/sports")
      val pager = world.repository.categoryAppsPager("games/sports")
      pager?.next()
      pager?.next()

      m Then "every request names the games' sports, the later page by its cursor"
      assertEquals(
        List(3) { Listing(category = "games/sports", sort = "downloads", limit = 50) },
        world.catalog.listings,
      )
      assertEquals(listOf(null, null, "cursor-2"), world.catalog.cursors)
    }

  @Test
  fun `A category named with its half keeps it in the order picked`() = coScenario { scope ->
    m Given "the sports of the applications, in two pages"
    val world = World(
      scope,
      pages = mapOf(
        null to page("a.first", next = "cursor-2"),
        "cursor-2" to page("b.second"),
      ),
    )

    m When "its newest apps are read, then its pages from A to Z walked"
    world.repository.getCategoryAppsList("applications/sports", sort = "latest")
    val pager = world.repository.categoryAppsPager("applications/sports", sort = "alpha")
    pager?.next()
    pager?.next()

    m Then "every request names the applications' sports, in the sort picked"
    assertEquals(
      listOf(
        Listing(category = "applications/sports", sort = "latest", limit = 50),
        Listing(category = "applications/sports", sort = "alpha", limit = 50),
        Listing(category = "applications/sports", sort = "alpha", limit = 50),
      ),
      world.catalog.listings,
    )
  }

  @Test
  fun `A category named by its slug alone is asked for by it, as before`() =
    coScenario { scope ->
      // An old route, or a name from anywhere that does not say the half
      m Given "a catalog with everything on the new services"
      val world = World(scope, listing = listOf("a.first"))

      m When "the apps of sports are read by the slug alone"
      world.repository.getCategoryAppsList("sports")

      m Then "the service is asked for the slug as it is"
      assertEquals(listOf("sports"), world.catalog.listings.map { it.category })
    }

  @Test
  fun `Sent back to v7, a category named with its half reaches v7 by its slug`() =
    coScenario { scope ->
      // A screen opened from the new services' categories, read after the switch went off:
      // v7 gets what it got before the half was part of the name
      m Given "the categories sent back to v7"
      val world = World(scope, flags = mapOf("v1_categories" to false))

      m When "the games' sports is read, all at once, in the order picked and in pages"
      world.repository.getCategoryAppsList("games/sports")
      world.repository.getCategoryAppsList("games/sports", sort = "latest")
      world.repository.categoryAppsPager("games/sports", sort = "latest")

      m Then "v7 is asked for the slug alone, and the new services are not asked"
      assertEquals(
        listOf("category:sports", "category:sports:latest", "pager:sports:latest"),
        world.v7.calls,
      )
      assertTrue(world.catalog.listings.isEmpty())
    }

  // What a row of a home of the new services offers to see all of

  @Test
  fun `The rest of a collection row is read from the new services`() = coScenario { scope ->
    m Given "a collection the new services keep, in the catalog curated for Aptoide Games"
    val world = World(
      scope,
      catalog = CatalogVariant.AptoideGames,
      collection = listOf("a.first", "b.second"),
    )

    m When "the url its row offers is read, with the fifty shared code asks for"
    val apps = world.repository.getAppsList(
      url = "newservices/listApps/collection=top-royale/limit=50",
      bypassCache = false,
    )

    m Then "the apps are the collection's, in its order"
    assertEquals(listOf("a.first", "b.second"), apps.map { it.packageName })
    m And "it was asked for by its slug, fifty apps, within the catalog"
    assertEquals(
      listOf(Asked(slug = "top-royale", limit = 50, variant = "aptoide-games")),
      world.collections.asked,
    )
    m And "v7 is not asked"
    assertTrue(world.v7.calls.isEmpty())
  }

  @Test
  fun `The rest of a chart row is read from the new services, as its listing says`() =
    coScenario { scope ->
      m Given "new services charting an app"
      val world = World(scope, listing = listOf("a.first"))

      m When "the url of a chart of the catalog is read, and then one of a category"
      val ofCatalog = world.repository.getAppsList(
        url = "newservices/listApps/sort=trending/limit=50",
        bypassCache = false,
      )
      world.repository.getAppsList(
        url = "newservices/listApps/sort=downloads/category=action/limit=50",
        bypassCache = false,
      )

      m Then "each was asked for by its sort, and the second within its category"
      assertEquals(listOf("a.first"), ofCatalog.map { it.packageName })
      assertEquals(
        listOf(
          Listing(category = null, sort = "trending", limit = 50),
          Listing(category = "action", sort = "downloads", limit = 50),
        ),
        world.catalog.listings,
      )
      m And "neither asked the service for a fresh answer"
      assertEquals(listOf<Int?>(null, null), world.catalog.refreshes)
      m And "v7 is not asked"
      assertTrue(world.v7.calls.isEmpty())
    }

  @Test
  fun `The rest of a row read anew asks the service for a fresh answer`() = coScenario { scope ->
    // After the person asks for the home anew, what its rows offer is read anew once too
    m Given "new services with a collection and a chart"
    val world = World(scope, listing = listOf("a.first"), collection = listOf("a.first"))

    m When "the rest of a collection, of a chart and of a chart of a category are read anew"
    listOf(
      "newservices/listApps/collection=top-royale/limit=50",
      "newservices/listApps/sort=trending/limit=50",
      "newservices/listApps/sort=downloads/category=action/limit=50",
    ).forEach { world.repository.getAppsList(url = it, bypassCache = true) }

    m Then "each asked the service to answer past what it keeps ready"
    assertEquals(listOf<Int?>(1), world.collections.refreshes)
    assertEquals(listOf<Int?>(1, 1), world.catalog.refreshes)
  }

  @Test
  fun `The rest of a row is the new services' whatever the lists' own switches say`() =
    coScenario { scope ->
      // The row came from their home: its rest is where the row said, or nowhere
      m Given "charts and categories sent back to v7"
      val world = World(
        scope,
        flags = mapOf("v1_listings" to false, "v1_categories" to false),
        collection = listOf("a.first"),
      )

      m When "the url a row of the home offers is read"
      val apps = world.repository.getAppsList(
        url = "newservices/listApps/collection=top-royale/limit=50",
        bypassCache = false,
      )

      m Then "the new services answer it"
      assertEquals(listOf("a.first"), apps.map { it.packageName })
      assertTrue(world.v7.calls.isEmpty())
    }

  @Test
  fun `What the new services fail of a row's rest is not read from v7 instead`() =
    coScenario { scope ->
      m Given "new services that fail"
      val world = World(scope, failure = http(502))

      m When "the url a row of the home offers is read"
      val failure = runCatching {
        world.repository.getAppsList(
          url = "newservices/listApps/sort=trending/limit=50",
          bypassCache = false,
        )
      }.exceptionOrNull()

      m Then "the read fails as theirs, and v7 is not asked"
      assertInstanceOf(DeviceApiException::class.java, failure)
      assertTrue(world.v7.calls.isEmpty())
    }

  // What only v7 can be asked for

  @Test
  fun `Everything addressed the v7 way stays v7's, exactly as asked`() = coScenario { scope ->
    m Given "everything on the new services"
    val world = World(scope)

    m When "a list is asked for by url, by package, by versions or by names"
    val answers = listOf(
      world.repository.getAppsList("listApps/store_id=15/group_id=2", bypassCache = true),
      world.repository.getRecommended("package_name=a.game"),
      world.repository.getAppVersions("a.game"),
      world.repository.getAppsList(packageNames = "a.game,b.game"),
    )

    m Then "v7 answers each one, with what it was asked with"
    assertTrue(answers.all { it === world.v7.apps })
    assertEquals(
      listOf(
        "url:listApps/store_id=15/group_id=2:true",
        "recommended:package_name=a.game",
        "versions:a.game",
        "packages:a.game,b.game",
      ),
      world.v7.calls,
    )
    m And "the new services are not asked"
    assertTrue(world.catalog.listings.isEmpty())
  }

  private fun http(status: Int) = HttpException(
    Response.error<Any>(status, "{}".toResponseBody("application/problem+json".toMediaType()))
  )

  private fun page(vararg packages: String, next: String? = null) = SearchResponse(
    items = packages.map { AppSummaryResponse(packageName = it, name = it) },
    nextCursor = next,
  )

  private data class Listing(val category: String?, val sort: String?, val limit: Int?)

  private data class Asked(val slug: String, val limit: Int?, val variant: String?)

  /** A direct build with its catalog, its v7 and its config. */
  private class World(
    scope: TestScope,
    catalog: CatalogVariant = CatalogVariant.Whole,
    flags: Map<String, Boolean> = emptyMap(),
    listing: List<String> = emptyList(),
    pages: Map<String?, SearchResponse>? = null,
    failure: Throwable? = null,
    collection: List<String> = emptyList(),
  ) {
    val catalog = Catalog(listing, pages, failure)
    val collections = Collections(collection)
    val v7 = V7()
    val flagsRead = mutableListOf<String>()
    val repository = SwitchedAppsListRepository(
      v7 = v7,
      apps = DeviceApiAppsDataSource(
        api = this.catalog,
        variant = catalog,
        storeName = "a-store",
        campaignRepository = null,
        deviceProfile = {
          DeviceProfile(sdk = 34, abis = listOf("arm64-v8a"), tv = false, density = 480)
        },
        locale = { null },
        dispatcher = StandardTestDispatcher(scope.testScheduler),
      ),
      collections = DeviceApiCollectionsDataSource(
        api = collections,
        variant = catalog,
        storeName = "a-store",
        campaignRepository = null,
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

  private class Catalog(
    private val listing: List<String>,
    private val pages: Map<String?, SearchResponse>?,
    private val failure: Throwable?,
  ) : AppsApi by notFaked() {
    val listings = mutableListOf<Listing>()
    val cursors = mutableListOf<String?>()
    val variants = mutableListOf<String?>()
    val refreshes = mutableListOf<Int?>()

    override suspend fun searchApps(
      q: String?,
      packages: String?,
      category: String?,
      aptoideBilling: Boolean?,
      variant: String?,
      sort: ListingSort?,
      cursor: String?,
      limit: Int?,
      sdk: Int?,
      abi: String?,
      tv: Boolean?,
      density: Int?,
      locale: String?,
      country: String?,
      refresh: Int?,
    ): SearchResponse {
      check(q == null && packages == null) { "A list is not a search" }
      listings += Listing(category, sort?.value, limit)
      cursors += cursor
      variants += variant
      refreshes += refresh
      failure?.let { throw it }
      pages?.let { return it.getValue(cursor) }
      return SearchResponse(
        items = listing.map { AppSummaryResponse(packageName = it, name = it) },
      )
    }
  }

  private class Collections(private val held: List<String>) : CollectionsApi {
    val asked = mutableListOf<Asked>()
    val refreshes = mutableListOf<Int?>()

    override suspend fun getCollection(
      slug: String,
      cursor: String?,
      limit: Int?,
      locale: String?,
      variant: String?,
      country: String?,
      refresh: Int?,
    ): CollectionResponse {
      asked += Asked(slug, limit, variant)
      refreshes += refresh
      return CollectionResponse(
        slug = slug,
        items = held.map { AppSummaryResponse(packageName = it, name = it) },
      )
    }
  }

  private class V7 : AppsListRepository {
    val apps = listOf(randomApp.copy(packageName = "v7.app"))
    val calls = mutableListOf<String>()

    override suspend fun getAppsList(url: String, bypassCache: Boolean): List<App> {
      calls += "url:$url:$bypassCache"
      return apps
    }

    override suspend fun getRecommended(path: String): List<App> {
      calls += "recommended:$path"
      return apps
    }

    override suspend fun getCategoryAppsList(categoryName: String): List<App> {
      calls += "category:$categoryName"
      return apps
    }

    override suspend fun getCategoryAppsList(categoryName: String, sort: String): List<App> {
      calls += "category:$categoryName:$sort"
      return apps
    }

    override suspend fun categoryAppsPager(categoryName: String, sort: String): Pager<App>? {
      calls += "pager:$categoryName:$sort"
      return null
    }

    override suspend fun getAppVersions(packageName: String): List<App> {
      calls += "versions:$packageName"
      return apps
    }

    override suspend fun getAppsList(packageNames: String): List<App> {
      calls += "packages:$packageNames"
      return apps
    }

    override suspend fun getSortedAppsList(sort: String, limit: Int): List<App> {
      calls += "sorted:$sort:$limit"
      return apps
    }
  }
}
