package cm.aptoide.pt.feature_editorial.domain.usecase

import cm.aptoide.pt.aptoide_network.domain.UrlsCache
import cm.aptoide.pt.device_api.paging.Pager
import cm.aptoide.pt.feature_editorial.data.EditorialRepository
import cm.aptoide.pt.feature_editorial.di.DefaultEditorialUrl
import cm.aptoide.pt.feature_editorial.domain.ARTICLE_CACHE_ID_PREFIX
import cm.aptoide.pt.feature_editorial.domain.ArticleMeta
import cm.aptoide.pt.feature_editorial.domain.EDITORIAL_DEFAULT_TAG
import cm.aptoide.pt.feature_editorial.domain.RELATED_ARTICLE_CACHE_ID_PREFIX
import dagger.hilt.android.scopes.ViewModelScoped
import timber.log.Timber
import javax.inject.Inject

@ViewModelScoped
class ArticlesMetaUseCase @Inject constructor(
  private val editorialRepository: EditorialRepository,
  private val urlsCache: UrlsCache,
  @DefaultEditorialUrl private val defaultEditorialUrl: String,
) {
  suspend fun getArticlesMeta(
    tag: String,
    subtype: String?,
  ): List<ArticleMeta> =
    try {
      val url = urlsCache.get(id = tag).takeIf { !it.isNullOrEmpty() } ?: defaultEditorialUrl
      editorialRepository.getArticlesMeta(url, subtype)
        .also { articles ->
          // Only an article of v7 is opened by urls to remember. One that goes by a slug is
          // opened by it alone
          val ofV7 = articles.filter { it.slug == null }
          if (ofV7.isNotEmpty()) {
            val listUrl = if (tag == EDITORIAL_DEFAULT_TAG) url else urlsCache.get(EDITORIAL_DEFAULT_TAG)
            urlsCache.putAll(ofV7.tagsUrls(listUrl))
          }
        }
    } catch (t: Throwable) {
      Timber.w(t)
      emptyList()
    }

  /**
   * The same articles a page at a time, when they are read from a backend that pages them:
   * null otherwise, and [getArticlesMeta] is then the whole list. Such a backend lists by
   * kind alone, so no tag is asked for; its failures reach the caller.
   */
  suspend fun pager(subtype: String?): Pager<ArticleMeta>? =
    editorialRepository.articlesPager(subtype)
}

fun List<ArticleMeta>.tagsUrls(relatedUrl: String?): Map<String, String> = map {
  listOf(
    ARTICLE_CACHE_ID_PREFIX + it.id to it.url,
    RELATED_ARTICLE_CACHE_ID_PREFIX + it.id to (relatedUrl ?: "")
  )
}
  .flatten()
  .toMap()
