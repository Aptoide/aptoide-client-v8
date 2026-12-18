package cm.aptoide.pt.feature_search.data

import cm.aptoide.pt.aptoide_network.data.network.base_response.BaseV7DataListResponse
import cm.aptoide.pt.aptoide_network.data.network.base_response.DataList
import cm.aptoide.pt.feature_apps.data.App
import cm.aptoide.pt.feature_apps.data.AppMapper
import cm.aptoide.pt.feature_apps.data.model.AppJSON
import cm.aptoide.pt.feature_apps.data.randomApp
import cm.aptoide.pt.feature_search.data.database.SearchHistoryRepository
import cm.aptoide.pt.feature_search.data.database.model.SearchHistoryEntity
import cm.aptoide.pt.feature_search.data.network.RemoteSearchRepository
import cm.aptoide.pt.feature_search.data.network.service.SearchRetrofitService
import cm.aptoide.pt.feature_search.data.network.service.SearchRetrofitService.SearchAppRetrofitService
import cm.aptoide.pt.feature_search.domain.repository.SearchRepository
import cm.aptoide.pt.feature_search.domain.repository.SearchRepository.AutoCompleteResult
import cm.aptoide.pt.feature_search.domain.repository.SearchRepository.PopularAppSearchResult
import cm.aptoide.pt.feature_search.domain.repository.SearchRepository.SearchAppResult
import cm.aptoide.pt.feature_search.domain.repository.SearchStoreManager
import cm.aptoide.pt.test.gherkin.coScenario
import com.google.gson.Gson
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.toList
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import retrofit2.Response
import java.io.IOException

// The first apps of a search, shown while the user is still typing: a few, asked of the same
// search and the same store as the full search, so that they are the ones it would show
// first. They are no search of the user's: nothing is kept in the history. Failing to read
// them is having none.
internal class SearchFirstAppsTest {

  @Test
  fun `A backend that offers no first apps has none`() = coScenario {
    m Given "a search repository that leaves the first apps out"
    val repository: SearchRepository = WithoutFirstApps()

    m When "the first apps of a search are read"
    val apps = repository.searchFirstApps("mob", 3).toList()

    m Then "there is one answer, and it is empty"
    assertEquals(listOf(emptyList<App>()), apps)
  }

  @Test
  fun `The first apps are asked with the limit, and answered in the store's order`() =
    coScenario {
      m Given "a store whose search answers two apps"
      val remote = Remote(Response.success(listing("com.b", "com.a")))
      val history = History()

      m When "the first three apps of 'mob' are read"
      val apps = repository(remote, history).searchFirstApps("mob", 3).toList()

      m Then "the search was asked for three apps of 'mob', once"
      assertEquals(listOf("mob:3"), remote.calls)
      m And "both apps come back whole, in the store's order, in one answer"
      assertEquals(listOf(listOf("com.b", "com.a")), apps.packages())
      m And "nothing was kept in the search history"
      assertTrue(history.added.isEmpty())
    }

  @Test
  fun `A store that answers more than the limit gives only the first ones`() = coScenario {
    m Given "a store whose search answers four apps when asked for two"
    val remote = Remote(Response.success(listing("com.a", "com.b", "com.c", "com.d")))

    m When "the first two apps are read"
    val apps = repository(remote).searchFirstApps("mob", 2).toList()

    m Then "the first two come back"
    assertEquals(listOf(listOf("com.a", "com.b")), apps.packages())
  }

  @Test
  fun `A refused search of the first apps is none`() = coScenario {
    m Given "a store that answers the search with an error"
    val remote = Remote(Response.error(502, "{}".toResponseBody("application/json".toMediaType())))

    m When "the first apps are read"
    val apps = repository(remote).searchFirstApps("mob", 3).toList()

    m Then "there is one answer, and it is empty"
    assertEquals(listOf(emptyList<App>()), apps)
  }

  @Test
  fun `A search of the first apps that cannot reach the store is none`() = coScenario {
    m Given "a store that cannot be reached"
    val remote = Remote(failure = IOException("timeout"))

    m When "the first apps are read"
    val apps = repository(remote).searchFirstApps("mob", 3).toList()

    m Then "there is one answer, and it is empty"
    assertEquals(listOf(emptyList<App>()), apps)
  }

  @Test
  fun `On a build whose search goes without its store, so do the first apps`() = coScenario {
    m Given "a build whose search is not held to its store 'apps', which answers 25 results"
    val service = Service()
    val remote = SearchRetrofitService(service, Store(addsStore = false, name = "apps"))

    m When "a search is made and its first three apps are read"
    remote.searchApp("telegram")
    remote.searchApp("tele", 3)

    m Then "both go without the store, the full one with its limit and the first with three"
    assertEquals(listOf("telegram:25:null", "tele:3:null"), service.calls)
  }

  @Test
  fun `On a build whose search is held to its store, so are the first apps`() = coScenario {
    m Given "a build whose search is held to the store 'aptoide-games', answering 60 results"
    val service = Service()
    val remote = SearchRetrofitService(
      service,
      Store(addsStore = true, name = "aptoide-games", limit = 60)
    )

    m When "a search is made and its first three apps are read"
    remote.searchApp("roblox")
    remote.searchApp("rob", 3)

    m Then "both are asked of that store, each with its limit"
    assertEquals(listOf("roblox:60:aptoide-games", "rob:3:aptoide-games"), service.calls)
  }

  private fun repository(remote: RemoteSearchRepository, history: History = History()) =
    AptoideSearchRepository(
      mapper = Mapper(),
      searchHistoryRepository = history,
      remoteSearchRepository = remote,
      autoCompleteSuggestionsRepository = object : AutoCompleteSuggestionsRepository {
        override fun getAutoCompleteSuggestions(keyword: String): Flow<AutoCompleteResult> =
          emptyFlow()
      },
    )

  private fun List<List<App>>.packages() = map { answer -> answer.map { it.packageName } }

  private fun listing(vararg packages: String) = BaseV7DataListResponse<AppJSON>().apply {
    // An app as the service writes it: only what the mapper below reads
    datalist = DataList(
      list = packages.map {
        Gson().fromJson("""{"package":"$it","name":"$it"}""", AppJSON::class.java)
      }
    )
  }

  private class Mapper : AppMapper {
    override fun map(appJSON: AppJSON, adListId: String): App =
      randomApp.copy(packageName = appJSON.packageName!!, name = appJSON.name!!)
  }

  private class History : SearchHistoryRepository {
    val added = mutableListOf<String>()

    override fun getSearchHistory(): Flow<List<SearchHistoryEntity>> = emptyFlow()

    override fun addAppToSearchHistory(searchHistory: SearchHistoryEntity) {
      added += searchHistory.appName
    }

    override fun removeAppFromSearchHistory(appName: String) = Unit
  }

  private class Remote(
    private val answer: Response<BaseV7DataListResponse<AppJSON>>? = null,
    private val failure: Throwable? = null,
  ) : RemoteSearchRepository {
    val calls = mutableListOf<String>()

    override suspend fun getTopSearchedApps() = error("not asked")

    override suspend fun getPopularApps() = error("not asked")

    override suspend fun searchApp(keyword: String) = error("not asked")

    override suspend fun searchApp(
      keyword: String,
      limit: Int,
    ): Response<BaseV7DataListResponse<AppJSON>> {
      calls += "$keyword:$limit"
      failure?.let { throw it }
      return answer!!
    }
  }

  private class Store(
    private val addsStore: Boolean,
    private val name: String,
    private val limit: Int? = null,
  ) : SearchStoreManager {
    override fun shouldAddStore() = addsStore

    override fun getStore() = name

    override fun searchResultLimit() = limit ?: super.searchResultLimit()
  }

  private class Service : SearchAppRetrofitService {
    val calls = mutableListOf<String>()

    override suspend fun searchApp(
      query: String,
      limit: Int,
      storeName: String?,
    ): Response<BaseV7DataListResponse<AppJSON>> {
      calls += "$query:$limit:$storeName"
      return Response.success(BaseV7DataListResponse())
    }

    override suspend fun getPopularSearch(
      storeName: String?,
    ): Response<BaseV7DataListResponse<AppJSON>> = error("not asked")
  }

  private class WithoutFirstApps : SearchRepository {
    override fun searchApp(keyword: String): Flow<SearchAppResult> = emptyFlow()

    override fun getSearchHistory(): Flow<List<String>> = emptyFlow()

    override suspend fun addAppToSearchHistory(appName: String) = Unit

    override suspend fun removeAppFromSearchHistory(appName: String) = Unit

    override fun getAutoCompleteSuggestions(keyword: String): Flow<AutoCompleteResult> =
      emptyFlow()

    override fun getTopSearchedApps(): Flow<PopularAppSearchResult> = emptyFlow()
  }
}
