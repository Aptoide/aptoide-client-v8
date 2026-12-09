package cm.aptoide.pt.feature_apps.data.deviceapi

import cm.aptoide.pt.device_api.error.DeviceApiException
import cm.aptoide.pt.device_api.generated.api.AppsApi
import cm.aptoide.pt.device_api.network.DeviceProfile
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

      m Then "the listing receives exactly the category, the sort, the size and the catalog"
      val url = server.takeRequest().requestUrl!!
      assertEquals("/android/v1/apps", url.encodedPath)
      assertEquals(
        device + mapOf(
          "category" to "action",
          "sort" to "latest",
          "limit" to "9",
          "variant" to "google-certified",
        ),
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
      device + mapOf(
        "category" to "games",
        "sort" to "downloads",
        "variant" to "google-certified",
        "refresh" to "1",
      ),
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

      m Then "the listing receives the query and the catalog, and no category, sort or size"
      val url = server.takeRequest().requestUrl!!
      assertEquals("/android/v1/apps", url.encodedPath)
      assertEquals(
        device + mapOf("q" to "subway surf", "variant" to "google-certified"),
        url.sent(),
      )
    }

  @Test
  fun `The detail of an app is asked by its package, within the catalog`() = coScenario { scope ->
    m Given "a service that answers a detail"
    server.enqueue(MockResponse().setBody("""{"package_name":"com.a","name":"A"}"""))

    m When "the detail of a package is read"
    val app = dataSource(scope).detail("com.a")

    m Then "the package is in the path and the catalog in the query"
    val url = server.takeRequest().requestUrl!!
    assertEquals("/android/v1/apps/com.a", url.encodedPath)
    assertEquals(device + mapOf("variant" to "google-certified"), url.sent())
    assertEquals("A", app.name)
  }

  @Test
  fun `Related apps are asked under the app, within the catalog`() = coScenario { scope ->
    m Given "a service that answers related apps"
    server.enqueue(MockResponse().setBody("""{"items":[{"package_name":"com.b"}]}"""))

    m When "the apps related to a package are read, six at most"
    val related = dataSource(scope).related("com.a", limit = 6)

    m Then "the route is under the package, with the size and the catalog"
    val url = server.takeRequest().requestUrl!!
    assertEquals("/android/v1/apps/com.a/related", url.encodedPath)
    assertEquals(device + mapOf("limit" to "6", "variant" to "google-certified"), url.sent())
    assertEquals(listOf("com.b"), related.map { it.packageName })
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

  private fun page(vararg packages: String) = MockResponse().setBody(
    packages.joinToString(prefix = """{"items":[""", postfix = "]}") {
      """{"package_name":"$it"}"""
    }
  )

  private fun HttpUrl.sent(): Map<String, String?> =
    queryParameterNames.associateWith { queryParameter(it) }

  private fun dataSource(scope: TestScope) = DeviceApiAppsDataSource(
    api = Retrofit.Builder()
      .baseUrl(server.url("/"))
      .addConverterFactory(GsonConverterFactory.create())
      .build()
      .create(AppsApi::class.java),
    variant = "google-certified",
    storeName = "a-store",
    deviceProfile = {
      DeviceProfile(
        sdk = 34,
        abis = listOf("arm64-v8a", "armeabi-v7a"),
        tv = false,
        density = 480,
      )
    },
    dispatcher = StandardTestDispatcher(scope.testScheduler),
  )
}
