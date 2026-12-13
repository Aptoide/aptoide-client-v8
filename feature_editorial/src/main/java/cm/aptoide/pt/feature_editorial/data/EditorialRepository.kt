package cm.aptoide.pt.feature_editorial.data

import cm.aptoide.pt.device_api.paging.Pager
import cm.aptoide.pt.feature_editorial.domain.Article
import cm.aptoide.pt.feature_editorial.domain.ArticleComments
import cm.aptoide.pt.feature_editorial.domain.ArticleMeta

interface EditorialRepository {
  suspend fun getLatestArticle(): List<ArticleMeta>
  suspend fun getArticle(editorialUrl: String): Article
  suspend fun getArticlesMeta(editorialWidgetUrl: String, subtype: String?): List<ArticleMeta>
  suspend fun getRelatedArticlesMeta(packageName: String): List<ArticleMeta>

  /**
   * The article of [slug], from a backend that addresses articles by slug: null from one
   * that does not, whose [getArticle] is then the way to it.
   */
  suspend fun getArticleBySlug(slug: String): Article? = null

  /**
   * The articles a page at a time, only those of the kind [subtype] names when it names
   * one, from a backend that pages them: null from one that does not, whose
   * [getArticlesMeta] is then all there is.
   */
  suspend fun articlesPager(subtype: String?): Pager<ArticleMeta>? = null

  /**
   * What readers wrote under the article of [slug], from a backend that has comments: null
   * from one that has none.
   */
  suspend fun commentsOf(slug: String): ArticleComments? = null
}
