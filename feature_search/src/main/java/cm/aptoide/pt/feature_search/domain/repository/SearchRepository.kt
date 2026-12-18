package cm.aptoide.pt.feature_search.domain.repository

import cm.aptoide.pt.device_api.paging.Pager
import cm.aptoide.pt.feature_apps.data.App
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

interface SearchRepository {
  fun searchApp(keyword: String): Flow<SearchAppResult>

  /**
   * The results of [keyword] page by page, from a backend that serves them so. Null from one
   * that answers them all at once, through [searchApp].
   */
  suspend fun searchPager(keyword: String): Pager<App>? = null

  fun getSearchHistory(): Flow<List<String>>

  suspend fun addAppToSearchHistory(appName: String)

  suspend fun removeAppFromSearchHistory(appName: String)

  fun getAutoCompleteSuggestions(keyword: String): Flow<AutoCompleteResult>

  fun getTopSearchedApps(): Flow<PopularAppSearchResult>

  /**
   * The apps people search for the most, whole, to be installed from where they are shown.
   * None from a backend that does not offer them, and none when they cannot be read.
   */
  fun getPopularApps(): Flow<List<App>> = flowOf(emptyList())

  /**
   * At most [limit] of the first apps a search of [keyword] finds, in the order it finds them:
   * to be shown while the user is still typing. It is no search made by the user: nothing is
   * kept in the history and nothing is reported. None from a backend that does not offer
   * them, and none when they cannot be read.
   */
  fun searchFirstApps(keyword: String, limit: Int): Flow<List<App>> = flowOf(emptyList())

  sealed interface AutoCompleteResult {
    data class Success(val data: List<String>) : AutoCompleteResult
    data class Error(val error: Throwable) : AutoCompleteResult
  }

  sealed interface SearchAppResult {
    data class Success(val data: List<App>) : SearchAppResult
    data class Error(val error: Throwable) : SearchAppResult
  }

  sealed interface PopularAppSearchResult {
    data class Success(val data: List<String>) : PopularAppSearchResult
    data class Error(val error: Throwable) : PopularAppSearchResult
  }
}
