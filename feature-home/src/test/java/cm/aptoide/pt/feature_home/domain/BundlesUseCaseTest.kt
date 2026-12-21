package cm.aptoide.pt.feature_home.domain

import cm.aptoide.pt.aptoide_network.domain.UrlsCache
import cm.aptoide.pt.aptoide_network.domain.UrlsCacheInitializer
import cm.aptoide.pt.feature_home.data.HomeSource
import cm.aptoide.pt.feature_home.data.WidgetsRepository
import cm.aptoide.pt.test.gherkin.coScenario
import kotlinx.coroutines.ExperimentalCoroutinesApi
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.util.Optional

// The rows of the home: of a source of whole homes where a build has one that serves it,
// of v7 otherwise.
@ExperimentalCoroutinesApi
internal class BundlesUseCaseTest {

  @Test
  fun `A build with no source of whole homes reads the rows of v7`() = coScenario {
    m Given "the rows of v7 and no other source"
    val v7 = Widgets(widget("apps-group-trending"))
    val useCase = BundlesUseCase(v7, urlsCache(), Optional.empty())

    m When "the home is read"
    val rows = useCase.getHomeBundles()

    m Then "its rows are those of v7"
    assertEquals(listOf("apps-group-trending"), rows.map { it.tag })
  }

  @Test
  fun `A source that serves the home answers it, and v7 is not asked`() = coScenario {
    m Given "a source that serves the home"
    val v7 = Widgets(widget("apps-group-trending"))
    val source = Source(listOf(row("home-app_collection-1")))
    val useCase = BundlesUseCase(v7, urlsCache(), Optional.of(source))

    m When "the home is read, and then read anew by the person"
    val rows = useCase.getHomeBundles()
    useCase.getHomeBundles(refresh = true)

    m Then "its rows are the source's"
    assertEquals(listOf("home-app_collection-1"), rows.map { it.tag })
    m And "the source was told which read was a refresh"
    assertEquals(listOf(false, true), source.refreshes)
    m And "v7 was not asked"
    assertEquals(0, v7.asked)
  }

  @Test
  fun `A source that does not serve the home leaves it to v7`() = coScenario {
    m Given "a source that serves nothing"
    val v7 = Widgets(widget("apps-group-trending"))
    val useCase = BundlesUseCase(v7, urlsCache(), Optional.of(Source(served = null)))

    m When "the home is read"
    val rows = useCase.getHomeBundles()

    m Then "its rows are those of v7"
    assertEquals(listOf("apps-group-trending"), rows.map { it.tag })
  }

  @Test
  fun `A part of a home is read from v7, whatever the source serves`() = coScenario {
    // Only v7 has homes in parts, which only the older app asks for
    m Given "a source that serves the home"
    val v7 = Widgets(widget("apps-group-games"))
    val source = Source(listOf(row("home-app_collection-1")))
    val useCase = BundlesUseCase(v7, urlsCache(), Optional.of(source))

    m When "a part of the home is read"
    val rows = useCase.getHomeBundles(context = "home_games")

    m Then "its rows are those of v7, and the source was not asked"
    assertEquals(listOf("apps-group-games"), rows.map { it.tag })
    assertEquals(emptyList<Boolean>(), source.refreshes)
  }

  @Test
  fun `A source that fails fails the home, and v7 is not asked instead`() = coScenario {
    m Given "a source that fails"
    val v7 = Widgets(widget("apps-group-trending"))
    val failure = IllegalStateException("the service is down")
    val useCase = BundlesUseCase(v7, urlsCache(), Optional.of(Source(failure = failure)))

    m When "the home is read"
    val failed = runCatching { useCase.getHomeBundles() }.exceptionOrNull()

    m Then "it fails as the source did, and v7 was not asked"
    assertEquals(failure, failed)
    assertEquals(0, v7.asked)
  }

  @Test
  fun `What a source's rows offer more of is kept for the screen that shows it`() =
    coScenario {
      m Given "a source whose row offers to see all of a collection"
      val source = Source(
        listOf(row("home-top-royale", more = "newservices/listApps/collection=top-royale"))
      )
      val urls = urlsCache()
      val useCase = BundlesUseCase(Widgets(), urls, Optional.of(source))

      m When "the home is read"
      useCase.getHomeBundles()

      m Then "the url is found by the tag of what the row offers, for the fifty a row's rest is"
      assertEquals(
        "newservices/listApps/collection=top-royale/limit=50",
        urls.get("home-top-royale-more"),
      )
    }

  @Test
  fun `Keeping a source's urls does not stand in for the urls v7 gives`() = coScenario {
    // The cache reads the urls of v7 the first time it is asked while it holds none of them:
    // other screens find theirs that way, whatever home is shown
    m Given "a source whose row offers more, and urls only v7 gives"
    val source = Source(
      listOf(row("home-top-royale", more = "newservices/listApps/collection=top-royale"))
    )
    val urls = urlsCache(ofV7 = mapOf("apps-group-trending-more" to "listApps/group=trending"))
    val useCase = BundlesUseCase(Widgets(), urls, Optional.of(source))

    m When "the home is read, and then an url of v7 is asked for"
    useCase.getHomeBundles()
    val ofV7 = urls.get("apps-group-trending-more")

    m Then "it is found, and so is the row's"
    assertEquals("listApps/group=trending", ofV7)
    assertEquals(
      "newservices/listApps/collection=top-royale/limit=50",
      urls.get("home-top-royale-more"),
    )
  }

  @Test
  fun `A home read anew marks what its rows offer to be read anew too`() = coScenario {
    m Given "a home read from a source whose row offers more"
    val source = Source(
      listOf(row("home-top-royale", more = "newservices/listApps/collection=top-royale"))
    )
    val urls = urlsCache()
    BundlesUseCase(Widgets(), urls, Optional.of(source)).getHomeBundles()

    m When "everything kept is marked as old, as a pull to refresh does"
    urls.invalidate()

    m Then "the rest of the row is among what is to be read anew, once"
    assertTrue(urls.isInvalid("home-top-royale-more"))
    assertFalse(urls.isInvalid("home-top-royale-more"))
  }

  private fun urlsCache(ofV7: Map<String, String> = emptyMap()) =
    UrlsCache(object : UrlsCacheInitializer {
      override suspend fun initialise(): Map<String, String> = ofV7
    })

  private fun widget(tag: String) = Widget(
    title = "Title of $tag",
    type = WidgetType.APPS_GROUP,
    layout = WidgetLayout.GRID,
    view = null,
    tag = tag,
    action = null,
    icon = null,
    graphic = null,
    background = null,
    url = null,
  )

  private fun row(tag: String, more: String? = null) = Bundle(
    title = "Title of $tag",
    actions = listOfNotNull(
      more?.let { WidgetAction(type = WidgetActionType.BUTTON, tag = "$tag-more", url = it) }
    ),
    type = Type.APP_GRID,
    tag = tag,
  )

  private class Widgets(private vararg val widgets: Widget) : WidgetsRepository {
    var asked = 0

    override suspend fun getStoreWidgets(context: String?, bypassCache: Boolean): List<Widget> {
      asked++
      return widgets.toList()
    }
  }

  private class Source(
    private val served: List<Bundle>? = null,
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
