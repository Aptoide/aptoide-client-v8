package cm.aptoide.pt.feature_apps.data

import cm.aptoide.pt.aptoide_network.data.network.base_response.BaseV7DataListResponse
import cm.aptoide.pt.aptoide_network.data.network.base_response.DataList
import cm.aptoide.pt.device_api.paging.Page
import cm.aptoide.pt.device_api.paging.Pager
import cm.aptoide.pt.feature_apps.data.model.AppJSON
import cm.aptoide.pt.test.fakes.notFaked
import cm.aptoide.pt.test.gherkin.coScenario
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Test

// The apps of a category in an order the user picked: a backend that knows no order but its
// own answers as it always did, and v7 is asked for the order in the path where it was always
// asked for downloads.
@ExperimentalCoroutinesApi
internal class SortedCategoryAppsTest {

  @Test
  fun `A backend that knows no other order answers a sorted category as it always did`() =
    coScenario {
      m Given "a backend written before a category could be sorted"
      val backend = Unsorted()

      m When "the newest apps of a category are asked for, all at once and in pages"
      val apps = backend.getCategoryAppsList("action", sort = "latest")
      val pager = backend.categoryAppsPager("action", sort = "latest")

      m Then "it answers with the category as it always lists it"
      assertSame(backend.apps, apps)
      assertSame(backend.pager, pager)
      assertEquals(listOf("category:action", "pager:action"), backend.calls)
    }

  @Test
  fun `v7 is asked for the order picked, where it was asked for downloads`() = coScenario { scope ->
    m Given "the v7 repository"
    val v7 = V7()
    val repository = AptoideAppsListRepository(v7, "apps", Mapper(), scope.v7Scope())

    m When "the newest apps and then the apps from A to Z of a category are read"
    repository.getCategoryAppsList("action", sort = "latest")
    repository.getCategoryAppsList("action", sort = "alpha")

    m Then "each request names the category and the order picked"
    assertEquals(
      listOf("group_name=action/sort=latest", "group_name=action/sort=alpha"),
      v7.paths,
    )
  }

  @Test
  fun `The category of today is asked of v7 as it always was`() = coScenario { scope ->
    m Given "the v7 repository"
    val v7 = V7()
    val repository = AptoideAppsListRepository(v7, "apps", Mapper(), scope.v7Scope())

    m When "a category is read with no order picked"
    repository.getCategoryAppsList("action")

    m Then "it is asked by downloads, in the store, as before"
    assertEquals(listOf("group_name=action/sort=pdownloads"), v7.paths)
    assertEquals(listOf("apps"), v7.stores)
  }

  private fun TestScope.v7Scope() = CoroutineScope(UnconfinedTestDispatcher(testScheduler))

  private class Unsorted : AppsListRepository by notFaked() {
    val apps = listOf(randomApp)
    val pager = Pager { _ -> Page(listOf(randomApp), nextCursor = null) }
    val calls = mutableListOf<String>()

    override suspend fun getCategoryAppsList(categoryName: String): List<App> {
      calls += "category:$categoryName"
      return apps
    }

    override suspend fun categoryAppsPager(categoryName: String): Pager<App>? {
      calls += "pager:$categoryName"
      return pager
    }

    // The defaults of the interface, as a backend that does not override them has them
    override suspend fun getCategoryAppsList(categoryName: String, sort: String): List<App> =
      super.getCategoryAppsList(categoryName, sort)

    override suspend fun categoryAppsPager(categoryName: String, sort: String): Pager<App>? =
      super.categoryAppsPager(categoryName, sort)
  }

  private class Mapper : AppsListMapper {
    override fun map(appJSONs: List<AppJSON>): List<App> = emptyList()
  }

  private class V7 : AptoideAppsListRepository.Retrofit by notFaked() {
    val paths = mutableListOf<String>()
    val stores = mutableListOf<String?>()

    override suspend fun getAppsList(
      path: String,
      storeName: String?,
      bypassCache: String?,
    ): BaseV7DataListResponse<AppJSON> {
      paths += path
      stores += storeName
      return BaseV7DataListResponse<AppJSON>().apply { datalist = DataList(list = emptyList()) }
    }
  }
}
