package com.aptoide.android.aptoidegames.newservices

import cm.aptoide.pt.aptoide_network.di.V7Backend
import cm.aptoide.pt.device_api.paging.Pager
import cm.aptoide.pt.feature_editorial.data.EditorialRepository
import cm.aptoide.pt.feature_editorial.data.deviceapi.DeviceApiEditorialDataSource
import cm.aptoide.pt.feature_editorial.domain.Article
import cm.aptoide.pt.feature_editorial.domain.ArticleComments
import cm.aptoide.pt.feature_editorial.domain.ArticleMeta
import cm.aptoide.pt.feature_editorial.domain.ArticleType
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The articles, read from the new services or from v7 as [SurfaceBackend] says, asked on
 * every read. From the new services a list is the newest articles of the catalog, of one
 * kind when one is asked for: the url a list is asked by is a v7 address and says nothing
 * to them. They address an article by its slug, page their lists and have comments, none
 * of which v7 does: sent back to v7, those answer null and the callers read the v7 way.
 *
 * An article addressed by the url of its card is always v7's. The v7 home places such
 * cards, and hands this the v7 repository for its own lists, until the home moves too.
 *
 * There is no falling back: what the new services refuse or fail reaches the reader.
 */
@Singleton
internal class SwitchedEditorialRepository @Inject constructor(
  @V7Backend private val v7: EditorialRepository,
  private val editorial: DeviceApiEditorialDataSource,
  private val surfaces: SurfaceBackend,
) : EditorialRepository {

  override suspend fun getArticle(editorialUrl: String): Article = v7.getArticle(editorialUrl)

  override suspend fun getArticleBySlug(slug: String): Article? =
    if (readsV1()) editorial.article(slug) else null

  override suspend fun articlesPager(subtype: String?): Pager<ArticleMeta>? =
    if (readsV1()) editorial.articles(subtype.toKind()) else null

  override suspend fun commentsOf(slug: String): ArticleComments? =
    if (readsV1()) editorial.comments(slug) else null

  override suspend fun getArticlesMeta(
    editorialWidgetUrl: String,
    subtype: String?,
  ): List<ArticleMeta> =
    if (readsV1()) {
      editorial.articles(subtype.toKind()).next()?.items.orEmpty()
    } else {
      v7.getArticlesMeta(editorialWidgetUrl, subtype)
    }

  override suspend fun getLatestArticle(): List<ArticleMeta> =
    if (readsV1()) {
      editorial.articles().next()?.items.orEmpty().take(1)
    } else {
      v7.getLatestArticle()
    }

  override suspend fun getRelatedArticlesMeta(packageName: String): List<ArticleMeta> =
    if (readsV1()) editorial.relatedTo(packageName) else v7.getRelatedArticlesMeta(packageName)

  private suspend fun readsV1() = surfaces.readsV1(Surface.EDITORIAL)

  // The kinds go by name on the screens. One that names none is every article
  private fun String?.toKind(): ArticleType? = ArticleType.entries.find { it.name == this }
}
