package cm.aptoide.pt.feature_editorial.domain.usecase

import cm.aptoide.pt.feature_editorial.SlugEditorialRepository
import cm.aptoide.pt.feature_editorial.UrlEditorialRepository
import cm.aptoide.pt.feature_editorial.urlsCache
import cm.aptoide.pt.test.gherkin.coScenario
import kotlinx.coroutines.ExperimentalCoroutinesApi
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

// An article's screen names its article as `id=<id>` or `slug=<slug>`. v7 reads either by
// the url of the article's card; the new services read by slug and nothing else.
@ExperimentalCoroutinesApi
internal class ArticleUseCaseTest {

  @Test
  fun `An article named by its slug is read by it, where the repository can`() = coScenario {
    m Given "a repository that reads articles by slug"
    val repository = SlugEditorialRepository()
    val useCase = ArticleUseCase(repository, urlsCache(), storeName = "apps")

    m When "the article of a slug is asked for"
    val article = useCase.getDetails("slug=app-of-the-week")

    m Then "it is read by the slug, and by no url"
    assertEquals(listOf("app-of-the-week"), repository.slugs)
    assertEquals(emptyList<String>(), repository.articleUrls)
    assertEquals("app-of-the-week", article.id)
  }

  @Test
  fun `An article named by its slug is read by the url of its card, where that is all there is`() =
    coScenario {
      m Given "a repository that reads articles by url only"
      val repository = UrlEditorialRepository()
      val useCase = ArticleUseCase(repository, urlsCache(), storeName = "apps")

      m When "the article of a slug is asked for"
      useCase.getDetails("slug=app-of-the-week")

      m Then "it is read by the url v7 gives a card of that slug in the store"
      assertEquals(
        listOf("card/get/slug=app-of-the-week/store_name=apps"),
        repository.articleUrls,
      )
    }

  @Test
  fun `An article named by its id is read by the url of its card, whatever the repository`() =
    coScenario {
      m Given "a repository that reads articles by slug"
      val repository = SlugEditorialRepository()
      val useCase = ArticleUseCase(repository, urlsCache(), storeName = "aptoide-games")

      m When "the article of an id is asked for"
      useCase.getDetails("id=841")

      m Then "it is read by the url of its card, and never by slug"
      assertEquals(listOf("card/get/id=841/store_name=aptoide-games"), repository.articleUrls)
      assertEquals(emptyList<String>(), repository.slugs)
    }

  @Test
  fun `A url the home gave for an article is the one it is read by`() = coScenario {
    m Given "an article whose url the home has told"
    val repository = UrlEditorialRepository()
    val cache = urlsCache("editorial-id=841" to "https://ws.test/card/get/id=841/x")
    val useCase = ArticleUseCase(repository, cache, storeName = "apps")

    m When "the article is asked for"
    useCase.getDetails("id=841")

    m Then "it is read by that url"
    assertEquals(listOf("https://ws.test/card/get/id=841/x"), repository.articleUrls)
  }
}
