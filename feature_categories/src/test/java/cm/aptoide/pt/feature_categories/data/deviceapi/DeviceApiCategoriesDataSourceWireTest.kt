package cm.aptoide.pt.feature_categories.data.deviceapi

import cm.aptoide.pt.device_api.catalog.CatalogVariant
import cm.aptoide.pt.device_api.generated.api.CategoriesApi
import cm.aptoide.pt.test.gherkin.coScenario
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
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
internal class DeviceApiCategoriesDataSourceWireTest {

  private val server = MockWebServer()

  @BeforeEach
  fun setUp() = server.start()

  @AfterEach
  fun tearDown() = server.shutdown()

  @Test
  fun `The categories are asked with the catalog and the language, and nothing else`() =
    coScenario { scope ->
      m Given "a service that answers an app category and a game category"
      server.enqueue(categories())

      m When "the game categories of a catalog are read in Portuguese"
      val categories = dataSource(scope, CatalogVariant.GoogleCertified, locale = "pt-PT")
        .categories(parent = "games")

      // The service counts the apps of the catalog it is given and hides empty categories,
      // and titles each category in the language it is asked for
      m Then "the route receives the catalog and the language, and no other parameter"
      val url = server.takeRequest().requestUrl!!
      assertEquals("/android/v1/categories", url.encodedPath)
      assertEquals(
        mapOf("variant" to "google-certified", "locale" to "pt-PT"),
        url.queryParameterNames.associateWith { url.queryParameter(it) },
      )
      m And "the answer is read"
      assertEquals(listOf("games/action" to "Action"), categories.map { it.name to it.title })
    }

  @Test
  fun `A build that reads the whole catalog sends no variant`() = coScenario { scope ->
    m Given "a service that answers categories"
    server.enqueue(categories())

    m When "the categories of the whole catalog are read, as Vanilla reads them"
    dataSource(scope, CatalogVariant.Whole, locale = "pt-PT").categories(parent = "games")

    m Then "the route receives the language alone"
    assertEquals(setOf("locale"), server.takeRequest().requestUrl!!.queryParameterNames)
  }

  @Test
  fun `Without a language no locale is sent`() = coScenario { scope ->
    m Given "a service that answers categories"
    server.enqueue(categories())

    m When "the categories are read on a device whose language cannot be told"
    dataSource(scope, CatalogVariant.AptoideGames, locale = null).categories(parent = "games")

    m Then "the route receives the catalog alone"
    val url = server.takeRequest().requestUrl!!
    assertEquals(setOf("variant"), url.queryParameterNames)
    assertEquals("aptoide-games", url.queryParameter("variant"))
  }

  private fun categories() = MockResponse().setBody(
    """
      {"categories":[
        {"slug":"tools","title":"Tools","parent":"applications","app_count":7},
        {"slug":"action","title":"Action","parent":"games","app_count":5}
      ]}
    """
  )

  private fun dataSource(scope: TestScope, variant: CatalogVariant, locale: String?) =
    DeviceApiCategoriesDataSource(
      api = Retrofit.Builder()
        .baseUrl(server.url("/"))
        .addConverterFactory(GsonConverterFactory.create())
        .build()
        .create(CategoriesApi::class.java),
      variant = variant,
      locale = { locale },
      dispatcher = StandardTestDispatcher(scope.testScheduler),
    )
}
