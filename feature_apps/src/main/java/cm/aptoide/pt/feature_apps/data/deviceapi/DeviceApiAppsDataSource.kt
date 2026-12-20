package cm.aptoide.pt.feature_apps.data.deviceapi

import cm.aptoide.pt.device_api.catalog.CatalogVariant
import cm.aptoide.pt.device_api.error.DeviceApiException
import cm.aptoide.pt.device_api.error.deviceApiCall
import cm.aptoide.pt.device_api.generated.api.AppsApi
import cm.aptoide.pt.device_api.generated.model.AppSummaryResponse
import cm.aptoide.pt.device_api.generated.model.ListingSort
import cm.aptoide.pt.device_api.network.DeviceProfile
import cm.aptoide.pt.device_api.paging.Page
import cm.aptoide.pt.feature_apps.data.App
import cm.aptoide.pt.feature_campaigns.CampaignRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

/**
 * Reads apps from the device API, within the catalog [variant], filtered by the device
 * profile and named in the language of [locale] (null for the default of the service).
 * Failures of the service reach the caller as a
 * [cm.aptoide.pt.device_api.error.DeviceApiException], connectivity ones as they are.
 *
 * Lists are served in pages. [browsePage] and [searchPage] read one and say where the next
 * starts, to be walked with a [cm.aptoide.pt.device_api.paging.Pager]; [browse] and [search]
 * read the first page alone, for the lists the app loads in one go.
 *
 * Every app read carries the attribution calls the service asks for it, made through
 * [campaignRepository]; a build that makes none passes null.
 */
class DeviceApiAppsDataSource(
  private val api: AppsApi,
  private val variant: CatalogVariant,
  private val storeName: String,
  private val campaignRepository: CampaignRepository?,
  private val deviceProfile: () -> DeviceProfile,
  private val locale: () -> String?,
  private val dispatcher: CoroutineDispatcher,
) {

  /** The first apps of [category], a slug of `GET categories` or one of its parents. */
  suspend fun browse(
    category: String,
    sort: String = SORT_DOWNLOADS,
    limit: Int? = null,
    refresh: Boolean = false,
  ): List<App> = browsePage(category = category, sort = sort, limit = limit, refresh = refresh)
    .items

  /**
   * A page of the apps of [category]: the first without a [cursor], else the one the cursor
   * of the page before points to. A cursor is only good with the category and the sort it
   * was served for, and is passed on as it came.
   *
   * [refresh] is for what the user pulled to see again. It makes the service skip its cache,
   * so it marks the first page alone, whatever page it is passed with.
   */
  suspend fun browsePage(
    category: String,
    sort: String = SORT_DOWNLOADS,
    cursor: String? = null,
    limit: Int? = null,
    refresh: Boolean = false,
  ): Page<App> = getApps(
    q = null,
    category = category,
    sort = sort,
    cursor = cursor,
    limit = limit,
    refresh = refresh,
  )

  /**
   * The first apps of the catalog as [sort] orders them, whatever their category: its chart,
   * when the sort is by downloads. [refresh] is as in [browsePage].
   */
  suspend fun chart(
    sort: String = SORT_DOWNLOADS,
    limit: Int? = null,
    refresh: Boolean = false,
  ): List<App> = getApps(
    q = null,
    category = null,
    sort = sort,
    cursor = null,
    limit = limit,
    refresh = refresh,
  ).items

  /**
   * The first apps matching [query], in the whole catalog: the service takes no category
   * with it.
   */
  suspend fun search(query: String): List<App> = searchPage(query).items

  /** A page of the apps matching [query]: see [browsePage] for [cursor]. */
  suspend fun searchPage(
    query: String,
    cursor: String? = null,
    limit: Int? = null,
  ): Page<App> = getApps(
    q = query,
    category = null,
    sort = null,
    cursor = cursor,
    limit = limit,
    refresh = false,
  )

  /**
   * The details of [packageName] within the catalog. A
   * [cm.aptoide.pt.device_api.error.DeviceApiException.NotInVariant] when the catalog does not
   * hold it.
   */
  suspend fun detail(packageName: String): App = withContext(dispatcher) {
    val profile = deviceProfile()
    deviceApiCall {
      api.getApp(
        packageName = packageName,
        sdk = profile.sdk,
        abi = profile.abi,
        tv = profile.tv,
        density = profile.density,
        locale = locale(),
        variant = variant.slug,
      )
    }.toApp(storeName, campaignRepository)
      ?: throw DeviceApiException.Generic(
        DeviceApiException.NO_STATUS,
        "The details of $packageName name no package",
      )
  }

  suspend fun related(packageName: String, limit: Int? = null): List<App> =
    withContext(dispatcher) {
      val profile = deviceProfile()
      deviceApiCall {
        api.listRelated(
          packageName = packageName,
          limit = limit?.coerceIn(1, MAX_RELATED),
          sdk = profile.sdk,
          abi = profile.abi,
          tv = profile.tv,
          density = profile.density,
          variant = variant.slug,
          locale = locale(),
        )
      }.items.toApps().distinctBy { it.packageName }
    }

  private suspend fun getApps(
    q: String?,
    category: String?,
    sort: String?,
    cursor: String?,
    limit: Int?,
    refresh: Boolean,
  ): Page<App> = withContext(dispatcher) {
    val profile = deviceProfile()
    val listingSort = sort?.toListingSort()
    val response = deviceApiCall {
      api.searchApps(
        q = q,
        category = category,
        variant = variant.slug,
        sort = listingSort,
        cursor = cursor,
        limit = limit?.coerceIn(1, MAX_PAGE),
        sdk = profile.sdk,
        abi = profile.abi,
        tv = profile.tv,
        density = profile.density,
        locale = locale(),
        refresh = if (refresh && cursor == null) 1 else null,
      )
    }
    Page(items = response.items.toApps(), nextCursor = response.nextCursor)
  }

  private fun List<AppSummaryResponse>?.toApps(): List<App> =
    orEmpty().mapNotNull { it.toApp(storeName, campaignRepository) }

  // Sorts travel through the app as their wire values. One the contract does not have used to
  // be refused by the service; it is refused here, as the same kind of failure
  private fun String.toListingSort(): ListingSort =
    ListingSort.entries.firstOrNull { it.value == this }
      ?: throw DeviceApiException.Generic(
        DeviceApiException.NO_STATUS,
        "'$this' is not a sort of the device API",
      )

  companion object {
    val SORT_DOWNLOADS = ListingSort.DOWNLOADS.value
    val SORT_LATEST = ListingSort.LATEST.value
    val SORT_TRENDING = ListingSort.TRENDING.value
    val SORT_ALPHA = ListingSort.ALPHA.value

    // The largest pages the service accepts
    private const val MAX_PAGE = 50
    private const val MAX_RELATED = 25
  }
}
