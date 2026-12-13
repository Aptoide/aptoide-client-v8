package cm.aptoide.pt.feature_editorial

import cm.aptoide.pt.aptoide_network.domain.UrlsCache
import cm.aptoide.pt.aptoide_network.domain.UrlsCacheInitializer
import cm.aptoide.pt.device_api.paging.Page
import cm.aptoide.pt.device_api.paging.Pager
import cm.aptoide.pt.feature_editorial.data.EditorialRepository
import cm.aptoide.pt.feature_editorial.domain.Article
import cm.aptoide.pt.feature_editorial.domain.ArticleComment
import cm.aptoide.pt.feature_editorial.domain.ArticleComments
import cm.aptoide.pt.feature_editorial.domain.ArticleMeta
import cm.aptoide.pt.feature_editorial.domain.ArticleType

internal fun article(id: String, slug: String? = null) = Article(
  id = id,
  title = "Title of $id",
  caption = "",
  subtype = ArticleType.NEWS,
  image = "",
  date = "",
  views = 0,
  relatedTag = "",
  content = emptyList(),
  slug = slug,
)

internal fun meta(id: String) = ArticleMeta(
  id = id,
  title = "Title of $id",
  url = "",
  caption = "",
  summary = "",
  image = "",
  subtype = ArticleType.NEWS,
  date = "",
  views = 0,
)

internal fun metas(vararg ids: String) = ids.map(::meta)

internal fun comment(id: String) =
  ArticleComment(id = id, author = null, body = "Body of $id", date = "", edited = false)

internal fun urlsCache(vararg known: Pair<String, String>) = UrlsCache(
  object : UrlsCacheInitializer {
    override suspend fun initialise(): Map<String, String> = known.toMap()
  }
)

/** Pages served in order, each asked by the cursor the one before gave. */
internal class Pages<T>(private vararg val pages: Page<T>) {
  val asked = mutableListOf<String?>()
  private var served = 0

  /** What the next read does before it answers: fail, or wait. Used once. */
  var before: (suspend () -> Unit)? = null

  // A read that fails serves nothing: the page it was for is the next one served
  fun pager(): Pager<T> = Pager { cursor ->
    asked += cursor
    before?.also { before = null }?.invoke()
    pages[served++]
  }
}

internal fun <T> page(vararg items: T, next: String? = null) = Page(items.toList(), next)

/**
 * A repository that reads articles the way v7 does, by url, and knows nothing of slugs,
 * pages or comments: what every one was before the new services.
 */
internal open class UrlEditorialRepository(
  private val list: suspend () -> List<ArticleMeta> = { emptyList() },
) : EditorialRepository {
  val articleUrls = mutableListOf<String>()
  val listUrls = mutableListOf<Pair<String, String?>>()

  override suspend fun getLatestArticle(): List<ArticleMeta> = list().take(1)

  override suspend fun getArticle(editorialUrl: String): Article {
    articleUrls += editorialUrl
    return article(id = "from-url")
  }

  override suspend fun getArticlesMeta(
    editorialWidgetUrl: String,
    subtype: String?,
  ): List<ArticleMeta> {
    listUrls += editorialWidgetUrl to subtype
    return list()
  }

  override suspend fun getRelatedArticlesMeta(packageName: String): List<ArticleMeta> = list()
}

/** A repository that also reads by slug, a page at a time, and has comments. */
internal class SlugEditorialRepository(
  private val articles: Pages<ArticleMeta>? = null,
  private val comments: Pages<ArticleComment>? = null,
  private val commentsTotal: Int? = null,
) : UrlEditorialRepository() {
  val slugs = mutableListOf<String>()
  val pagersAsked = mutableListOf<String?>()
  val commentsAsked = mutableListOf<String>()

  override suspend fun getArticleBySlug(slug: String): Article {
    slugs += slug
    return article(id = slug, slug = slug)
  }

  override suspend fun articlesPager(subtype: String?): Pager<ArticleMeta>? {
    pagersAsked += subtype
    return articles?.pager()
  }

  override suspend fun commentsOf(slug: String): ArticleComments? {
    commentsAsked += slug
    return comments?.let { ArticleComments(it.pager()) { commentsTotal } }
  }
}
