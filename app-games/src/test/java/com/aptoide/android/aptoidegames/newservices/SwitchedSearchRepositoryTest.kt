package com.aptoide.android.aptoidegames.newservices

import cm.aptoide.pt.device_api.catalog.CatalogVariant
import cm.aptoide.pt.device_api.error.DeviceApiException
import cm.aptoide.pt.device_api.generated.api.AppsApi
import cm.aptoide.pt.device_api.generated.api.CollectionsApi
import cm.aptoide.pt.device_api.generated.api.SearchApi
import cm.aptoide.pt.device_api.generated.model.AppSummaryResponse
import cm.aptoide.pt.device_api.generated.model.CollectionResponse
import cm.aptoide.pt.device_api.generated.model.ListingSort
import cm.aptoide.pt.device_api.generated.model.SearchResponse
import cm.aptoide.pt.device_api.generated.model.SuggestResponse
import cm.aptoide.pt.device_api.generated.model.SuggestionResponse
import cm.aptoide.pt.device_api.network.DeviceProfile
import cm.aptoide.pt.feature_apps.data.App
import cm.aptoide.pt.feature_apps.data.deviceapi.DeviceApiAppsDataSource
import cm.aptoide.pt.feature_apps.data.deviceapi.DeviceApiCollectionsDataSource
import cm.aptoide.pt.feature_apps.data.randomApp
import cm.aptoide.pt.feature_apps.domain.AppOrigin
import cm.aptoide.pt.feature_flags.domain.FeatureFlags
import cm.aptoide.pt.feature_search.data.deviceapi.DeviceApiSuggestDataSource
import cm.aptoide.pt.feature_search.domain.repository.SearchRepository
import cm.aptoide.pt.feature_search.domain.repository.SearchRepository.AutoCompleteResult
import cm.aptoide.pt.feature_search.domain.repository.SearchRepository.PopularAppSearchResult
import cm.aptoide.pt.feature_search.domain.repository.SearchRepository.SearchAppResult
import cm.aptoide.pt.test.fakes.notFaked
import cm.aptoide.pt.test.gherkin.coScenario
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import retrofit2.HttpException
import retrofit2.Response
import java.io.IOException

// Search in the direct builds. While search reads the new services, which takes the app view
// reading them too, results, type-ahead and the popular searches are theirs and v7 is not
// asked. Sent back to v7, everything is v7's, exactly as asked. What was searched before is
// kept on the device either way.
@ExperimentalCoroutinesApi
internal class SwitchedSearchRepositoryTest {

  // Results

  @Test
  fun `Results are read from the new services a page at a time`() = coScenario { scope ->
    m Given "new services with two pages of results"
    val world = World(
      scope,
      pages = mapOf(
        null to page("a.first", "b.second", next = "cursor-2"),
        "cursor-2" to page("c.third"),
      ),
    )

    m When "the results are walked to their end"
    val pager = world.repository.searchPager("clash")
    val first = pager?.next()
    val second = pager?.next()
    val end = pager?.next()

    m Then "each page comes from the new services, the second by the cursor of the first"
    assertEquals(listOf("a.first", "b.second"), first?.items?.map { it.packageName })
    assertEquals(listOf("c.third"), second?.items?.map { it.packageName })
    assertNull(end)
    assertEquals(listOf("clash" to null, "clash" to "cursor-2"), world.catalog.searches)
    assertTrue(first!!.items.all { it.origin == AppOrigin.DEVICE_API })
    m And "v7 is not asked"
    assertTrue(world.v7.calls.isEmpty())
  }

  @Test
  fun `A page with nothing in it and more to come is served as it is`() = coScenario { scope ->
    // Inside a curated catalog the service drops what the catalog does not hold after
    // ranking, so a page can be empty and not the last: what to do about it is the screen's
    m Given "new services whose first page is empty and names a next one"
    val world = World(scope, pages = mapOf(null to page(next = "cursor-2")))

    m When "the first page is read"
    val first = world.repository.searchPager("clash")?.next()

    m Then "it is empty and says there is more"
    assertEquals(0, first?.items?.size)
    assertEquals(true, first?.hasMore)
  }

  @Test
  fun `A failure of the new services reaches the reader, and v7 is not tried`() =
    coScenario { scope ->
      m Given "new services whose source is down"
      val world = World(scope, catalogFailure = http(502))

      m When "the first page of results is read"
      val failure = runCatching { world.repository.searchPager("clash")?.next() }
        .exceptionOrNull()

      m Then "it fails as the service said, with v7 left alone"
      assertInstanceOf(DeviceApiException.Upstream::class.java, failure)
      assertTrue(world.v7.calls.isEmpty())
    }

  @Test
  fun `No connection reaches the reader as it is`() = coScenario { scope ->
    m Given "new services that cannot be reached"
    val world = World(scope, catalogFailure = IOException("timeout"))

    m When "the first page of results is read"
    val failure = runCatching { world.repository.searchPager("clash")?.next() }
      .exceptionOrNull()

    m Then "the failure is the connection's, so the screen can tell it apart"
    assertInstanceOf(IOException::class.java, failure)
    assertTrue(world.v7.calls.isEmpty())
  }

  @Test
  fun `Sent back to v7, results are not paged and come from v7`() = coScenario { scope ->
    m Given "search sent back to v7"
    val world = World(scope, flags = mapOf("v1_search" to false))

    m When "the results are asked for, paged and all at once"
    val pager = world.repository.searchPager("clash")
    val all = world.repository.searchApp("clash").first()

    m Then "there are no pages, and v7 answers the whole list"
    assertNull(pager)
    assertSame(world.v7.results, all)
    assertEquals(listOf("search:clash"), world.v7.calls)
    assertTrue(world.catalog.searches.isEmpty())
  }

  @Test
  fun `While the app view reads v7, search does too`() = coScenario { scope ->
    m Given "a config that keeps search on the new services and the app view on v7"
    val world = World(scope, flags = mapOf("v1_search" to true, "v1_appview" to false))

    m When "the results, the type-ahead and the popular searches are asked for"
    val pager = world.repository.searchPager("clash")
    world.repository.searchApp("clash").first()
    world.repository.getAutoCompleteSuggestions("cla").first()
    world.repository.getTopSearchedApps().first()

    // A result of the new services could not be opened by the app view of v7
    m Then "all of it is v7's, and the new services are not asked"
    assertNull(pager)
    assertEquals(listOf("search:clash", "suggest:cla", "top"), world.v7.calls)
    assertTrue(world.catalog.searches.isEmpty())
    assertTrue(world.suggester.asked.isEmpty())
    assertTrue(world.curator.asked.isEmpty())
  }

  @Test
  fun `A reader that does not page gets the first page of the new services`() =
    coScenario { scope ->
      m Given "new services with two pages of results"
      val world = World(scope, pages = mapOf(null to page("a.first", next = "cursor-2")))

      m When "the results are asked for all at once"
      val result = world.repository.searchApp("clash").first()

      m Then "the first page comes back, and v7 is not asked"
      val success = assertInstanceOf(SearchAppResult.Success::class.java, result)
      assertEquals(listOf("a.first"), success.data.map { it.packageName })
      assertTrue(world.v7.calls.isEmpty())
    }

  @Test
  fun `A reader that does not page gets a failure of the new services as an error`() =
    coScenario { scope ->
      m Given "new services that cannot be reached"
      val world = World(scope, catalogFailure = IOException("timeout"))

      m When "the results are asked for all at once"
      val result = world.repository.searchApp("clash").first()

      m Then "the result is the connection's failure, and v7 is not asked"
      val error = assertInstanceOf(SearchAppResult.Error::class.java, result)
      assertInstanceOf(IOException::class.java, error.error)
      assertTrue(world.v7.calls.isEmpty())
    }

  @Test
  fun `A cancelled read is not turned into an error`() = coScenario { scope ->
    m Given "new services whose read gets cancelled"
    val world = World(scope, catalogFailure = CancellationException("left the screen"))

    m When "the results are asked for all at once"
    val thrown = runCatching { world.repository.searchApp("clash").first() }.exceptionOrNull()

    m Then "the cancellation goes on its way"
    assertInstanceOf(CancellationException::class.java, thrown)
  }

  // Type-ahead

  @Test
  fun `Type-ahead is read from the new services`() = coScenario { scope ->
    m Given "new services that suggest two terms"
    val world = World(scope, suggestions = listOf("clash royale", "clash of clans"))

    m When "suggestions are asked for what was typed"
    val result = world.repository.getAutoCompleteSuggestions("cla").first()

    m Then "both come back from the new services"
    assertEquals(AutoCompleteResult.Success(listOf("clash royale", "clash of clans")), result)
    assertEquals(listOf("cla"), world.suggester.asked)
    assertTrue(world.v7.calls.isEmpty())
  }

  @Test
  fun `Type-ahead that fails reads as no suggestions`() = coScenario { scope ->
    m Given "new services whose suggestions are down"
    val world = World(scope, suggestFailure = http(502))

    m When "suggestions are asked for what was typed"
    val result = world.repository.getAutoCompleteSuggestions("cla").first()

    // Suggestions are a convenience: failing to read them must not get in the way of searching
    m Then "there are none, with no error and v7 left alone"
    assertEquals(AutoCompleteResult.Success(emptyList()), result)
    assertTrue(world.v7.calls.isEmpty())
  }

  @Test
  fun `Sent back to v7, type-ahead comes from v7`() = coScenario { scope ->
    m Given "search sent back to v7"
    val world = World(scope, flags = mapOf("v1_search" to false))

    m When "suggestions are asked for what was typed"
    val result = world.repository.getAutoCompleteSuggestions("cla").first()

    m Then "v7 answers and the new services are not asked"
    assertSame(world.v7.suggestions, result)
    assertTrue(world.suggester.asked.isEmpty())
  }

  // Popular searches

  @Test
  fun `The popular searches are the names of the top searched collection, in its order`() =
    coScenario { scope ->
      m Given "new services whose curator keeps three top searched apps, one with no name"
      val world = World(
        scope,
        topSearched = listOf("com.b" to "Bravo", "com.x" to " ", "com.a" to "Alpha"),
      )

      m When "the popular searches are read"
      val result = world.repository.getTopSearchedApps().first()

      m Then "the names that can be searched for come back, in the curator's order"
      assertEquals(PopularAppSearchResult.Success(listOf("Bravo", "Alpha")), result)
      assertEquals(listOf("top-searched"), world.curator.asked)
      assertTrue(world.v7.calls.isEmpty())
    }

  @Test
  fun `A catalog with no top searched collection has no popular searches`() =
    coScenario { scope ->
      m Given "new services whose curator has not saved the collection"
      val world = World(scope, collectionFailure = http(404))

      m When "the popular searches are read"
      val result = world.repository.getTopSearchedApps().first()

      m Then "there are none, with no error and v7 left alone"
      assertEquals(PopularAppSearchResult.Success(emptyList()), result)
      assertTrue(world.v7.calls.isEmpty())
    }

  @Test
  fun `Popular searches that cannot be read are an error the screen shows as none`() =
    coScenario { scope ->
      m Given "new services that cannot be reached"
      val world = World(scope, collectionFailure = IOException("timeout"))

      m When "the popular searches are read"
      val result = world.repository.getTopSearchedApps().first()

      m Then "the result is the failure, and v7 is not asked"
      val error = assertInstanceOf(PopularAppSearchResult.Error::class.java, result)
      assertInstanceOf(IOException::class.java, error.error)
      assertTrue(world.v7.calls.isEmpty())
    }

  @Test
  fun `Sent back to v7, the popular searches come from v7`() = coScenario { scope ->
    m Given "search sent back to v7"
    val world = World(scope, flags = mapOf("v1_search" to false))

    m When "the popular searches are read"
    val result = world.repository.getTopSearchedApps().first()

    m Then "v7 answers and the new services are not asked"
    assertSame(world.v7.popular, result)
    assertTrue(world.curator.asked.isEmpty())
  }

  // Popular apps

  @Test
  fun `The popular apps are the whole apps of the top searched collection, in its order`() =
    coScenario { scope ->
      m Given "new services whose curator keeps two top searched apps"
      val world = World(scope, topSearched = listOf("com.b" to "Bravo", "com.a" to "Alpha"))

      m When "the popular apps are read"
      val apps = world.repository.getPopularApps().first()

      m Then "both come back as apps of the new services, in the curator's order"
      assertEquals(listOf("com.b", "com.a"), apps.map { it.packageName })
      assertTrue(apps.all { it.origin == AppOrigin.DEVICE_API })
      assertEquals(listOf("top-searched"), world.curator.asked)
      m And "v7 is not asked"
      assertTrue(world.v7.calls.isEmpty())
    }

  @Test
  fun `Popular apps that cannot be read from the new services are none`() =
    coScenario { scope ->
      m Given "new services that cannot be reached"
      val world = World(scope, collectionFailure = IOException("timeout"))

      m When "the popular apps are read"
      val apps = world.repository.getPopularApps().first()

      m Then "there are none, and v7 is not asked"
      assertTrue(apps.isEmpty())
      assertTrue(world.v7.calls.isEmpty())
    }

  @Test
  fun `Sent back to v7, the popular apps come from v7`() = coScenario { scope ->
    m Given "search sent back to v7"
    val world = World(scope, flags = mapOf("v1_search" to false))

    m When "the popular apps are read"
    val apps = world.repository.getPopularApps().first()

    m Then "v7 answers and the new services are not asked"
    assertSame(world.v7.popularApps, apps)
    assertEquals(listOf("popular apps"), world.v7.calls)
    assertTrue(world.curator.asked.isEmpty())
  }

  // First apps, while typing

  @Test
  fun `The first apps while typing are the first results of the new services, limited`() =
    coScenario { scope ->
      m Given "new services whose first page holds four results and names a next one"
      val world = World(
        scope,
        pages = mapOf(null to page("a.one", "b.two", "c.three", "d.four", next = "cursor-2")),
      )

      m When "the first three apps of 'mob' are read"
      val apps = world.repository.searchFirstApps("mob", 3).first()

      m Then "they are the first three of the first page, asked for three, with no cursor"
      assertEquals(listOf("a.one", "b.two", "c.three"), apps.map { it.packageName })
      assertEquals(listOf("mob" to null), world.catalog.searches)
      assertEquals(listOf<Int?>(3), world.catalog.limits)
      m And "they are apps of the new services, with v7 left alone"
      assertTrue(apps.all { it.origin == AppOrigin.DEVICE_API })
      assertTrue(world.v7.calls.isEmpty())
    }

  @Test
  fun `First apps that cannot be read from the new services are none`() = coScenario { scope ->
    m Given "new services that cannot be reached"
    val world = World(scope, catalogFailure = IOException("timeout"))

    m When "the first apps of 'mob' are read"
    val apps = world.repository.searchFirstApps("mob", 3).first()

    m Then "there are none, and v7 is not asked"
    assertTrue(apps.isEmpty())
    assertTrue(world.v7.calls.isEmpty())
  }

  @Test
  fun `Sent back to v7, the first apps come from v7`() = coScenario { scope ->
    m Given "search sent back to v7"
    val world = World(scope, flags = mapOf("v1_search" to false))

    m When "the first three apps of 'mob' are read"
    val apps = world.repository.searchFirstApps("mob", 3).first()

    m Then "v7 answers them, asked with the same limit, and the new services are not asked"
    assertSame(world.v7.firstApps, apps)
    assertEquals(listOf("first:mob:3"), world.v7.calls)
    assertTrue(world.catalog.searches.isEmpty())
  }

  // History

  @Test
  fun `What was searched before is kept on the device, wherever search reads from`() =
    coScenario { scope ->
      m Given "one build reading the new services and one sent back to v7"
      val worlds = listOf(World(scope), World(scope, flags = mapOf("v1_search" to false)))

      m When "each adds a search to the history, reads it and removes one"
      val histories = worlds.map { world ->
        world.repository.addAppToSearchHistory("clash")
        world.repository.removeAppFromSearchHistory("candy")
        world.repository.getSearchHistory().first()
      }

      m Then "the history of the device answered both, and nothing else was asked"
      worlds.forEach {
        assertEquals(listOf("history+clash", "history-candy", "history"), it.v7.calls)
        assertTrue(it.catalog.searches.isEmpty())
      }
      assertEquals(listOf(listOf("kept"), listOf("kept")), histories)
    }

  @Test
  fun `A build told to read search from the new services does, without the config`() =
    coScenario { scope ->
      m Given "a build made to read the app view and search from the new services"
      val world = World(
        scope,
        flags = mapOf("v1_search" to false, "v1_appview" to false),
        forced = setOf(Surface.SEARCH, Surface.APP_VIEW),
        pages = mapOf(null to page("a.first")),
      )

      m When "the results are asked for"
      val pager = world.repository.searchPager("clash")

      m Then "they are paged from the new services"
      assertNotNull(pager)
      assertEquals(listOf("a.first"), pager?.next()?.items?.map { it.packageName })
    }

  private fun page(vararg packages: String, next: String? = null) = SearchResponse(
    items = packages.map { AppSummaryResponse(packageName = it, name = it) },
    nextCursor = next,
  )

  private fun http(status: Int) = HttpException(
    Response.error<Any>(status, "{}".toResponseBody("application/problem+json".toMediaType()))
  )

  /** A direct build with its catalog, its suggestions, its curator, its v7 and its config. */
  private class World(
    scope: TestScope,
    flags: Map<String, Boolean> = emptyMap(),
    forced: Set<Surface>? = null,
    pages: Map<String?, SearchResponse> = emptyMap(),
    catalogFailure: Throwable? = null,
    suggestions: List<String> = emptyList(),
    suggestFailure: Throwable? = null,
    topSearched: List<Pair<String, String>> = emptyList(),
    collectionFailure: Throwable? = null,
  ) {
    val catalog = Catalog(pages, catalogFailure)
    val suggester = Suggester(suggestions, suggestFailure)
    val curator = Curator(topSearched, collectionFailure)
    val v7 = V7()
    private val dispatcher = StandardTestDispatcher(scope.testScheduler)
    val repository = SwitchedSearchRepository(
      v7 = v7,
      apps = DeviceApiAppsDataSource(
        api = catalog,
        variant = CatalogVariant.AptoideGames,
        storeName = "a-store",
        campaignRepository = null,
        deviceProfile = {
          DeviceProfile(sdk = 34, abis = listOf("arm64-v8a"), tv = false, density = 480)
        },
        locale = { null },
        dispatcher = dispatcher,
      ),
      suggestions = DeviceApiSuggestDataSource(
        api = suggester,
        variant = CatalogVariant.AptoideGames,
        dispatcher = dispatcher,
      ),
      collections = DeviceApiCollectionsDataSource(
        api = curator,
        variant = CatalogVariant.AptoideGames,
        storeName = "a-store",
        campaignRepository = null,
        locale = { null },
        dispatcher = dispatcher,
      ),
      surfaces = SurfaceBackend(
        object : FeatureFlags {
          override suspend fun getFlag(key: String, default: Boolean) = flags[key] ?: default
        },
        forced = forced,
      ),
    )
  }

  private class Catalog(
    private val pages: Map<String?, SearchResponse>,
    private val failure: Throwable?,
  ) : AppsApi by notFaked() {
    val searches = mutableListOf<Pair<String?, String?>>()
    val limits = mutableListOf<Int?>()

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
      searches += q to cursor
      limits += limit
      failure?.let { throw it }
      return pages[cursor] ?: SearchResponse(items = emptyList())
    }
  }

  private class Suggester(
    private val terms: List<String>,
    private val failure: Throwable?,
  ) : SearchApi {
    val asked = mutableListOf<String>()

    override suspend fun suggest(q: String, limit: Int?, variant: String?): SuggestResponse {
      asked += q
      failure?.let { throw it }
      return SuggestResponse(suggestions = terms.map { SuggestionResponse(term = it) })
    }
  }

  private class Curator(
    private val apps: List<Pair<String, String>>,
    private val failure: Throwable?,
  ) : CollectionsApi {
    val asked = mutableListOf<String>()

    override suspend fun getCollection(
      slug: String,
      cursor: String?,
      limit: Int?,
      locale: String?,
      variant: String?,
      country: String?,
      refresh: Int?,
    ): CollectionResponse {
      asked += slug
      failure?.let { throw it }
      return CollectionResponse(
        slug = slug,
        items = apps.map { (packageName, name) ->
          AppSummaryResponse(packageName = packageName, name = name)
        },
      )
    }
  }

  private class V7 : SearchRepository {
    val results = SearchAppResult.Success(listOf(randomApp.copy(packageName = "v7.app")))
    val suggestions = AutoCompleteResult.Success(listOf("from v7"))
    val popular = PopularAppSearchResult.Success(listOf("popular on v7"))
    val popularApps = listOf(randomApp.copy(packageName = "v7.popular"))
    val firstApps = listOf(randomApp.copy(packageName = "v7.first"))
    val calls = mutableListOf<String>()

    override fun searchApp(keyword: String): Flow<SearchAppResult> {
      calls += "search:$keyword"
      return flowOf(results)
    }

    override fun getAutoCompleteSuggestions(keyword: String): Flow<AutoCompleteResult> {
      calls += "suggest:$keyword"
      return flowOf(suggestions)
    }

    override fun getTopSearchedApps(): Flow<PopularAppSearchResult> {
      calls += "top"
      return flowOf(popular)
    }

    override fun getPopularApps(): Flow<List<App>> {
      calls += "popular apps"
      return flowOf(popularApps)
    }

    override fun searchFirstApps(keyword: String, limit: Int): Flow<List<App>> {
      calls += "first:$keyword:$limit"
      return flowOf(firstApps)
    }

    override fun getSearchHistory(): Flow<List<String>> {
      calls += "history"
      return flowOf(listOf("kept"))
    }

    override suspend fun addAppToSearchHistory(appName: String) {
      calls += "history+$appName"
    }

    override suspend fun removeAppFromSearchHistory(appName: String) {
      calls += "history-$appName"
    }
  }
}
