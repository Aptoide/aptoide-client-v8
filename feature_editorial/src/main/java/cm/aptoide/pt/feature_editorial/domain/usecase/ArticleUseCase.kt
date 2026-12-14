package cm.aptoide.pt.feature_editorial.domain.usecase

import cm.aptoide.pt.aptoide_network.di.StoreName
import cm.aptoide.pt.aptoide_network.domain.UrlsCache
import cm.aptoide.pt.feature_editorial.data.EditorialRepository
import cm.aptoide.pt.feature_editorial.domain.ARTICLE_CACHE_ID_PREFIX
import cm.aptoide.pt.feature_editorial.domain.Article
import dagger.hilt.android.scopes.ViewModelScoped
import javax.inject.Inject

@ViewModelScoped
class ArticleUseCase @Inject constructor(
  private val editorialRepository: EditorialRepository,
  private val urlsCache: UrlsCache,
  @StoreName private val storeName: String,
) {
  /**
   * The article [source] names, as `id=<id>` or `slug=<slug>`. One named by its slug is read
   * by it where the repository can; any other by the url of its card.
   */
  suspend fun getDetails(source: String): Article {
    if (source.startsWith(SLUG_SOURCE)) {
      editorialRepository.getArticleBySlug(source.removePrefix(SLUG_SOURCE))?.let { return it }
    }
    val editorialUrl = urlsCache.get(id = ARTICLE_CACHE_ID_PREFIX + source)
      ?: "card/get/$source/store_name=$storeName"
    return editorialRepository.getArticle(editorialUrl)
  }

  private companion object {
    const val SLUG_SOURCE = "slug="
  }
}
