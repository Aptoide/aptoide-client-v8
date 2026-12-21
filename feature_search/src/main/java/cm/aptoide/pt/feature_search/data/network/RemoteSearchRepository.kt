package cm.aptoide.pt.feature_search.data.network

import cm.aptoide.pt.aptoide_network.data.network.base_response.BaseV7DataListResponse
import cm.aptoide.pt.feature_apps.data.model.AppJSON
import retrofit2.Response

interface RemoteSearchRepository {
  suspend fun getTopSearchedApps(): Response<BaseV7DataListResponse<AppJSON>>

  /**
   * The apps of the popular searches of the store, asked with the store's name whether or
   * not search itself is held to the store: without it the list comes back empty.
   */
  suspend fun getPopularApps(): Response<BaseV7DataListResponse<AppJSON>>

  suspend fun searchApp(keyword: String): Response<BaseV7DataListResponse<AppJSON>>

  /** The search of [keyword], held to the same store as [searchApp], answering [limit] apps. */
  suspend fun searchApp(keyword: String, limit: Int): Response<BaseV7DataListResponse<AppJSON>>
}
