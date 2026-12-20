package cm.aptoide.pt.feature_apps.data.deviceapi

import cm.aptoide.pt.device_api.catalog.CatalogVariant
import cm.aptoide.pt.device_api.error.DeviceApiException
import cm.aptoide.pt.device_api.generated.api.AppsApi
import cm.aptoide.pt.device_api.generated.model.AppResponse
import cm.aptoide.pt.device_api.generated.model.AppSummaryResponse
import cm.aptoide.pt.device_api.generated.model.ListingSort
import cm.aptoide.pt.device_api.generated.model.RelatedAppsResponse
import cm.aptoide.pt.device_api.generated.model.SearchResponse
import cm.aptoide.pt.device_api.generated.model.TrackingUrlResponse
import cm.aptoide.pt.device_api.generated.model.TrackingUrlsResponse
import cm.aptoide.pt.device_api.network.DeviceProfile
import cm.aptoide.pt.feature_campaigns.CampaignRepository
import cm.aptoide.pt.test.fakes.notFaked
import cm.aptoide.pt.test.gherkin.coScenario
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import retrofit2.HttpException
import retrofit2.Response

// What goes on the wire for each kind of read. The variant decides the catalog and the device
// profile filters it, so both must go on every read; a query and a category cannot be combined,
// the service rejects that.
@ExperimentalCoroutinesApi
internal class DeviceApiAppsDataSourceTest {

  private val profile = DeviceProfile(
    sdk = 34,
    abis = listOf("arm64-v8a", "armeabi-v7a"),
    tv = false,
    density = 480,
  )

  @Test
  fun `Browsing a category sends the category, the sort and the catalog`() = coScenario { scope ->
    m Given "a data source for the google-certified catalog"
    val service = FakeAppsService()
    val dataSource = dataSource(service, scope)

    m When "a category is browsed by downloads, nine at a time"
    dataSource.browse(category = "game_action", sort = "downloads", limit = 9)

    m Then "the listing is asked for exactly that, with the device profile and no query"
    assertEquals(
      ListingCall(
        q = null,
        category = "game_action",
        sort = "downloads",
        limit = 9,
        variant = "google-certified",
        sdk = 34,
        abi = "arm64-v8a,armeabi-v7a",
        tv = false,
        density = 480,
        refresh = null,
      ),
      service.listingCalls.single()
    )
  }

  @Test
  fun `The chart of the catalog sends a sort and neither a category nor a query`() =
    coScenario { scope ->
      m Given "a data source for the google-certified catalog"
      val service = FakeAppsService()
      val dataSource = dataSource(service, scope)

      m When "the most downloaded apps of the catalog are read, fifty of them"
      dataSource.chart(sort = "downloads", limit = 50)

      m Then "the listing is asked for by sort alone, with the catalog and the device profile"
      assertEquals(
        ListingCall(
          q = null,
          category = null,
          sort = "downloads",
          limit = 50,
          variant = "google-certified",
          sdk = 34,
          abi = "arm64-v8a,armeabi-v7a",
          tv = false,
          density = 480,
          refresh = null,
        ),
        service.listingCalls.single()
      )
    }

  @Test
  fun `The chart returns the apps in the order the service sent them`() = coScenario { scope ->
    m Given "a service charting three apps"
    val service = FakeAppsService(listing = listOf(summary("a.one"), summary("b.two")))
    val dataSource = dataSource(service, scope)

    m When "the chart is read"
    val apps = dataSource.chart(sort = "downloads")

    m Then "they come back as charted"
    assertEquals(listOf("a.one", "b.two"), apps.map { it.packageName })
  }

  @Test
  fun `Browsing returns the apps in the order the service sent them`() = coScenario { scope ->
    m Given "a listing of two apps"
    val service = FakeAppsService(listing = listOf(summary("a.first"), summary("b.second")))
    val dataSource = dataSource(service, scope)

    m When "the category is browsed"
    val apps = dataSource.browse(category = "games")

    m Then "both come back, in order, from the store this build reads"
    assertEquals(listOf("a.first", "b.second"), apps.map { it.packageName })
    assertEquals(listOf("a-store", "a-store"), apps.map { it.store.storeName })
  }

  @Test
  fun `An item that cannot become an app is skipped`() = coScenario { scope ->
    m Given "a listing where one item has no package"
    val service = FakeAppsService(listing = listOf(summary(null), summary("b.second")))
    val dataSource = dataSource(service, scope)

    m When "the category is browsed"
    val apps = dataSource.browse(category = "games")

    m Then "only the usable one comes back"
    assertEquals(listOf("b.second"), apps.map { it.packageName })
  }

  @Test
  fun `Bypassing the cache asks the service for a fresh listing`() = coScenario { scope ->
    m Given "a data source"
    val service = FakeAppsService()
    val dataSource = dataSource(service, scope)

    m When "a category is browsed bypassing the cache"
    dataSource.browse(category = "games", refresh = true)

    m Then "the refresh flag is sent"
    assertEquals(1, service.listingCalls.single().refresh)
  }

  @Test
  fun `A chart read anew asks the service for a fresh one`() = coScenario { scope ->
    m Given "a data source"
    val service = FakeAppsService()
    val dataSource = dataSource(service, scope)

    m When "the chart is read, and then read anew"
    dataSource.chart(sort = "trending")
    dataSource.chart(sort = "trending", refresh = true)

    m Then "only the second read sends the refresh flag"
    assertEquals(listOf<Int?>(null, 1), service.listingCalls.map { it.refresh })
  }

  @Test
  fun `A page size above what the service accepts is capped`() = coScenario { scope ->
    m Given "a data source"
    val service = FakeAppsService()
    val dataSource = dataSource(service, scope)

    m When "more apps are asked for than a page can hold"
    dataSource.browse(category = "games", limit = 200)

    m Then "the largest page is asked for instead of a request the service rejects"
    assertEquals(50, service.listingCalls.single().limit)
  }

  @Test
  fun `Searching sends the query and never a category nor a sort`() = coScenario { scope ->
    m Given "a data source"
    val service = FakeAppsService()
    val dataSource = dataSource(service, scope)

    m When "apps are searched"
    dataSource.search(query = "subway")

    m Then "only the query goes with the catalog and the device profile"
    val call = service.listingCalls.single()
    assertEquals("subway", call.q)
    assertNull(call.category)
    assertNull(call.sort)
    assertEquals("google-certified", call.variant)
    assertEquals("arm64-v8a,armeabi-v7a", call.abi)
  }

  @Test
  fun `Related apps are asked for within the same catalog`() = coScenario { scope ->
    m Given "a service with one related app"
    val service = FakeAppsService(related = listOf(summary("c.related")))
    val dataSource = dataSource(service, scope)

    m When "the apps related to a package are read"
    val apps = dataSource.related(packageName = "com.kiloo.subwaysurf")

    m Then "the package, the catalog and the device profile are sent, and the app comes back"
    assertEquals(
      RelatedCall(
        packageName = "com.kiloo.subwaysurf",
        limit = null,
        variant = "google-certified",
        sdk = 34,
        abi = "arm64-v8a,armeabi-v7a",
        tv = false,
        density = 480,
      ),
      service.relatedCalls.single()
    )
    assertEquals(listOf("c.related"), apps.map { it.packageName })
  }

  @Test
  fun `More related apps than the service gives are capped`() = coScenario { scope ->
    m Given "a data source"
    val service = FakeAppsService()
    val dataSource = dataSource(service, scope)

    m When "more related apps are asked for than the service returns at most"
    dataSource.related(packageName = "com.kiloo.subwaysurf", limit = 100)

    m Then "the most it gives is asked for"
    assertEquals(25, service.relatedCalls.single().limit)
  }

  @Test
  fun `A page size the service would reject is raised to one`() = coScenario { scope ->
    m Given "a data source"
    val service = FakeAppsService()
    val dataSource = dataSource(service, scope)

    m When "no apps at all are asked for"
    dataSource.browse(category = "games", limit = 0)

    m Then "one is asked for instead of a request the service rejects"
    assertEquals(1, service.listingCalls.single().limit)
  }

  @Test
  fun `An app related twice comes back once`() = coScenario { scope ->
    m Given "a service listing the same related app twice"
    val service = FakeAppsService(related = listOf(summary("c.related"), summary("c.related")))
    val dataSource = dataSource(service, scope)

    m When "the related apps are read"
    val apps = dataSource.related(packageName = "com.kiloo.subwaysurf")

    m Then "it comes back once, as a row keys its cards by package"
    assertEquals(listOf("c.related"), apps.map { it.packageName })
  }

  @Test
  fun `The detail of an app is read within the catalog`() = coScenario { scope ->
    m Given "a service with the detail of one app"
    val service = FakeAppsService(detail = AppResponse(packageName = "d.detail", name = "Detail"))
    val dataSource = dataSource(service, scope)

    m When "the detail is read"
    val app = dataSource.detail(packageName = "d.detail")

    m Then "the package, the catalog and the device profile are sent, and the app comes back"
    assertEquals(
      DetailCall(
        packageName = "d.detail",
        variant = "google-certified",
        sdk = 34,
        abi = "arm64-v8a,armeabi-v7a",
        tv = false,
        density = 480,
      ),
      service.detailCalls.single()
    )
    assertEquals("d.detail", app.packageName)
  }

  @Test
  fun `A detail without a package is a failure`() = coScenario { scope ->
    m Given "a service answering a detail with no package"
    val service = FakeAppsService(detail = AppResponse(packageName = null, name = "Nameless"))
    val dataSource = dataSource(service, scope)

    m When "the detail is read"
    val failure = runCatching { dataSource.detail(packageName = "d.detail") }.exceptionOrNull()

    m Then "it is a generic failure, as nothing could be done with such an app"
    assertInstanceOf(DeviceApiException.Generic::class.java, failure)
  }

  @Test
  fun `A service failure reaches the caller typed`() = coScenario { scope ->
    m Given "a service answering that the category is unknown"
    val service = FakeAppsService(failure = httpError(404))
    val dataSource = dataSource(service, scope)

    m When "the category is browsed"
    val failure = runCatching { dataSource.browse(category = "nope") }.exceptionOrNull()

    m Then "the failure says it is not in the catalog"
    assertInstanceOf(DeviceApiException.NotInVariant::class.java, failure)
  }

  @Test
  fun `Every sort of the contract goes as its wire value`() = coScenario { scope ->
    m Given "a data source"
    val service = FakeAppsService()
    val dataSource = dataSource(service, scope)

    m When "a category is browsed in each of the sorts the data source names"
    listOf(
      DeviceApiAppsDataSource.SORT_DOWNLOADS,
      DeviceApiAppsDataSource.SORT_LATEST,
      DeviceApiAppsDataSource.SORT_TRENDING,
      DeviceApiAppsDataSource.SORT_ALPHA,
    ).forEach { dataSource.browse(category = "games", sort = it) }

    m Then "the listing is asked for each by the name the contract gives it"
    assertEquals(
      listOf("downloads", "latest", "trending", "alpha"),
      service.listingCalls.map { it.sort },
    )
  }

  @Test
  fun `A sort the contract does not have fails the read without asking`() = coScenario { scope ->
    m Given "a data source"
    val service = FakeAppsService()
    val dataSource = dataSource(service, scope)

    m When "a category is browsed in a sort the device API does not have"
    val failure = runCatching {
      dataSource.browse(category = "games", sort = "pdownloads")
    }.exceptionOrNull()

    m Then "the read fails as a device API failure, which callers already handle"
    assertInstanceOf(DeviceApiException.Generic::class.java, failure)
    m And "nothing was asked of the service"
    assertEquals(emptyList<ListingCall>(), service.listingCalls)
  }

  @Test
  fun `Every app read carries the attribution calls the service asks for it`() =
    coScenario { scope ->
      m Given "a service that tracks every app it answers, and what makes the calls"
      fun tracked(packageName: String) = TrackingUrlsResponse(
        download = listOf(
          TrackingUrlResponse(name = "aptoide-mmp", url = "https://mmp.test/d?p=$packageName")
        ),
      )
      val service = FakeAppsService(
        listing = listOf(AppSummaryResponse(packageName = "l.app", trackingUrls = tracked("l"))),
        related = listOf(AppSummaryResponse(packageName = "r.app", trackingUrls = tracked("r"))),
        detail = AppResponse(packageName = "d.app", trackingUrls = tracked("d")),
      )
      val calls = RecordedCalls()
      val dataSource = dataSource(service, scope, campaignRepository = calls)

      m When "apps are browsed, charted, searched, paged, related and opened, and each reports"
      val apps = dataSource.browse(category = "games") +
        dataSource.chart() +
        dataSource.search(query = "a") +
        dataSource.searchPage(query = "a").items +
        dataSource.browsePage(category = "games").items +
        dataSource.related(packageName = "d.app") +
        dataSource.detail(packageName = "d.app")
      apps.forEach { it.campaigns?.sendDownloadEvent(type = "aptoide-mmp") }

      m Then "each read app made its own call, through what the data source was given"
      assertEquals(
        List(5) { "https://mmp.test/d?p=l" } + "https://mmp.test/d?p=r" + "https://mmp.test/d?p=d",
        calls.made,
      )
    }

  private fun dataSource(
    service: FakeAppsService,
    scope: kotlinx.coroutines.test.TestScope,
    campaignRepository: CampaignRepository? = null,
  ) = DeviceApiAppsDataSource(
    api = service,
    variant = CatalogVariant.GoogleCertified,
    storeName = "a-store",
    campaignRepository = campaignRepository,
    deviceProfile = { profile },
    locale = { null },
    dispatcher = StandardTestDispatcher(scope.testScheduler),
  )
}

internal data class ListingCall(
  val q: String?,
  val category: String?,
  val sort: String?,
  val limit: Int?,
  val variant: String?,
  val sdk: Int?,
  val abi: String?,
  val tv: Boolean?,
  val density: Int?,
  val refresh: Int?,
)

internal data class DetailCall(
  val packageName: String,
  val variant: String?,
  val sdk: Int?,
  val abi: String?,
  val tv: Boolean?,
  val density: Int?,
)

internal data class RelatedCall(
  val packageName: String,
  val limit: Int?,
  val variant: String?,
  val sdk: Int?,
  val abi: String?,
  val tv: Boolean?,
  val density: Int?,
)

internal class FakeAppsService(
  private val listing: List<AppSummaryResponse> = emptyList(),
  private val related: List<AppSummaryResponse> = emptyList(),
  private val detail: AppResponse = AppResponse(packageName = "d.detail", name = "Detail"),
  private val failure: Throwable? = null,
) : AppsApi by notFaked() {

  val listingCalls = mutableListOf<ListingCall>()
  val relatedCalls = mutableListOf<RelatedCall>()
  val detailCalls = mutableListOf<DetailCall>()

  override suspend fun getApp(
    packageName: String,
    sdk: Int?,
    abi: String?,
    tv: Boolean?,
    density: Int?,
    locale: String?,
    variant: String?,
    country: String?,
  ): AppResponse {
    detailCalls += DetailCall(packageName, variant, sdk, abi, tv, density)
    failure?.let { throw it }
    return detail
  }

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
    listingCalls +=
      ListingCall(q, category, sort?.value, limit, variant, sdk, abi, tv, density, refresh)
    failure?.let { throw it }
    return SearchResponse(items = listing, nextCursor = null)
  }

  override suspend fun listRelated(
    packageName: String,
    limit: Int?,
    sdk: Int?,
    abi: String?,
    tv: Boolean?,
    density: Int?,
    variant: String?,
    locale: String?,
    country: String?,
  ): RelatedAppsResponse {
    relatedCalls += RelatedCall(packageName, limit, variant, sdk, abi, tv, density)
    failure?.let { throw it }
    return RelatedAppsResponse(items = related)
  }
}

internal fun summary(packageName: String?) = AppSummaryResponse(
  packageName = packageName,
  name = "App $packageName",
)

internal fun httpError(code: Int): HttpException = HttpException(
  Response.error<Any>(code, "{}".toResponseBody("application/problem+json".toMediaType()))
)
