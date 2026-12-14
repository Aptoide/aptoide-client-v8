package cm.aptoide.pt.feature_editorial.domain.usecase

import cm.aptoide.pt.aptoide_network.domain.UrlsCache
import cm.aptoide.pt.aptoide_network.domain.UrlsCacheInitializer
import cm.aptoide.pt.feature_editorial.UrlEditorialRepository
import cm.aptoide.pt.feature_editorial.meta
import cm.aptoide.pt.test.gherkin.coScenario
import kotlinx.coroutines.ExperimentalCoroutinesApi
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import java.io.IOException

// The articles about an app. Those of v7 are opened by urls the app has to remember, which
// it learns from the v7 home; those of the new services are opened by their slug alone.
@ExperimentalCoroutinesApi
internal class RelatedArticlesMetaUseCaseTest {

  private class Home : UrlsCacheInitializer {
    var asked = 0
    override suspend fun initialise(): Map<String, String> {
      asked++
      return mapOf("editorial" to "https://ws.test/cards")
    }
  }

  @Test
  fun `The urls of v7 articles are remembered, next to the url of the home's list`() =
    coScenario {
      m Given "v7 articles about an app"
      val home = Home()
      val cache = UrlsCache(home)
      val v7 = meta("841").copy(url = "https://ws.test/card/841")
      val useCase = RelatedArticlesMetaUseCase(UrlEditorialRepository { listOf(v7) }, cache)

      m When "they are read"
      val related = useCase.getRelatedArticlesMeta("a.game")

      m Then "they come back, and the way to each is remembered"
      assertEquals(listOf(v7), related)
      assertEquals("https://ws.test/card/841", cache.get("editorial-841"))
      assertEquals("https://ws.test/cards", cache.get("related-editorial-841"))
    }

  @Test
  fun `Articles that go by a slug leave nothing to remember, and the v7 home is not asked`() =
    coScenario {
      m Given "articles of the new services about an app"
      val home = Home()
      val listed = listOf(meta("app-of-the-week").copy(slug = "app-of-the-week"))
      val useCase = RelatedArticlesMetaUseCase(UrlEditorialRepository { listed }, UrlsCache(home))

      m When "they are read"
      val related = useCase.getRelatedArticlesMeta("a.game")

      m Then "they come back without the home's urls being read"
      assertEquals(listed, related)
      assertEquals(0, home.asked)
    }

  @Test
  fun `Articles that cannot be read are none`() = coScenario {
    m Given "a repository that cannot be reached"
    val useCase = RelatedArticlesMetaUseCase(
      UrlEditorialRepository { throw IOException("timeout") },
      UrlsCache(Home()),
    )

    m When "the articles about an app are read"
    val related = useCase.getRelatedArticlesMeta("a.game")

    m Then "there are none"
    assertEquals(emptyList<Any>(), related)
  }
}
