package cm.aptoide.pt.feature_categories.data.deviceapi

import cm.aptoide.pt.device_api.generated.api.CategoriesApi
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
internal class DeviceApiCategoriesDataSourceWireTest {

  private val server = MockWebServer()

  @BeforeEach
  fun setUp() = server.start()

  @AfterEach
  fun tearDown() = server.shutdown()

  @Test
  fun `The categories are asked with the catalog and nothing else`() = coScenario { scope ->
    m Given "a service that answers an app category and a game category"
    server.enqueue(
      MockResponse().setBody(
        """
          {"categories":[
            {"slug":"tools","title":"Tools","parent":"applications","app_count":7},
            {"slug":"action","title":"Action","parent":"games","app_count":5}
          ]}
        """
      )
    )
    val dataSource = DeviceApiCategoriesDataSource(
      api = Retrofit.Builder()
        .baseUrl(server.url("/"))
        .addConverterFactory(GsonConverterFactory.create())
        .build()
        .create(CategoriesApi::class.java),
      variant = "google-certified",
      dispatcher = StandardTestDispatcher(scope.testScheduler),
    )

    m When "the game categories are read"
    val categories = dataSource.categories(parent = "games")

    // The service counts the apps of the catalog it is given, and empty categories are hidden
    m Then "the route receives the catalog, which decides the counts, and no other parameter"
    val url = server.takeRequest().requestUrl!!
    assertEquals("/android/v1/categories", url.encodedPath)
    assertEquals(setOf("variant"), url.queryParameterNames)
    assertEquals("google-certified", url.queryParameter("variant"))
    m And "the answer is read"
    assertEquals(listOf("action" to "Action"), categories.map { it.name to it.title })
  }
}
