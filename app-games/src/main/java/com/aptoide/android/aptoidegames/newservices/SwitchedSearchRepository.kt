package com.aptoide.android.aptoidegames.newservices

import cm.aptoide.pt.aptoide_network.di.V7Backend
import cm.aptoide.pt.device_api.paging.Pager
import cm.aptoide.pt.feature_apps.data.App
import cm.aptoide.pt.feature_apps.data.deviceapi.DeviceApiAppsDataSource
import cm.aptoide.pt.feature_apps.data.deviceapi.DeviceApiCollectionsDataSource
import cm.aptoide.pt.feature_search.data.deviceapi.DeviceApiSuggestDataSource
import cm.aptoide.pt.feature_search.domain.repository.SearchRepository
import cm.aptoide.pt.feature_search.domain.repository.SearchRepository.AutoCompleteResult
import cm.aptoide.pt.feature_search.domain.repository.SearchRepository.PopularAppSearchResult
import cm.aptoide.pt.feature_search.domain.repository.SearchRepository.SearchAppResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Search, read from the new services or from v7 as [SurfaceBackend] says for it, asked on
 * every read. On the new services the results come a page at a time ([searchPager]), the
 * type-ahead is theirs and the popular searches are the names of the apps their curator
 * keeps in the top searched collection.
 *
 * Nothing the new services answer is looked for in v7 afterwards. What was searched before
 * is kept on the device, where it always was.
 */
@Singleton
internal class SwitchedSearchRepository @Inject constructor(
  @V7Backend private val v7: SearchRepository,
  private val apps: DeviceApiAppsDataSource,
  private val suggestions: DeviceApiSuggestDataSource,
  private val collections: DeviceApiCollectionsDataSource,
  private val surfaces: SurfaceBackend,
) : SearchRepository {

  override suspend fun searchPager(keyword: String): Pager<App>? =
    if (readsV1()) {
      Pager { cursor -> apps.searchPage(query = keyword, cursor = cursor) }
    } else {
      null
    }

  // For a reader that does not page: the first page is all it gets from the new services
  override fun searchApp(keyword: String): Flow<SearchAppResult> = flow {
    if (!readsV1()) return@flow emitAll(v7.searchApp(keyword))
    emit(
      answered(SearchAppResult::Error) { SearchAppResult.Success(apps.search(query = keyword)) }
    )
  }

  // Failing to read suggestions reads as having none: the data source sees to it
  override fun getAutoCompleteSuggestions(keyword: String): Flow<AutoCompleteResult> = flow {
    if (!readsV1()) return@flow emitAll(v7.getAutoCompleteSuggestions(keyword))
    emit(AutoCompleteResult.Success(suggestions.suggest(query = keyword)))
  }

  override fun getTopSearchedApps(): Flow<PopularAppSearchResult> = flow {
    if (!readsV1()) return@flow emitAll(v7.getTopSearchedApps())
    emit(
      answered(PopularAppSearchResult::Error) {
        // A popular search is a name to search for: an app with none has nothing to offer
        PopularAppSearchResult.Success(
          collections.apps(slug = TOP_SEARCHED).map { it.name }.filter { it.isNotBlank() }
        )
      }
    )
  }

  // The apps themselves, to be installed where they are shown; none when they cannot be read
  override fun getPopularApps(): Flow<List<App>> = flow {
    if (!readsV1()) return@flow emitAll(v7.getPopularApps())
    emit(answered({ emptyList() }) { collections.apps(slug = TOP_SEARCHED) })
  }

  // The first page of the search, asked for no more than are shown; none when it cannot be read
  override fun searchFirstApps(keyword: String, limit: Int): Flow<List<App>> = flow {
    if (!readsV1()) return@flow emitAll(v7.searchFirstApps(keyword, limit))
    emit(
      answered({ emptyList() }) {
        apps.searchPage(query = keyword, limit = limit).items.take(limit)
      }
    )
  }

  override fun getSearchHistory(): Flow<List<String>> = v7.getSearchHistory()

  override suspend fun addAppToSearchHistory(appName: String) =
    v7.addAppToSearchHistory(appName)

  override suspend fun removeAppFromSearchHistory(appName: String) =
    v7.removeAppFromSearchHistory(appName)

  private suspend fun readsV1() = surfaces.readsV1(Surface.SEARCH)

  private inline fun <T> answered(failed: (Throwable) -> T, read: () -> T): T =
    try {
      read()
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      failed(e)
    }

  private companion object {
    // The collection the service reserves for what people search for the most
    const val TOP_SEARCHED = "top-searched"
  }
}
