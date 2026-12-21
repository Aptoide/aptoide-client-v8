package cm.aptoide.pt.feature_apps.data.deviceapi

import cm.aptoide.pt.device_api.catalog.CatalogVariant
import cm.aptoide.pt.device_api.error.DeviceApiException
import cm.aptoide.pt.device_api.generated.api.AppsApi
import cm.aptoide.pt.device_api.network.DeviceProfile
import cm.aptoide.pt.device_api.paging.Pager
import cm.aptoide.pt.test.gherkin.coScenario
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import okhttp3.HttpUrl
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory

/**
 * The data source down to the wire, through the generated interface and the same Retrofit and
 * Gson stack as the app. The other tests of the data source check what it hands to a fake;
 * these pin exactly what a server receives, parameter by parameter, so that nothing can be
 * added to or dropped from a request unnoticed.
 */
@ExperimentalCoroutinesApi
internal class DeviceApiAppsDataSourceWireTest {

  private val server = MockWebServer()

  private val device = mapOf(
    "sdk" to "34",
    "abi" to "arm64-v8a,armeabi-v7a",
    "tv" to "false",
    "density" to "480",
  )

  // What every read of the google-certified catalog in Portuguese carries
  private val always = device + mapOf("variant" to "google-certified", "locale" to "pt-PT")

  @BeforeEach
  fun setUp() = server.start()

  @AfterEach
  fun tearDown() = server.shutdown()

  @Test
  fun `Browsing a category asks the listing for it, sorted, within the catalog`() =
    coScenario { scope ->
      m Given "a service that answers a page of two apps"
      server.enqueue(page("com.a", "com.b"))

      m When "a category is browsed by latest, nine at a time"
      val apps = dataSource(scope).browse(category = "action", sort = "latest", limit = 9)

      m Then "the listing receives exactly the category, the sort and the size"
      val url = server.takeRequest().requestUrl!!
      assertEquals("/android/v1/apps", url.encodedPath)
      assertEquals(
        always + mapOf("category" to "action", "sort" to "latest", "limit" to "9"),
        url.sent(),
      )
      m And "the apps come back in order"
      assertEquals(listOf("com.a", "com.b"), apps.map { it.packageName })
    }

  @Test
  fun `A pull to refresh adds the refresh mark and nothing else`() = coScenario { scope ->
    m Given "a service that answers a page"
    server.enqueue(page("com.a"))

    m When "a category is browsed as a refresh"
    dataSource(scope).browse(category = "games", refresh = true)

    m Then "the listing receives the mark, with the default sort and no size"
    assertEquals(
      always + mapOf("category" to "games", "sort" to "downloads", "refresh" to "1"),
      server.takeRequest().requestUrl!!.sent(),
    )
  }

  @Test
  fun `Searching asks the listing for the query alone, within the catalog`() =
    coScenario { scope ->
      m Given "a service that answers a page"
      server.enqueue(page("com.a"))

      m When "a query is searched"
      dataSource(scope).search(query = "subway surf")

      m Then "the listing receives the query, and no category, sort or size"
      val url = server.takeRequest().requestUrl!!
      assertEquals("/android/v1/apps", url.encodedPath)
      assertEquals(always + mapOf("q" to "subway surf"), url.sent())
    }

  @Test
  fun `The detail of an app is asked by its package, within the catalog`() = coScenario { scope ->
    m Given "a service that answers a detail"
    server.enqueue(MockResponse().setBody("""{"package_name":"com.a","name":"A"}"""))

    m When "the detail of a package is read"
    val app = dataSource(scope).detail("com.a")

    m Then "the package is in the path and nothing but what every read carries in the query"
    val url = server.takeRequest().requestUrl!!
    assertEquals("/android/v1/apps/com.a", url.encodedPath)
    assertEquals(always, url.sent())
    assertEquals("A", app.name)
  }

  @Test
  fun `Related apps are asked under the app, within the catalog`() = coScenario { scope ->
    m Given "a service that answers related apps"
    server.enqueue(MockResponse().setBody("""{"items":[{"package_name":"com.b"}]}"""))

    m When "the apps related to a package are read, six at most"
    val related = dataSource(scope).related("com.a", limit = 6)

    m Then "the route is under the package, with the size"
    val url = server.takeRequest().requestUrl!!
    assertEquals("/android/v1/apps/com.a/related", url.encodedPath)
    assertEquals(always + mapOf("limit" to "6"), url.sent())
    assertEquals(listOf("com.b"), related.map { it.packageName })
  }

  @Test
  fun `A build that reads the whole catalog sends no variant on any read`() =
    coScenario { scope ->
      m Given "a data source of the whole catalog, as Vanilla reads it"
      val dataSource = dataSource(scope, variant = CatalogVariant.Whole)
      server.enqueue(page("com.a"))
      server.enqueue(page("com.a"))
      server.enqueue(MockResponse().setBody("""{"package_name":"com.a"}"""))
      server.enqueue(MockResponse().setBody("""{"items":[]}"""))

      m When "it browses, searches, reads a detail and reads related apps"
      dataSource.browse(category = "games")
      dataSource.search(query = "a")
      dataSource.detail("com.a")
      dataSource.related("com.a")

      m Then "no request names a variant, not even an empty one"
      val names = List(4) { server.takeRequest().requestUrl!!.queryParameterNames }
      assertEquals(listOf(false, false, false, false), names.map { "variant" in it })
      m And "each still carries the language and the device"
      assertEquals(
        listOf(true, true, true, true),
        names.map { it.containsAll(device.keys + "locale") },
      )
    }

  @Test
  fun `Aptoide Games reads its own catalog on every read`() = coScenario { scope ->
    m Given "a data source of the Aptoide Games catalog"
    val dataSource = dataSource(scope, variant = CatalogVariant.AptoideGames)
    server.enqueue(page("com.a"))
    server.enqueue(page("com.a"))
    server.enqueue(MockResponse().setBody("""{"package_name":"com.a"}"""))
    server.enqueue(MockResponse().setBody("""{"items":[]}"""))

    m When "it browses, searches, reads a detail and reads related apps"
    dataSource.browse(category = "games")
    dataSource.search(query = "a")
    dataSource.detail("com.a")
    dataSource.related("com.a")

    m Then "every request names that catalog in its query, and none in a header"
    val requests = List(4) { server.takeRequest() }
    assertEquals(
      List(4) { "aptoide-games" },
      requests.map { it.requestUrl!!.queryParameter("variant") },
    )
    assertEquals(List(4) { null }, requests.map { it.getHeader("X-Aptoide-Variant") })
  }

  @Test
  fun `Without a language no locale is sent`() = coScenario { scope ->
    m Given "a device whose language cannot be told"
    val dataSource = dataSource(scope, locale = null)
    server.enqueue(page("com.a"))
    server.enqueue(MockResponse().setBody("""{"package_name":"com.a"}"""))

    m When "it browses and reads a detail"
    dataSource.browse(category = "games")
    dataSource.detail("com.a")

    m Then "neither request names a locale, and the service answers in its default language"
    val names = List(2) { server.takeRequest().requestUrl!!.queryParameterNames }
    assertEquals(listOf(false, false), names.map { "locale" in it })
  }

  @Test
  fun `The language is read anew on each request`() = coScenario { scope ->
    m Given "a device whose language changes between two reads"
    var language = "pt-PT"
    val dataSource = dataSource(scope, localeProvider = { language })
    server.enqueue(page("com.a"))
    server.enqueue(page("com.a"))

    m When "it searches before and after the change"
    dataSource.search(query = "a")
    language = "ja-JP"
    dataSource.search(query = "a")

    m Then "each request carries the language of its moment"
    assertEquals(
      listOf("pt-PT", "ja-JP"),
      List(2) { server.takeRequest().requestUrl!!.queryParameter("locale") },
    )
  }

  @Test
  fun `A page of a category carries the cursor for the one after it`() = coScenario { scope ->
    m Given "a service that answers a page and where the next one starts"
    server.enqueue(page("com.a", "com.b", nextCursor = "eyJvIjoyfQ.c2ln"))

    m When "the first page of a category is read"
    val page = dataSource(scope).browsePage(category = "games", limit = 2)

    m Then "no cursor was sent"
    assertNull(server.takeRequest().requestUrl!!.queryParameter("cursor"))
    m And "the page holds its apps and the cursor as it was served"
    assertEquals(listOf("com.a", "com.b"), page.items.map { it.packageName })
    assertEquals("eyJvIjoyfQ.c2ln", page.nextCursor)
  }

  @Test
  fun `The page after is asked for with the cursor as it was served`() = coScenario { scope ->
    m Given "a service that answers the last page"
    server.enqueue(page("com.c"))

    m When "a page of a category is read from a cursor, as a refresh never is"
    val page = dataSource(scope).browsePage(
      category = "games",
      sort = "trending",
      cursor = "eyJvIjoyfQ.c2ln",
      limit = 2,
    )

    m Then "the listing receives the cursor untouched, with the same category, sort and size"
    assertEquals(
      always + mapOf(
        "category" to "games",
        "sort" to "trending",
        "limit" to "2",
        "cursor" to "eyJvIjoyfQ.c2ln",
      ),
      server.takeRequest().requestUrl!!.sent(),
    )
    m And "it is the last page"
    assertEquals(listOf("com.c"), page.items.map { it.packageName })
    assertNull(page.nextCursor)
  }

  @Test
  fun `Search results come in pages too`() = coScenario { scope ->
    m Given "a service that answers a page of results"
    server.enqueue(page("com.b", nextCursor = "next"))

    m When "a page of a search is read from a cursor"
    val page = dataSource(scope).searchPage(query = "subway", cursor = "c1", limit = 10)

    m Then "the listing receives the query, the cursor and the size"
    assertEquals(
      always + mapOf("q" to "subway", "cursor" to "c1", "limit" to "10"),
      server.takeRequest().requestUrl!!.sent(),
    )
    assertEquals("next", page.nextCursor)
  }

  @Test
  fun `A cursor the service refuses starts the listing over`() = coScenario { scope ->
    m Given "a service that gives a cursor, refuses it, and then answers the first page again"
    server.enqueue(page("com.a", nextCursor = "stale"))
    server.enqueue(
      MockResponse()
        .setResponseCode(422)
        .setHeader("Content-Type", "application/problem+json")
        .setBody(
          """
            {"type":"about:blank","title":"Unprocessable Content","status":422,
             "detail":"cursor is not a token issued by this API"}
          """
        )
    )
    server.enqueue(page("com.new", nextCursor = "fresh"))
    val dataSource = dataSource(scope)
    val pager = Pager { cursor -> dataSource.browsePage(category = "games", cursor = cursor) }

    m When "two pages are read"
    pager.next()
    val second = pager.next()

    m Then "the cursor was tried, and then the first page asked for again"
    assertEquals(
      listOf(null, "stale", null),
      List(3) { server.takeRequest().requestUrl!!.queryParameter("cursor") },
    )
    m And "what comes back replaces what was shown"
    assertEquals(true, second?.restarted)
    assertEquals(listOf("com.new"), second?.items?.map { it.packageName })
  }

  @Test
  fun `A refusal on the wire reaches the caller typed`() = coScenario { scope ->
    m Given "a service that says the app was removed, with the reason"
    server.enqueue(
      MockResponse()
        .setResponseCode(410)
        .setHeader("Content-Type", "application/problem+json")
        .setBody("""{"title":"Gone","status":410,"detail":"Removed at the owner's request."}""")
    )

    m When "its detail is read"
    val failure = runCatching { dataSource(scope).detail("com.gone") }.exceptionOrNull()

    m Then "the failure is the removal, with the reason to show"
    val removed = assertInstanceOf(DeviceApiException.Removed::class.java, failure)
    assertEquals("Removed at the owner's request.", removed.reason)
  }

  private fun page(vararg packages: String, nextCursor: String? = null) = MockResponse().setBody(
    packages.joinToString(
      prefix = """{"items":[""",
      postfix = "]" + (nextCursor?.let { ""","next_cursor":"$it"""" } ?: "") + "}",
    ) { """{"package_name":"$it"}""" }
  )

  private fun HttpUrl.sent(): Map<String, String?> =
    queryParameterNames.associateWith { queryParameter(it) }

  private fun dataSource(
    scope: TestScope,
    variant: CatalogVariant = CatalogVariant.GoogleCertified,
    locale: String? = "pt-PT",
    localeProvider: () -> String? = { locale },
  ) = DeviceApiAppsDataSource(
    api = Retrofit.Builder()
      .baseUrl(server.url("/"))
      .addConverterFactory(GsonConverterFactory.create())
      .build()
      .create(AppsApi::class.java),
    variant = variant,
    storeName = "a-store",
    campaignRepository = null,
    deviceProfile = {
      DeviceProfile(
        sdk = 34,
        abis = listOf("arm64-v8a", "armeabi-v7a"),
        tv = false,
        density = 480,
      )
    },
    locale = localeProvider,
    dispatcher = StandardTestDispatcher(scope.testScheduler),
  )
  @Test
  fun `A refresh marks the first page only`() = coScenario { scope ->
    m Given "a list that is refreshed and then read on, page after page"
    server.enqueue(page("com.a", nextCursor = "c1"))
    server.enqueue(page("com.b"))
    val dataSource = dataSource(scope)
    val pager = Pager { cursor ->
      dataSource.browsePage(category = "games", cursor = cursor, refresh = true)
    }

    m When "two pages are read"
    pager.next()
    pager.next()

    // The mark makes the service skip its cache: right for what the user pulled to see again,
    // wasteful for every page they then scroll to
    m Then "the first request carries the mark and the second does not"
    assertEquals(
      listOf("1", null),
      List(2) { server.takeRequest().requestUrl!!.queryParameter("refresh") },
    )
  }

}
