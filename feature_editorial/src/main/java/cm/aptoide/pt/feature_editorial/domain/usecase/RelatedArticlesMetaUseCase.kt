package cm.aptoide.pt.feature_editorial.domain.usecase

import cm.aptoide.pt.aptoide_network.domain.UrlsCache
import cm.aptoide.pt.feature_editorial.data.EditorialRepository
import cm.aptoide.pt.feature_editorial.domain.ArticleMeta
import cm.aptoide.pt.feature_editorial.domain.EDITORIAL_DEFAULT_TAG
import dagger.hilt.android.scopes.ViewModelScoped
import timber.log.Timber
import javax.inject.Inject

@ViewModelScoped
class RelatedArticlesMetaUseCase @Inject constructor(
  private val editorialRepository: EditorialRepository,
  private val urlsCache: UrlsCache,
) {
  suspend fun getRelatedArticlesMeta(packageName: String): List<ArticleMeta> =
    try {
      editorialRepository.getRelatedArticlesMeta(packageName)
        .also { articles ->
          // Only an article of v7 is opened by urls to remember, which the v7 home tells.
          // One that goes by a slug is opened by it alone
          val ofV7 = articles.filter { it.slug == null }
          if (ofV7.isNotEmpty()) {
            urlsCache.putAll(ofV7.tagsUrls(urlsCache.get(EDITORIAL_DEFAULT_TAG)))
          }
        }
    } catch (t: Throwable) {
      Timber.w(t)
      emptyList()
    }
}
