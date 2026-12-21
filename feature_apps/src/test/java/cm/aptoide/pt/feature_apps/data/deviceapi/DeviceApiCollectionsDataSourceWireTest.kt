package cm.aptoide.pt.feature_apps.data.deviceapi

import cm.aptoide.pt.device_api.catalog.CatalogVariant
import cm.aptoide.pt.device_api.error.DeviceApiException
import cm.aptoide.pt.device_api.generated.api.CollectionsApi
import cm.aptoide.pt.feature_apps.domain.AppOrigin
import cm.aptoide.pt.feature_campaigns.CampaignRepository
import cm.aptoide.pt.test.gherkin.coScenario
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import okhttp3.HttpUrl
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.SocketPolicy
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.io.IOException

/**
 * A curated collection of apps, down to the wire: through the generated interface and the
 * same Retrofit and Gson stack as the app.
 */
@ExperimentalCoroutinesApi
internal class DeviceApiCollectionsDataSourceWireTest {

  private val server = MockWebServer()

  @BeforeEach
  fun setUp() = server.start()

  @AfterEach
  fun tearDown() = server.shutdown()

  @Test
  fun `A collection is read by its own route, within the catalog and in the app's language`() =
    coScenario { scope ->
      m Given "a service that holds the collection"
      server.enqueue(collection("com.a", "com.b"))

      m When "the collection is read"
      dataSource(scope).apps(slug = "top-searched")

      m Then "its route is asked for the catalog and the language, and nothing else"
      val request = server.takeRequest()
      val url = request.requestUrl!!
      assertEquals("/android/v1/collections/top-searched", url.encodedPath)
      assertEquals(mapOf("variant" to "aptoide-games", "locale" to "pt-PT"), url.sent())
      m And "no header names the catalog"
      assertNull(request.getHeader("X-Aptoide-Variant"))
    }

  @Test
  fun `The whole catalog and the default language are asked for by naming neither`() =
    coScenario { scope ->
      m Given "a build of the whole catalog, in a language the device does not tell"
      server.enqueue(collection("com.a"))

      m When "the collection is read"
      dataSource(scope, variant = CatalogVariant.Whole, locale = null)
        .apps(slug = "top-searched")

      m Then "the route is asked with no parameter at all"
      assertNull(server.takeRequest().requestUrl!!.encodedQuery)
    }

  @Test
  fun `A collection read anew asks the service for a fresh one`() = coScenario { scope ->
    m Given "a service that holds the collection"
    server.enqueue(collection("com.a"))
    server.enqueue(collection("com.a"))

    m When "it is read, and then read anew"
    dataSource(scope).apps(slug = "top-searched")
    dataSource(scope).apps(slug = "top-searched", refresh = true)

    m Then "only the second read asks the service to answer past what it keeps ready"
    val asked = List(2) { server.takeRequest().requestUrl!!.queryParameter("refresh") }
    assertEquals(listOf(null, "1"), asked)
  }

  @Test
  fun `A size is passed on when one is asked for`() = coScenario { scope ->
    m Given "a service that holds the collection"
    server.enqueue(collection("com.a"))

    m When "its first nine apps are read"
    dataSource(scope).apps(slug = "top-searched", limit = 9)

    m Then "the size is asked for"
    assertEquals("9", server.takeRequest().requestUrl!!.queryParameter("limit"))
  }

  @Test
  fun `A size the service would refuse is brought within what it accepts`() =
    coScenario { scope ->
      m Given "a service that serves between one and a hundred apps a page"
      server.enqueue(collection("com.a"))
      server.enqueue(collection("com.a"))

      m When "five hundred apps are asked for, and then none"
      dataSource(scope).apps(slug = "top-searched", limit = 500)
      dataSource(scope).apps(slug = "top-searched", limit = 0)

      m Then "a hundred and one are asked for"
      val sizes = List(2) { server.takeRequest().requestUrl!!.queryParameter("limit") }
      assertEquals(listOf("100", "1"), sizes)
    }

  @Test
  fun `The apps come back in the curator's order, as apps of the new services`() =
    coScenario { scope ->
      m Given "a collection of three apps, one of which names no package"
      server.enqueue(
        MockResponse().setBody(
          """{"slug":"top-searched","title":"Top","items":[""" +
            """{"package_name":"com.b","name":"Bravo"},""" +
            """{"name":"Nameless"},""" +
            """{"package_name":"com.a","name":"Alpha"}]}"""
        )
      )

      m When "the collection is read"
      val apps = dataSource(scope).apps(slug = "top-searched")

      m Then "the two that can be told apart come back, in the order served"
      assertEquals(
        listOf("com.b" to "Bravo", "com.a" to "Alpha"),
        apps.map { it.packageName to it.name },
      )
      assertTrue(apps.all { it.origin == AppOrigin.DEVICE_API })
    }

  @Test
  fun `A collection with nothing in it is an empty list`() = coScenario { scope ->
    m Given "a collection the curator left empty, and one served without its list"
    server.enqueue(MockResponse().setBody("""{"slug":"top-searched","items":[]}"""))
    server.enqueue(MockResponse().setBody("""{"slug":"top-searched"}"""))

    m When "each is read"
    val empty = dataSource(scope).apps(slug = "top-searched")
    val missing = dataSource(scope).apps(slug = "top-searched")

    m Then "both are empty"
    assertEquals(emptyList<String>(), empty.map { it.packageName })
    assertEquals(emptyList<String>(), missing.map { it.packageName })
  }

  @Test
  fun `A collection the catalog does not hold is an empty list, not a failure`() =
    coScenario { scope ->
      // A collection exists once a curator saves it: until then the service answers 404
      m Given "a service whose catalog has no such collection"
      server.enqueue(
        MockResponse()
          .setResponseCode(404)
          .setHeader("Content-Type", "application/problem+json")
          .setBody(
            """{"type":"about:blank","title":"Not Found","status":404,""" +
              """"detail":"Collection 'top-searched' is not available."}"""
          )
      )

      m When "the collection is read"
      val apps = dataSource(scope).apps(slug = "top-searched")

      m Then "it is empty"
      assertTrue(apps.isEmpty())
    }

  @Test
  fun `A service that fails reaches the caller as its failure`() = coScenario { scope ->
    m Given "a service that cannot answer"
    server.enqueue(MockResponse().setResponseCode(502))

    m When "the collection is read"
    val failure = runCatching { dataSource(scope).apps(slug = "top-searched") }.exceptionOrNull()

    m Then "it fails as the service's failure, with its status"
    assertInstanceOf(DeviceApiException::class.java, failure)
    assertEquals(502, (failure as DeviceApiException).statusCode)
  }

  @Test
  fun `A connection that drops reaches the caller as it is`() = coScenario { scope ->
    m Given "a service that hangs up"
    server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AT_START))

    m When "the collection is read"
    val failure = runCatching { dataSource(scope).apps(slug = "top-searched") }.exceptionOrNull()

    m Then "the failure is the connection's"
    assertInstanceOf(IOException::class.java, failure)
  }

  @Test
  fun `An app of a collection carries the attribution calls sent with it`() =
    coScenario { scope ->
      m Given "a collection whose one app the service tracks, as it writes it on the wire"
      server.enqueue(
        MockResponse().setBody(
          """{"slug":"top-searched","items":[{"package_name":"com.a","tracking_urls":{
            "impression":[],"click":[],
            "download":[{"name":"aptoide-mmp","url":"https://mmp.test/d?oemid={{OEMID}}"}]
          }}]}"""
        )
      )
      val calls = RecordedCalls()

      m When "the collection is read and its app reports a download"
      dataSource(scope, campaignRepository = calls).apps(slug = "top-searched").single()
        .campaigns!!.sendDownloadEvent(
          type = "aptoide-mmp",
          toReplace = mapOf("{{OEMID}}" to "1"),
        )

      m Then "the url sent is called, its OEM id filled"
      assertEquals(listOf("https://mmp.test/d?oemid=1"), calls.made)
    }

  private fun collection(vararg packages: String) = MockResponse().setBody(
    packages.joinToString(prefix = """{"slug":"top-searched","items":[""", postfix = "]}") {
      """{"package_name":"$it"}"""
    }
  )

  private fun HttpUrl.sent(): Map<String, String?> =
    queryParameterNames.associateWith { queryParameter(it) }

  private fun dataSource(
    scope: TestScope,
    variant: CatalogVariant = CatalogVariant.AptoideGames,
    locale: String? = "pt-PT",
    campaignRepository: CampaignRepository? = null,
  ) = DeviceApiCollectionsDataSource(
    api = Retrofit.Builder()
      .baseUrl(server.url("/"))
      .addConverterFactory(GsonConverterFactory.create())
      .build()
      .create(CollectionsApi::class.java),
    variant = variant,
    storeName = "a-store",
    campaignRepository = campaignRepository,
    locale = { locale },
    dispatcher = StandardTestDispatcher(scope.testScheduler),
  )
}
