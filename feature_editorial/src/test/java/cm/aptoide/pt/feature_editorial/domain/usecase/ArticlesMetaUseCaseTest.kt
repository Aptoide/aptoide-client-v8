package cm.aptoide.pt.feature_editorial.domain.usecase

import cm.aptoide.pt.feature_editorial.UrlEditorialRepository
import cm.aptoide.pt.feature_editorial.meta
import cm.aptoide.pt.feature_editorial.urlsCache
import cm.aptoide.pt.test.gherkin.coScenario
import kotlinx.coroutines.ExperimentalCoroutinesApi
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

// A list of articles read whole. Those of v7 are opened by urls the app has to remember;
// those that go by a slug are opened by it alone.
@ExperimentalCoroutinesApi
internal class ArticlesMetaUseCaseTest {

  @Test
  fun `The urls of v7 articles are remembered, and those that go by a slug leave none`() =
    coScenario {
      m Given "a list with an article of v7 and one that goes by a slug"
      val cache = urlsCache("editorial" to "https://ws.test/cards")
      val v7 = meta("841").copy(url = "https://ws.test/card/841")
      val bySlug = meta("app-of-the-week").copy(slug = "app-of-the-week")
      val useCase = ArticlesMetaUseCase(
        UrlEditorialRepository { listOf(v7, bySlug) },
        cache,
        defaultEditorialUrl = "https://ws.test/default",
      )

      m When "the list is read"
      val articles = useCase.getArticlesMeta(tag = "editorial-more", subtype = null)

      m Then "both come back"
      assertEquals(listOf(v7, bySlug), articles)
      m And "the way to the article of v7 is remembered, and nothing for the other"
      assertEquals("https://ws.test/card/841", cache.get("editorial-841"))
      assertEquals("https://ws.test/cards", cache.get("related-editorial-841"))
      assertNull(cache.get("editorial-app-of-the-week"))
      assertNull(cache.get("related-editorial-app-of-the-week"))
    }
}
