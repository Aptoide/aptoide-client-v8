package com.aptoide.android.aptoidegames.newservices.di

import cm.aptoide.pt.device_api.catalog.CatalogVariant
import cm.aptoide.pt.device_api.network.DeviceProfile
import cm.aptoide.pt.feature_apps.data.App
import cm.aptoide.pt.feature_campaigns.CampaignRepository
import cm.aptoide.pt.feature_home.domain.BundleContent
import cm.aptoide.pt.feature_updates.data.deviceapi.DeviceApiAppUpdateDao
import cm.aptoide.pt.feature_updates.data.deviceapi.DeviceApiAppUpdateData
import cm.aptoide.pt.feature_updates.domain.ApkData
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory

/**
 * Reads one tracked app through each source of the new services as this build wires it, from
 * a local server that answers every read with an app whose download call names where it was
 * read, and reports each app's download. What [calls] then holds is what the build would have
 * called. The addresses are made up: nothing reaches the attribution service.
 */
internal class TrackedAppsReading(private val server: MockWebServer) {

  val calls = RecordedCalls()

  init {
    server.dispatcher = object : Dispatcher() {
      override fun dispatch(request: RecordedRequest): MockResponse {
        val path = request.requestUrl!!.encodedPath
        return MockResponse().setBody(
          when {
            path == "/android/v1/apps" -> """{"items":[${app("list")}]}"""
            path == "/android/v1/apps/updates" ->
              """{"results":[{"package_name":"com.app","status":"update_available",""" +
                """"update":${app("update")}}]}"""

            path.startsWith("/android/v1/apps/") -> app("detail")
            path.startsWith("/android/v1/collections/") ->
              """{"slug":"c","items":[${app("collection")}]}"""

            path == "/android/v1/home" ->
              """{"sections":[{"type":"featured_banner","app":${app("home")}}]}"""

            path == "/android/v1/cards" -> """{"cards":[]}"""
            else -> "{}"
          }
        )
      }
    }
  }

  /** Reads through every source, in this order: list, detail, collection, home, update. */
  suspend fun readAndReportDownloads() {
    val retrofit = Retrofit.Builder()
      .baseUrl(server.url("/"))
      .addConverterFactory(GsonConverterFactory.create())
      .build()
    val apps = deviceApiAppsDataSource(
      retrofit = retrofit,
      variant = CatalogVariant.Whole,
      storeName = "a-store",
      campaignRepository = calls,
      deviceProfile = { profile },
      locale = { null },
    ).let { listOf(it.browse(category = "games").single(), it.detail(packageName = "com.app")) }
    val collection = deviceApiCollectionsDataSource(
      retrofit = retrofit,
      variant = CatalogVariant.Whole,
      storeName = "a-store",
      campaignRepository = calls,
      locale = { null },
    ).apps(slug = "c")
    val home = deviceApiHomeDataSource(
      retrofit = retrofit,
      variant = CatalogVariant.Whole,
      storeName = "a-store",
      campaignRepository = calls,
      locale = { null },
    ).home(refresh = false).mapNotNull { (it.content as? BundleContent.Featured)?.app }
    val updates = deviceApiUpdatesRepository(
      retrofit = retrofit,
      dao = InMemoryUpdates(),
      variant = CatalogVariant.Whole,
      storeName = "a-store",
      campaignRepository = calls,
      deviceProfile = { profile },
    ).loadUpdates(listOf(ApkData(signature = SIGNER, packageName = "com.app", versionCode = 1)))
    (apps + collection + home + updates).forEach { reportDownload(it) }
  }

  private suspend fun reportDownload(app: App) {
    app.campaigns?.sendDownloadEvent(type = "aptoide-mmp")
  }

  private fun app(readFrom: String) =
    """{"package_name":"com.app","tracking_urls":{"download":[""" +
      """{"name":"aptoide-mmp","url":"https://mmp.test/download?from=$readFrom"}]}}"""

  private companion object {
    val profile = DeviceProfile(sdk = 34, abis = listOf("arm64-v8a"), tv = false, density = 480)
    const val SIGNER = "AA:BB:CC:DD:EE:FF:00:11:22:33:44:55:66:77:88:99:AA:BB:CC:DD"
  }
}

/** What makes the attribution calls, recording them instead. */
internal class RecordedCalls : CampaignRepository {
  val made = mutableListOf<String>()

  override suspend fun knock(url: String) {
    synchronized(made) { made += url }
  }
}

private class InMemoryUpdates : DeviceApiAppUpdateDao {
  private val rows = MutableStateFlow<Map<String, DeviceApiAppUpdateData>>(emptyMap())

  override fun getAll(): Flow<List<DeviceApiAppUpdateData>> = rows.map { it.values.toList() }

  override suspend fun save(data: List<DeviceApiAppUpdateData>) =
    rows.update { it + data.associateBy { row -> row.packageName } }

  override suspend fun remove(packageNames: List<String>) =
    rows.update { it - packageNames.toSet() }
}
