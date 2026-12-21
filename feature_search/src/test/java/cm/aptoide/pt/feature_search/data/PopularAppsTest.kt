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
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.toList
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import retrofit2.Response
import java.io.IOException

// The popular apps of the search start screen: whole apps, so that they can be installed where
// they are shown, read from the store's popular searches. Search itself may go without the
// store's name (Aptoide searches the whole catalog); this list never does, since without it
// the service answers nothing. Failing to read it is having none.
internal class PopularAppsTest {

  @Test
  fun `A backend that offers no popular apps has none`() = coScenario {
    m Given "a search repository that leaves the popular apps out"
    val repository: SearchRepository = WithoutPopularApps()

    m When "the popular apps are read"
    val apps = repository.getPopularApps().toList()

    m Then "there is one answer, and it is empty"
    assertEquals(listOf(emptyList<App>()), apps)
  }

  @Test
  fun `The popular apps are the apps the store answers, in its order`() = coScenario {
    m Given "a store whose popular searches are two apps"
    val remote = Remote(Response.success(listing("com.b", "com.a")))

    m When "the popular apps are read"
    val apps = repository(remote).getPopularApps().first()

    m Then "both come back whole, in the store's order"
    assertEquals(listOf("com.b", "com.a"), apps.map { it.packageName })
  }

  @Test
  fun `A refused read of the popular apps is none`() = coScenario {
    m Given "a store that answers the popular apps with an error"
    val remote = Remote(Response.error(502, "{}".toResponseBody("application/json".toMediaType())))

    m When "the popular apps are read"
    val apps = repository(remote).getPopularApps().toList()

    m Then "there is one answer, and it is empty"
    assertEquals(listOf(emptyList<App>()), apps)
  }

  @Test
  fun `A popular apps read that cannot reach the store is none`() = coScenario {
    m Given "a store that cannot be reached"
    val remote = Remote(failure = IOException("timeout"))

    m When "the popular apps are read"
    val apps = repository(remote).getPopularApps().toList()

    m Then "there is one answer, and it is empty"
    assertEquals(listOf(emptyList<App>()), apps)
  }

  @Test
  fun `The popular apps are asked with the store's name even when search goes without it`() =
    coScenario {
      m Given "a build whose search is not held to its store, the store being 'apps'"
      val service = Service()
      val remote = SearchRetrofitService(service, Store(addsStore = false, name = "apps"))

      m When "a search is made and the popular apps are read"
      remote.searchApp("telegram")
      remote.getPopularApps()

      m Then "the search goes without the store and the popular apps with it"
      assertEquals(listOf("search:telegram:null", "popular:apps"), service.calls)
    }

  @Test
  fun `A build whose search is held to its store asks the popular apps of the same store`() =
    coScenario {
      m Given "a build whose search is held to the store 'aptoide-games'"
      val service = Service()
      val remote = SearchRetrofitService(service, Store(addsStore = true, name = "aptoide-games"))

      m When "the popular apps are read"
      remote.getPopularApps()

      m Then "they are asked of that store"
      assertEquals(listOf("popular:aptoide-games"), service.calls)
    }

  private fun repository(remote: RemoteSearchRepository) = AptoideSearchRepository(
    mapper = Mapper(),
    searchHistoryRepository = History(),
    remoteSearchRepository = remote,
    autoCompleteSuggestionsRepository = object : AutoCompleteSuggestionsRepository {
      override fun getAutoCompleteSuggestions(keyword: String): Flow<AutoCompleteResult> =
        emptyFlow()
    },
  )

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
    override fun getSearchHistory(): Flow<List<SearchHistoryEntity>> = emptyFlow()

    override fun addAppToSearchHistory(searchHistory: SearchHistoryEntity) = Unit

    override fun removeAppFromSearchHistory(appName: String) = Unit
  }

  private class Remote(
    private val popular: Response<BaseV7DataListResponse<AppJSON>>? = null,
    private val failure: Throwable? = null,
  ) : RemoteSearchRepository {
    override suspend fun getTopSearchedApps() = error("not asked")

    override suspend fun searchApp(keyword: String) = error("not asked")

    override suspend fun searchApp(keyword: String, limit: Int) = error("not asked")

    override suspend fun getPopularApps(): Response<BaseV7DataListResponse<AppJSON>> {
      failure?.let { throw it }
      return popular!!
    }
  }

  private class Store(private val addsStore: Boolean, private val name: String) :
    SearchStoreManager {
    override fun shouldAddStore() = addsStore

    override fun getStore() = name
  }

  private class Service : SearchAppRetrofitService {
    val calls = mutableListOf<String>()

    override suspend fun searchApp(
      query: String,
      limit: Int,
      storeName: String?,
    ): Response<BaseV7DataListResponse<AppJSON>> {
      calls += "search:$query:$storeName"
      return Response.success(BaseV7DataListResponse())
    }

    override suspend fun getPopularSearch(
      storeName: String?,
    ): Response<BaseV7DataListResponse<AppJSON>> {
      calls += "popular:$storeName"
      return Response.success(BaseV7DataListResponse())
    }
  }

  private class WithoutPopularApps : SearchRepository {
    override fun searchApp(keyword: String): Flow<SearchAppResult> = emptyFlow()

    override fun getSearchHistory(): Flow<List<String>> = emptyFlow()

    override suspend fun addAppToSearchHistory(appName: String) = Unit

    override suspend fun removeAppFromSearchHistory(appName: String) = Unit

    override fun getAutoCompleteSuggestions(keyword: String): Flow<AutoCompleteResult> =
      emptyFlow()

    override fun getTopSearchedApps(): Flow<PopularAppSearchResult> = emptyFlow()
  }
}
