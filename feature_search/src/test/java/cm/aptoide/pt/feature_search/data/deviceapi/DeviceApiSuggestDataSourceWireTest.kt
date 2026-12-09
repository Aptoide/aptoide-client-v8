package cm.aptoide.pt.feature_search.data.deviceapi

import cm.aptoide.pt.device_api.catalog.CatalogVariant
import cm.aptoide.pt.device_api.generated.api.SearchApi
import cm.aptoide.pt.test.gherkin.coScenario
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory

/**
 * The data source down to the wire, through the generated interface and the same Retrofit and
 * Gson stack as the app: exactly what a server receives.
 */
@ExperimentalCoroutinesApi
internal class DeviceApiSuggestDataSourceWireTest {

  private val server = MockWebServer()

  @BeforeEach
  fun setUp() = server.start()

  @AfterEach
  fun tearDown() = server.shutdown()

  @Test
  fun `Suggestions are asked with what was typed and the catalog, and nothing else`() =
    coScenario { scope ->
      m Given "a service that suggests two terms"
      server.enqueue(
        MockResponse().setBody("""{"suggestions":[{"term":"subway surfers"},{"term":"subway"}]}""")
      )
      val dataSource = DeviceApiSuggestDataSource(
        api = Retrofit.Builder()
          .baseUrl(server.url("/"))
          .addConverterFactory(GsonConverterFactory.create())
          .build()
          .create(SearchApi::class.java),
        variant = CatalogVariant.GoogleCertified,
        dispatcher = StandardTestDispatcher(scope.testScheduler),
      )

      m When "suggestions are read for what was typed"
      val terms = dataSource.suggest(query = "subw")

      m Then "the route receives the text and the catalog, and no size of the client's choosing"
      val url = server.takeRequest().requestUrl!!
      assertEquals("/android/v1/search/suggest", url.encodedPath)
      assertEquals(
        mapOf("q" to "subw", "variant" to "google-certified"),
        url.queryParameterNames.associateWith { url.queryParameter(it) },
      )
      m And "the terms come back in order"
      assertEquals(listOf("subway surfers", "subway"), terms)
    }
  @Test
  fun `A build that reads the whole catalog asks with what was typed alone`() =
    coScenario { scope ->
      m Given "a service that suggests nothing"
      server.enqueue(MockResponse().setBody("""{"suggestions":[]}"""))
      val dataSource = DeviceApiSuggestDataSource(
        api = Retrofit.Builder()
          .baseUrl(server.url("/"))
          .addConverterFactory(GsonConverterFactory.create())
          .build()
          .create(SearchApi::class.java),
        variant = CatalogVariant.Whole,
        dispatcher = StandardTestDispatcher(scope.testScheduler),
      )

      m When "suggestions are read, as Vanilla reads them"
      dataSource.suggest(query = "subw")

      // The route takes no language: a suggestion is what people typed, in no one's words
      m Then "the route receives the text, and neither a variant nor a locale"
      assertEquals(setOf("q"), server.takeRequest().requestUrl!!.queryParameterNames)
    }

}
