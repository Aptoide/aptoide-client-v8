package com.aptoide.android.aptoidegames.editorial

import cm.aptoide.pt.feature_editorial.data.EditorialRepository
import cm.aptoide.pt.feature_editorial.domain.Article
import cm.aptoide.pt.feature_editorial.domain.ArticleMeta
import cm.aptoide.pt.feature_editorial.domain.ArticleType
import cm.aptoide.pt.test.gherkin.coScenario
import kotlinx.coroutines.ExperimentalCoroutinesApi
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

// v7 lists the articles of App Arena among the store's, told by their caption, and the app
// leaves them out. What the new services list is theirs to say: nothing of it is left out.
@ExperimentalCoroutinesApi
internal class AGEditorialRepositoryTest {

  private fun article(id: String, caption: String, slug: String? = null) = ArticleMeta(
    id = id,
    title = "",
    url = "",
    caption = caption,
    summary = "",
    image = "",
    subtype = ArticleType.NEWS,
    date = "",
    views = 0,
    slug = slug,
  )

  private class Listing(private val listed: List<ArticleMeta>) : EditorialRepository {
    override suspend fun getLatestArticle() = listed
    override suspend fun getArticle(editorialUrl: String): Article = error("not asked")
    override suspend fun getArticlesMeta(editorialWidgetUrl: String, subtype: String?) = listed
    override suspend fun getRelatedArticlesMeta(packageName: String) = listed
  }

  @Test
  fun `An article of App Arena is left out of v7 lists, and none of the new services' is`() =
    coScenario {
      m Given "a v7 article, one of App Arena, and one of the new services with that caption"
      val repository = AGEditorialRepository(
        Listing(
          listOf(
            article("1", caption = "New Games"),
            article("2", caption = "apparena-tournament"),
            article("by-slug", caption = "apparena-tournament", slug = "by-slug"),
          )
        )
      )

      m When "each list is read"
      val lists = listOf(
        repository.getArticlesMeta("url", null),
        repository.getLatestArticle(),
        repository.getRelatedArticlesMeta("a.game"),
      )

      m Then "the v7 article of App Arena is the only one left out"
      assertEquals(List(3) { listOf("1", "by-slug") }, lists.map { list -> list.map { it.id } })
    }
}
