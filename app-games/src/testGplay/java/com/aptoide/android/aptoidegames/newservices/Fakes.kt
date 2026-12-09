package com.aptoide.android.aptoidegames.newservices

import cm.aptoide.pt.campaigns.data.PaECampaignsRepository
import cm.aptoide.pt.campaigns.domain.PaEApp
import cm.aptoide.pt.campaigns.domain.PaEBundles
import cm.aptoide.pt.device_api.catalog.CatalogVariant
import cm.aptoide.pt.device_api.generated.api.AppsApi
import cm.aptoide.pt.device_api.generated.model.AppResponse
import cm.aptoide.pt.device_api.generated.model.AppSummaryResponse
import cm.aptoide.pt.device_api.generated.model.ListingSort
import cm.aptoide.pt.device_api.generated.model.RelatedAppsResponse
import cm.aptoide.pt.device_api.generated.model.SearchResponse
import cm.aptoide.pt.device_api.network.DeviceProfile
import cm.aptoide.pt.feature_apps.data.App
import cm.aptoide.pt.feature_apps.data.AppsListRepository
import cm.aptoide.pt.feature_apps.data.deviceapi.DeviceApiAppsDataSource
import cm.aptoide.pt.feature_apps.data.randomApp
import cm.aptoide.pt.test.fakes.notFaked
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope

internal data class ListingRequest(
  val q: String?,
  val category: String?,
  val sort: String?,
  val limit: Int?,
  val refresh: Int?,
)

/** The device API, answering every listing with [listing] and recording what was asked. */
internal class FakeDeviceApi(
  private val listing: List<String> = listOf("device.api.app"),
  private val failure: Throwable? = null,
  private val billing: Boolean = false,
) : AppsApi by notFaked() {

  val listings = mutableListOf<ListingRequest>()
  val related = mutableListOf<String>()
  val details = mutableListOf<String>()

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
    details += packageName
    failure?.let { throw it }
    return AppResponse(packageName = packageName, name = packageName, aptoideBilling = billing)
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
    listings += ListingRequest(q, category, sort?.value, limit, refresh)
    failure?.let { throw it }
    return SearchResponse(items = listing.map { it.toSummary() }, nextCursor = null)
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
    related += packageName
    failure?.let { throw it }
    return RelatedAppsResponse(items = listing.map { it.toSummary() })
  }

  fun dataSource(scope: TestScope) = DeviceApiAppsDataSource(
    api = this,
    variant = CatalogVariant.GoogleCertified,
    storeName = "a-store",
    deviceProfile = {
      DeviceProfile(sdk = 34, abis = listOf("arm64-v8a"), tv = false, density = 480)
    },
    locale = { null },
    dispatcher = StandardTestDispatcher(scope.testScheduler),
  )

  private fun String.toSummary() = AppSummaryResponse(packageName = this, name = this)
}

/** The Play & Earn campaigns, answering only which packages they hold. */
internal class FakePlayAndEarnCampaigns(
  private val packages: Result<Set<String>> = Result.success(emptySet()),
) : PaECampaignsRepository {

  override suspend fun getAvailablePackages(): Result<Set<String>> = packages

  override suspend fun getCampaigns(): Result<PaEBundles> = error("not read by these tests")

  override suspend fun getCachedApp(packageName: String): Result<PaEApp?> =
    error("not read by these tests")
}

/** The v7 repository, answering everything with one app and recording what was asked. */
internal class FakeV7AppsListRepository : AppsListRepository {

  val calls = mutableListOf<String>()
  val app = randomApp.copy(packageName = "v7.app")

  override suspend fun getAppsList(url: String, bypassCache: Boolean): List<App> =
    answer("url:$url:$bypassCache")

  override suspend fun getAppsList(
    storeId: Long,
    groupId: Long,
    bypassCache: Boolean,
  ): List<App> = answer("group:$storeId:$groupId:$bypassCache")

  override suspend fun getRecommended(path: String): List<App> = answer("recommended:$path")

  override suspend fun getCategoryAppsList(categoryName: String): List<App> =
    answer("category:$categoryName")

  override suspend fun getAppVersions(packageName: String): List<App> =
    answer("versions:$packageName")

  override suspend fun getAppsList(packageNames: String): List<App> =
    answer("packages:$packageNames")

  override suspend fun getSortedAppsList(sort: String, limit: Int): List<App> =
    answer("sorted:$sort:$limit")

  private fun answer(call: String): List<App> {
    calls += call
    return listOf(app)
  }
}
