package cm.aptoide.pt.feature_apps.domain

import cm.aptoide.pt.device_api.paging.Page
import cm.aptoide.pt.device_api.paging.Pager
import cm.aptoide.pt.feature_apps.data.App
import cm.aptoide.pt.feature_apps.data.AppsListRepository
import cm.aptoide.pt.feature_apps.data.randomApp
import cm.aptoide.pt.test.fakes.notFaked
import cm.aptoide.pt.test.gherkin.coScenario
import kotlinx.coroutines.ExperimentalCoroutinesApi
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Test

// The apps of a category, as its screen reads them: in pages where the backend has pages,
// all at once where it does not.
@ExperimentalCoroutinesApi
internal class CategoryAppsUseCaseTest {

  @Test
  fun `A backend that pages a category hands its pages to the screen`() = coScenario {
    m Given "a backend that pages the apps of a category"
    val pager = Pager { _ -> Page(listOf(randomApp), nextCursor = null) }
    val backend = Backend(pager)

    m When "the pages of a category are asked for"
    val served = CategoryAppsUseCase(backend).pager("action")

    m Then "they are the backend's, for that category"
    assertSame(pager, served)
    assertEquals(listOf("pager:action"), backend.calls)
  }

  @Test
  fun `A backend that does not page answers the category all at once`() = coScenario {
    m Given "a backend with no pages"
    val backend = Backend(pager = null)
    val useCase = CategoryAppsUseCase(backend)

    m When "the pages are asked for, and then the whole list"
    val served = useCase.pager("action")
    val apps = useCase.getAppsList("action")

    m Then "there are no pages, and the list is the backend's"
    assertNull(served)
    assertSame(backend.apps, apps)
    assertEquals(listOf("pager:action", "category:action"), backend.calls)
  }

  @Test
  fun `A category sorted by the user is read in that order, in pages and all at once`() =
    coScenario {
      m Given "a backend that pages the apps of a category"
      val pager = Pager { _ -> Page(listOf(randomApp), nextCursor = null) }
      val backend = Backend(pager)

      m When "the newest apps of a category are asked for, in pages and then all at once"
      val useCase = CategoryAppsUseCase(backend).sortedBy("latest")
      val served = useCase.pager("action")
      val apps = useCase.getAppsList("action")

      m Then "the backend is asked for that category in that order, both ways"
      assertSame(pager, served)
      assertSame(backend.apps, apps)
      assertEquals(listOf("pager:action:latest", "category:action:latest"), backend.calls)
    }

  @Test
  fun `A list that never paged still does not`() = coScenario {
    // Every other list of apps, written before pages existed
    m Given "a use case that says nothing about pages"
    val useCase = object : AppsListUseCase {
      override suspend fun getAppsList(source: String): List<App> = emptyList()
    }

    m When "it is asked for pages"
    val pager = useCase.pager("x")

    m Then "it has none"
    assertNull(pager)
  }

  private class Backend(private val pager: Pager<App>?) : AppsListRepository by notFaked() {
    val apps = listOf(randomApp)
    val calls = mutableListOf<String>()

    override suspend fun getCategoryAppsList(categoryName: String): List<App> {
      calls += "category:$categoryName"
      return apps
    }

    override suspend fun categoryAppsPager(categoryName: String): Pager<App>? {
      calls += "pager:$categoryName"
      return pager
    }

    override suspend fun getCategoryAppsList(categoryName: String, sort: String): List<App> {
      calls += "category:$categoryName:$sort"
      return apps
    }

    override suspend fun categoryAppsPager(categoryName: String, sort: String): Pager<App>? {
      calls += "pager:$categoryName:$sort"
      return pager
    }
  }
}
