package com.aptoide.android.aptoidegames.newservices

import cm.aptoide.pt.device_api.catalog.CatalogVariant
import cm.aptoide.pt.device_api.editorial.generated.api.EditorialsApi
import cm.aptoide.pt.device_api.editorial.generated.model.CommentResponse
import cm.aptoide.pt.device_api.editorial.generated.model.CommentsListResponse
import cm.aptoide.pt.device_api.editorial.generated.model.EditorialListItemResponse
import cm.aptoide.pt.device_api.editorial.generated.model.EditorialListResponse
import cm.aptoide.pt.device_api.editorial.generated.model.EditorialResponse
import cm.aptoide.pt.device_api.editorial.generated.model.Subtype
import cm.aptoide.pt.device_api.error.DeviceApiException
import cm.aptoide.pt.feature_editorial.data.EditorialRepository
import cm.aptoide.pt.feature_editorial.data.deviceapi.DeviceApiEditorialDataSource
import cm.aptoide.pt.feature_editorial.domain.Article
import cm.aptoide.pt.feature_editorial.domain.ArticleMeta
import cm.aptoide.pt.feature_editorial.domain.ArticleType
import cm.aptoide.pt.feature_flags.domain.FeatureFlags
import cm.aptoide.pt.test.fakes.notFaked
import cm.aptoide.pt.test.gherkin.coScenario
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import retrofit2.HttpException
import retrofit2.Response

// The articles of the direct builds. While their switch and the app view's say so, the
// lists, the articles opened by slug and their comments are the new services'. An article
// addressed by the url of a v7 card is v7's whatever the switch says: the v7 home places
// such cards until the home moves too.
@ExperimentalCoroutinesApi
internal class SwitchedEditorialRepositoryTest {

  @Test
  fun `An article is read by its slug from the new services`() = coScenario { scope ->
    m Given "everything on the new services"
    val world = World(scope)

    m When "the article of a slug is read"
    val article = world.repository.getArticleBySlug("app-of-the-week")

    m Then "the new services answer by that slug, and v7 is not asked"
    assertEquals(listOf("article:app-of-the-week"), world.service.calls)
    assertEquals("app-of-the-week", article?.slug)
    assertTrue(world.v7.calls.isEmpty())
  }

  @Test
  fun `An article addressed by the url of its v7 card is v7's, switch or no switch`() =
    coScenario { scope ->
      m Given "everything on the new services"
      val world = World(scope)

      m When "an article is read by the url of its card"
      val article = world.repository.getArticle("card/get/id=841/store_name=apps")

      m Then "v7 answers, and neither the new services nor the config are asked"
      assertSame(world.v7.article, article)
      assertEquals(listOf("article:card/get/id=841/store_name=apps"), world.v7.calls)
      assertTrue(world.service.calls.isEmpty())
      assertTrue(world.flagsRead.isEmpty())
    }

  @Test
  fun `The articles are paged from the new services, by the kind asked`() = coScenario { scope ->
    m Given "everything on the new services"
    val world = World(scope)

    m When "the news are read a page at a time, and then the articles of no kind they know"
    val news = world.repository.articlesPager("NEWS")?.next()
    world.repository.articlesPager("PODCAST")?.next()
    world.repository.articlesPager(null)?.next()

    m Then "the first asks for the news, the others for every article"
    assertEquals(listOf("list:news", "list:null", "list:null"), world.service.calls)
    assertEquals(listOf("listed"), news?.items?.map { it.id })
    assertTrue(world.v7.calls.isEmpty())
  }

  @Test
  fun `A list read whole is the first articles of the new services, whatever its url`() =
    coScenario { scope ->
      // The url a list is asked by is a v7 address and says nothing to the new services
      m Given "everything on the new services"
      val world = World(scope)

      m When "a list is read by a v7 url, and the latest article is asked for"
      val list = world.repository.getArticlesMeta("user/action/item/cards/get/x", "NEWS")
      val latest = world.repository.getLatestArticle()

      m Then "both are the new services', the list by its kind"
      assertEquals(listOf("list:news", "list:null"), world.service.calls)
      assertEquals(listOf("listed"), list.map { it.id })
      assertEquals(listOf("listed"), latest.map { it.id })
      assertTrue(world.v7.calls.isEmpty())
    }

  @Test
  fun `The articles about an app and the comments of an article are the new services'`() =
    coScenario { scope ->
      m Given "everything on the new services"
      val world = World(scope)

      m When "the articles about an app and the comments of an article are read"
      val related = world.repository.getRelatedArticlesMeta("com.epicgames.fortnite")
      val comments = world.repository.commentsOf("app-of-the-week")?.pager?.next()

      m Then "the new services answer both"
      assertEquals(
        listOf("related:com.epicgames.fortnite", "comments:app-of-the-week"),
        world.service.calls,
      )
      assertEquals(listOf("listed"), related.map { it.id })
      assertEquals(listOf("c-1"), comments?.items?.map { it.id })
      assertTrue(world.v7.calls.isEmpty())
    }

  @Test
  fun `Sent back to v7, everything is v7's and nothing pages, by slug or has comments`() =
    coScenario { scope ->
      m Given "the articles sent back to v7"
      val world = World(scope, flags = mapOf("v1_editorial" to false))

      m When "everything is read"
      val bySlug = world.repository.getArticleBySlug("app-of-the-week")
      val pager = world.repository.articlesPager("NEWS")
      val comments = world.repository.commentsOf("app-of-the-week")
      val list = world.repository.getArticlesMeta("cards/get/x", "NEWS")
      val latest = world.repository.getLatestArticle()
      val related = world.repository.getRelatedArticlesMeta("a.game")

      m Then "there is no reading by slug, no paging and no comments"
      assertNull(bySlug)
      assertNull(pager)
      assertNull(comments)
      m And "v7 answers the rest as asked"
      assertSame(world.v7.list, list)
      assertSame(world.v7.list, latest)
      assertSame(world.v7.list, related)
      assertEquals(listOf("list:cards/get/x:NEWS", "latest", "related:a.game"), world.v7.calls)
      assertTrue(world.service.calls.isEmpty())
    }

  @Test
  fun `The articles read v7 while the app view does`() = coScenario { scope ->
    // An app an article of the new services writes about is named by package alone
    m Given "the app view sent back to v7 and the articles left on the new services"
    val world = World(scope, flags = mapOf("v1_appview" to false))

    m When "the articles are asked for a page at a time, by slug, with comments and about an app"
    val pager = world.repository.articlesPager(null)
    val bySlug = world.repository.getArticleBySlug("app-of-the-week")
    val comments = world.repository.commentsOf("app-of-the-week")
    world.repository.getRelatedArticlesMeta("a.game")

    m Then "v7 answers, which has no paging, slugs or comments"
    assertNull(pager)
    assertNull(bySlug)
    assertNull(comments)
    assertEquals(listOf("related:a.game"), world.v7.calls)
    assertTrue(world.service.calls.isEmpty())
  }

  @Test
  fun `A failure of the new services reaches the reader, and v7 is not tried`() =
    coScenario { scope ->
      m Given "new services that have no such article"
      val world = World(scope, failure = http(404))

      m When "the article of a slug is read"
      val failure = runCatching { world.repository.getArticleBySlug("nope") }.exceptionOrNull()

      m Then "it fails as the service said, with v7 left alone"
      assertInstanceOf(DeviceApiException.NotInVariant::class.java, failure)
      assertTrue(world.v7.calls.isEmpty())
    }

  @Test
  fun `No article about an app is an answer, not a reason to ask v7`() = coScenario { scope ->
    m Given "new services with no article at all"
    val world = World(scope, listed = emptyList())

    m When "the articles about an app are read"
    val related = world.repository.getRelatedArticlesMeta("a.game")

    m Then "there are none, and v7 is not asked"
    assertTrue(related.isEmpty())
    assertTrue(world.v7.calls.isEmpty())
  }

  private fun http(status: Int) = HttpException(
    Response.error<Any>(status, "{}".toResponseBody("application/problem+json".toMediaType()))
  )

  /** A direct build with its v7 and its config. */
  private class World(
    scope: TestScope,
    flags: Map<String, Boolean> = emptyMap(),
    listed: List<EditorialListItemResponse> = listOf(EditorialListItemResponse(slug = "listed")),
    failure: Throwable? = null,
  ) {
    val service = Service(listed, failure)
    val v7 = V7()
    val flagsRead = mutableListOf<String>()
    val repository = SwitchedEditorialRepository(
      v7 = v7,
      editorial = DeviceApiEditorialDataSource(
        api = service,
        variant = CatalogVariant.Whole,
        storeName = "apps",
        locale = { null },
        dispatcher = StandardTestDispatcher(scope.testScheduler),
      ),
      surfaces = SurfaceBackend(
        object : FeatureFlags {
          override suspend fun getFlag(key: String, default: Boolean): Boolean {
            flagsRead += key
            return flags[key] ?: default
          }
        },
        forced = null,
      ),
    )
  }

  private class Service(
    private val listed: List<EditorialListItemResponse>,
    private val failure: Throwable?,
  ) : EditorialsApi by notFaked() {
    val calls = mutableListOf<String>()

    override suspend fun listEditorials(
      locale: String?,
      app: String?,
      subtype: Subtype?,
      cursor: String?,
      limit: Int?,
      page: Int?,
      country: String?,
      variant: String?,
    ): EditorialListResponse {
      calls += if (app != null) "related:$app" else "list:${subtype?.value}"
      failure?.let { throw it }
      return EditorialListResponse(items = listed, nextCursor = null, total = listed.size)
    }

    override suspend fun getEditorial(slug: String, country: String?): EditorialResponse {
      calls += "article:$slug"
      failure?.let { throw it }
      return EditorialResponse(slug = slug, title = "From the new services")
    }

    override suspend fun listComments(
      slug: String,
      cursor: String?,
      limit: Int?,
    ): CommentsListResponse {
      calls += "comments:$slug"
      failure?.let { throw it }
      return CommentsListResponse(
        items = listOf(CommentResponse(id = "c-1", body = "Nice")),
        total = 1,
        nextCursor = null,
      )
    }
  }

  private class V7 : EditorialRepository {
    val list = listOf(
      ArticleMeta(
        id = "841",
        title = "From v7",
        url = "card/get/id=841",
        caption = "",
        summary = "",
        image = "",
        subtype = ArticleType.NEWS,
        date = "",
        views = 0,
      )
    )
    val article = Article(
      id = "841",
      title = "From v7",
      caption = "",
      subtype = ArticleType.NEWS,
      image = "",
      date = "",
      views = 0,
      relatedTag = "",
      content = emptyList(),
    )
    val calls = mutableListOf<String>()

    override suspend fun getLatestArticle(): List<ArticleMeta> {
      calls += "latest"
      return list
    }

    override suspend fun getArticle(editorialUrl: String): Article {
      calls += "article:$editorialUrl"
      return article
    }

    override suspend fun getArticlesMeta(
      editorialWidgetUrl: String,
      subtype: String?,
    ): List<ArticleMeta> {
      calls += "list:$editorialWidgetUrl:$subtype"
      return list
    }

    override suspend fun getRelatedArticlesMeta(packageName: String): List<ArticleMeta> {
      calls += "related:$packageName"
      return list
    }
  }
}
