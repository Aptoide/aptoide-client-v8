package cm.aptoide.pt.feature_editorial.data.deviceapi

import cm.aptoide.pt.device_api.catalog.CatalogVariant
import cm.aptoide.pt.device_api.editorial.generated.api.EditorialsApi
import cm.aptoide.pt.device_api.error.deviceApiCall
import cm.aptoide.pt.device_api.paging.Page
import cm.aptoide.pt.device_api.paging.Pager
import cm.aptoide.pt.feature_editorial.domain.Article
import cm.aptoide.pt.feature_editorial.domain.ArticleComment
import cm.aptoide.pt.feature_editorial.domain.ArticleComments
import cm.aptoide.pt.feature_editorial.domain.ArticleMeta
import cm.aptoide.pt.feature_editorial.domain.ArticleType
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

/**
 * Reads the articles of the catalog [variant] from the editorial service, written in the
 * language of [locale] (null for the default of the service). Failures of the service reach
 * the caller as a [cm.aptoide.pt.device_api.error.DeviceApiException], connectivity ones as
 * they are.
 *
 * An article goes by its slug: it is its id, and what it is opened by. [storeName] is the
 * store this build reads, which the apps an article writes about report when installed.
 */
class DeviceApiEditorialDataSource(
  private val api: EditorialsApi,
  private val variant: CatalogVariant,
  private val storeName: String,
  private val locale: () -> String?,
  private val dispatcher: CoroutineDispatcher,
) {

  /**
   * The articles of the catalog, newest first, a page at a time: only those of [kind] when
   * it is one the service has, all of them otherwise.
   */
  fun articles(kind: ArticleType? = null): Pager<ArticleMeta> = Pager { cursor ->
    withContext(dispatcher) {
      val page = deviceApiCall {
        api.listEditorials(
          locale = locale(),
          subtype = kind?.toSubtype(),
          cursor = cursor,
          limit = PAGE_SIZE,
          variant = variant.slug,
        )
      }
      Page(
        items = page.items.orEmpty().mapNotNull { it.toArticleMeta() },
        nextCursor = page.nextCursor,
      )
    }
  }

  /** The newest articles of the catalog that write about the app of [packageName]. */
  suspend fun relatedTo(packageName: String): List<ArticleMeta> = withContext(dispatcher) {
    deviceApiCall {
      api.listEditorials(
        locale = locale(),
        app = packageName,
        limit = RELATED_SIZE,
        variant = variant.slug,
      )
    }.items.orEmpty().mapNotNull { it.toArticleMeta() }
  }

  /** The article of [slug], which says by itself what catalog and language it is of. */
  suspend fun article(slug: String): Article = withContext(dispatcher) {
    deviceApiCall { api.getEditorial(slug = slug) }.toArticle(askedSlug = slug, storeName)
  }

  /** What readers wrote under the article of [slug], newest first. */
  fun comments(slug: String): ArticleComments {
    var total: Int? = null
    val pager = Pager<ArticleComment> { cursor ->
      withContext(dispatcher) {
        val page = deviceApiCall {
          api.listComments(slug = slug, cursor = cursor, limit = PAGE_SIZE)
        }
        total = page.total
        Page(
          items = page.items.orEmpty().mapNotNull { it.toArticleComment() },
          nextCursor = page.nextCursor,
        )
      }
    }
    return ArticleComments(pager = pager, counted = { total })
  }

  private companion object {
    const val PAGE_SIZE = 25

    // As many as the app view has shown of an app's articles so far
    const val RELATED_SIZE = 10
  }
}
