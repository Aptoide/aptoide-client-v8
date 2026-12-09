package cm.aptoide.pt.device_api.contract

import cm.aptoide.pt.device_api.error.DeviceApiException
import cm.aptoide.pt.device_api.error.deviceApiCall
import cm.aptoide.pt.device_api.generated.api.AppsApi
import cm.aptoide.pt.device_api.generated.api.CardsApi
import cm.aptoide.pt.device_api.generated.api.CategoriesApi
import cm.aptoide.pt.device_api.generated.api.CollectionsApi
import cm.aptoide.pt.device_api.generated.api.HomeApi
import cm.aptoide.pt.device_api.generated.api.SearchApi
import cm.aptoide.pt.device_api.generated.model.ListingSort
import cm.aptoide.pt.test.gherkin.coScenario
import kotlinx.coroutines.ExperimentalCoroutinesApi
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory

/**
 * The generated interfaces on the wire, through the same Retrofit and Gson stack as the app:
 * the routes, the names of the query parameters, and what a refusal looks like to callers.
 */
@ExperimentalCoroutinesApi
internal class GeneratedRoutesTest {

  private val server = MockWebServer()
  private lateinit var retrofit: Retrofit

  @BeforeEach
  fun setUp() {
    server.start()
    retrofit = Retrofit.Builder()
      .baseUrl(server.url("/"))
      .addConverterFactory(GsonConverterFactory.create())
      .build()
  }

  @AfterEach
  fun tearDown() = server.shutdown()

  private inline fun <reified T> api(): T = retrofit.create(T::class.java)

  private fun answer(name: String) = server.enqueue(MockResponse().setBody(Fixtures.read(name)))

  @Test
  fun `A listing request names every parameter as the contract does`() = coScenario {
    m Given "a service that answers a page"
    answer("apps_page")

    m When "a listing is requested with every parameter the client uses"
    val page = api<AppsApi>().searchApps(
      category = "action",
      sort = ListingSort.LATEST,
      variant = "aptoide-games",
      cursor = "djdvOjM=",
      limit = 25,
      sdk = 34,
      abi = "arm64-v8a,armeabi-v7a",
      tv = false,
      density = 480,
      locale = "pt-PT",
      refresh = 1,
    )

    m Then "the route is the listing"
    val url = server.takeRequest().requestUrl!!
    assertEquals("/android/v1/apps", url.encodedPath)
    m And "each value goes under its contract name, the sort as its wire value"
    assertEquals(
      mapOf(
        "category" to "action",
        "sort" to "latest",
        "variant" to "aptoide-games",
        "cursor" to "djdvOjM=",
        "limit" to "25",
        "sdk" to "34",
        "abi" to "arm64-v8a,armeabi-v7a",
        "tv" to "false",
        "density" to "480",
        "locale" to "pt-PT",
        "refresh" to "1",
      ),
      url.queryParameterNames.associateWith { url.queryParameter(it) },
    )
    m And "the answer is read"
    assertEquals(3, page.items?.size)
  }

  @Test
  fun `A parameter that is not given is not sent`() = coScenario {
    m Given "a service that answers a page"
    answer("apps_search")

    m When "a search is requested with its query alone"
    api<AppsApi>().searchApps(q = "minecraft")

    m Then "only the query goes: no variant, no defaults of the client's choosing"
    val url = server.takeRequest().requestUrl!!
    assertEquals(setOf("q"), url.queryParameterNames)
    assertEquals("minecraft", url.queryParameter("q"))
  }

  @Test
  fun `An app detail is addressed by its package name`() = coScenario {
    m Given "a service that answers a detail"
    answer("app_detail")

    m When "the detail of a package is requested for a device"
    val app = api<AppsApi>().getApp(
      packageName = "com.roblox.client",
      sdk = 34,
      abi = "arm64-v8a",
      tv = false,
      density = 480,
      locale = "en-GB",
      variant = "google-certified",
    )

    m Then "the package is in the path and the rest in the query"
    val url = server.takeRequest().requestUrl!!
    assertEquals("/android/v1/apps/com.roblox.client", url.encodedPath)
    assertEquals(
      setOf("sdk", "abi", "tv", "density", "locale", "variant"),
      url.queryParameterNames,
    )
    assertEquals("Roblox", app.name)
  }

  @Test
  fun `Related apps hang from the app they relate to`() = coScenario {
    m Given "a service that answers related apps"
    answer("apps_related")

    m When "the related apps of a package are requested"
    api<AppsApi>().listRelated(packageName = "com.roblox.client", limit = 25, variant = "v")

    m Then "the route is under that package"
    val url = server.takeRequest().requestUrl!!
    assertEquals("/android/v1/apps/com.roblox.client/related", url.encodedPath)
    assertEquals(setOf("limit", "variant"), url.queryParameterNames)
  }

  @Test
  fun `Categories take the variant that picks the catalog they count`() = coScenario {
    m Given "a service that answers categories"
    answer("categories")

    m When "the categories are requested for a catalog and a language"
    val categories = api<CategoriesApi>()
      .listCategories(variant = "google-certified", locale = "en-GB")

    m Then "both go in the query"
    val url = server.takeRequest().requestUrl!!
    assertEquals("/android/v1/categories", url.encodedPath)
    assertEquals("google-certified", url.queryParameter("variant"))
    assertEquals("en-GB", url.queryParameter("locale"))
    assertEquals(49, categories.categories?.size)
  }

  @Test
  fun `Suggestions are asked for a prefix`() = coScenario {
    m Given "a service that answers suggestions"
    answer("suggest")

    m When "suggestions are requested for what was typed"
    val suggestions = api<SearchApi>().suggest(q = "mine", limit = 8, variant = "aptoide-games")

    m Then "the route and the parameter names are the contract's"
    val url = server.takeRequest().requestUrl!!
    assertEquals("/android/v1/search/suggest", url.encodedPath)
    assertEquals(setOf("q", "limit", "variant"), url.queryParameterNames)
    assertEquals(8, suggestions.suggestions?.size)
  }

  @Test
  fun `Home, cards and a collection take the variant, the language and a refresh`() = coScenario {
    m Given "a service that answers the home, the cards and a collection"
    answer("home")
    answer("cards")
    server.enqueue(MockResponse().setBody("""{"slug":"top-searched","items":[]}"""))

    m When "each is requested for a variant and a language, as a pull to refresh does"
    val home = api<HomeApi>().getHome(variant = "aptoide-games", locale = "pt-PT", refresh = 1)
    api<CardsApi>().getCards(variant = "aptoide-games", locale = "pt-PT", refresh = 1)
    api<CollectionsApi>().getCollection(
      slug = "top-searched",
      cursor = "c",
      limit = 25,
      locale = "pt-PT",
      variant = "aptoide-games",
      refresh = 1,
    )

    m Then "each goes to its route with the variant in the query, never in a header"
    val requests = List(3) { server.takeRequest() }
    assertEquals(
      listOf("/android/v1/home", "/android/v1/cards", "/android/v1/collections/top-searched"),
      requests.map { it.requestUrl!!.encodedPath },
    )
    val shared = mapOf("variant" to "aptoide-games", "locale" to "pt-PT", "refresh" to "1")
    assertEquals(
      listOf(shared, shared, shared + mapOf("cursor" to "c", "limit" to "25")),
      requests.map { request ->
        val url = request.requestUrl!!
        url.queryParameterNames.associateWith { url.queryParameter(it) }
      },
    )
    assertEquals(listOf(null, null, null), requests.map { it.getHeader("X-Aptoide-Variant") })
    m And "the home is read"
    assertEquals(4, home.sections?.size)
  }

  @Test
  fun `A refused cursor reaches callers with its status and reason`() = coScenario {
    m Given "a service that refuses the cursor it is given"
    server.enqueue(
      MockResponse()
        .setResponseCode(422)
        .setHeader("Content-Type", "application/problem+json")
        .setBody(Fixtures.read("problem_422_cursor"))
    )

    m When "a page is requested with it through the device API call wrapper"
    val failure = runCatching {
      deviceApiCall { api<AppsApi>().searchApps(cursor = "garbage") }
    }.exceptionOrNull()

    m Then "the failure carries the status a pager restarts on, and the reason"
    val refused = assertThrows(DeviceApiException.Generic::class.java) {
      throw checkNotNull(failure)
    }
    assertEquals(422, refused.statusCode)
    assertEquals("cursor is not a token issued by this API", refused.message)
  }

  @Test
  fun `A refusal reaches callers as the typed failure for its status`() = coScenario {
    m Given "a service that does not have the package"
    server.enqueue(
      MockResponse()
        .setResponseCode(404)
        .setHeader("Content-Type", "application/problem+json")
        .setBody(Fixtures.read("problem_404"))
    )

    m When "its detail is requested through the device API call wrapper"
    val failure = runCatching {
      deviceApiCall { api<AppsApi>().getApp(packageName = "com.does.not.exist.zzz") }
    }.exceptionOrNull()

    m Then "the failure is the one for a package that is not in the variant, with its reason"
    val notInVariant = assertThrows(DeviceApiException.NotInVariant::class.java) {
      throw checkNotNull(failure)
    }
    assertEquals("App 'com.does.not.exist.zzz' is not in the catalog.", notInVariant.message)
  }
}
