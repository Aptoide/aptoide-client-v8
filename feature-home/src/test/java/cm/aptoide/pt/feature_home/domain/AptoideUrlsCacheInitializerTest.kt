package cm.aptoide.pt.feature_home.domain

import cm.aptoide.pt.feature_editorial.data.EditorialRepository
import cm.aptoide.pt.feature_home.data.HomeSource
import cm.aptoide.pt.feature_home.data.WidgetsRepository
import cm.aptoide.pt.test.fakes.notFaked
import cm.aptoide.pt.test.gherkin.coScenario
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

// The urls the cache starts from when it is asked while it holds none: a screen Android
// brings back after closing the app is shown with no home read before it.
@ExperimentalCoroutinesApi
internal class AptoideUrlsCacheInitializerTest {

  private val v7Row = Widget(
    title = "Trending",
    type = WidgetType.APPS_GROUP,
    layout = WidgetLayout.GRID,
    view = "listApps/group=trending",
    tag = "apps-group-trending",
    action = listOf(
      WidgetAction(
        type = WidgetActionType.BUTTON,
        tag = "apps-group-trending-more",
        url = "listApps/group=trending",
      )
    ),
    icon = null,
    graphic = null,
    background = null,
    url = null,
  )

  private val wholeHomeRow = Bundle(
    title = "Best BR games",
    actions = listOf(
      WidgetAction(
        type = WidgetActionType.BUTTON,
        tag = "home-top-royale-more",
        url = "newservices/listApps/collection=top-royale",
      )
    ),
    type = Type.APP_GRID,
    tag = "home-top-royale",
  )

  @Test
  fun `A build with no source of whole homes starts from the urls of v7`() = coScenario {
    m Given "the rows of v7 and no other source"
    val initializer = AptoideUrlsCacheInitializer(Widgets(v7Row), notFaked(), homeSource = null)

    m When "the urls are read"
    val urls = initializer.initialise()

    m Then "they are those of the rows of v7"
    assertEquals("listApps/group=trending", urls["apps-group-trending"])
    assertEquals("listApps/group=trending/limit=50", urls["apps-group-trending-more"])
  }

  @Test
  fun `What the rows of a home served whole offer more of is among the urls`() = coScenario {
    m Given "the rows of v7, and a source serving a home whose row offers to see all"
    val source = Source(listOf(wholeHomeRow))
    val initializer = AptoideUrlsCacheInitializer(Widgets(v7Row), notFaked(), source)

    m When "the urls are read"
    val urls = initializer.initialise()

    m Then "the rest of the row is found by its tag, for the fifty a row's rest is"
    assertEquals(
      "newservices/listApps/collection=top-royale/limit=50",
      urls["home-top-royale-more"],
    )
    m And "the urls of v7 are there as before"
    assertEquals("listApps/group=trending/limit=50", urls["apps-group-trending-more"])
    m And "the home was read as kept, not anew"
    assertEquals(listOf(false), source.refreshes)
  }

  @Test
  fun `A source that does not serve the home adds nothing`() = coScenario {
    m Given "a source that leaves the home to v7"
    val initializer = AptoideUrlsCacheInitializer(Widgets(v7Row), notFaked(), Source(null))

    m When "the urls are read"
    val urls = initializer.initialise()

    m Then "they are those of v7 alone"
    assertEquals("listApps/group=trending/limit=50", urls["apps-group-trending-more"])
    assertNull(urls["home-top-royale-more"])
  }

  @Test
  fun `A home that cannot be read leaves the urls of v7 as they are`() = coScenario {
    // Other screens find their urls of v7 here: what the new services fail is not theirs
    m Given "a source whose home cannot be read"
    val source = Source(served = null, failure = IllegalStateException("the service is down"))
    val initializer = AptoideUrlsCacheInitializer(Widgets(v7Row), notFaked(), source)

    m When "the urls are read"
    val urls = runCatching { initializer.initialise() }

    m Then "they are those of v7, and nothing failed"
    assertEquals(
      "listApps/group=trending/limit=50",
      urls.getOrNull()?.get("apps-group-trending-more"),
    )
  }

  @Test
  fun `A read that is given up is given up`() = coScenario {
    m Given "a source whose read is cancelled"
    val source = Source(served = null, failure = CancellationException("left the screen"))
    val initializer = AptoideUrlsCacheInitializer(Widgets(v7Row), notFaked(), source)

    m When "the urls are read"
    val given = runCatching { initializer.initialise() }.exceptionOrNull()

    m Then "the cancellation goes on, instead of passing for a home with nothing to offer"
    assertInstanceOf(CancellationException::class.java, given)
  }

  private class Widgets(private vararg val widgets: Widget) : WidgetsRepository {
    override suspend fun getStoreWidgets(context: String?, bypassCache: Boolean): List<Widget> =
      widgets.toList()
  }

  private class Source(
    private val served: List<Bundle>?,
    private val failure: Throwable? = null,
  ) : HomeSource {
    val refreshes = mutableListOf<Boolean>()

    override suspend fun bundles(refresh: Boolean): List<Bundle>? {
      refreshes += refresh
      failure?.let { throw it }
      return served
    }
  }
}
