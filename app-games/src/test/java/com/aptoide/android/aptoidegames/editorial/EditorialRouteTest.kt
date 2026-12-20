package com.aptoide.android.aptoidegames.editorial

import cm.aptoide.pt.feature_editorial.domain.ArticleComment
import cm.aptoide.pt.feature_editorial.domain.ArticleMeta
import cm.aptoide.pt.feature_editorial.domain.ArticleType
import cm.aptoide.pt.feature_editorial.presentation.ArticleCommentsUiState
import cm.aptoide.pt.test.gherkin.scenario
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

// An article of a list is opened by what its backend addresses it by: the id of its card
// in v7, its slug in the new services. Under it, its comments read on as any list does.
internal class EditorialRouteTest {

  private fun article(id: String, slug: String? = null) = ArticleMeta(
    id = id,
    title = "",
    url = "",
    caption = "",
    summary = "",
    image = "",
    subtype = ArticleType.NEWS,
    date = "",
    views = 0,
    slug = slug,
  )

  @Test
  fun `An article of v7 is opened by the id of its card`() = scenario {
    m Given "an article listed by v7"
    m When "the way to it is built"
    val route = buildEditorialRoute(article(id = "841"))

    m Then "it is the screen that reads by id"
    assertEquals("editorial/841", route)
  }

  @Test
  fun `An article of the new services is opened by its slug`() = scenario {
    m Given "an article listed by the new services"
    m When "the way to it is built"
    val route = buildEditorialRoute(article(id = "app-of-the-week", slug = "app-of-the-week"))

    m Then "it is the screen that reads by slug"
    assertEquals("editorialArticle/app-of-the-week", route)
  }

  @Test
  fun `A slug cannot change the route it travels in`() = scenario {
    m Given "an article whose slug has a path, a query and a space in it"
    m When "the way to it is built"
    val route = buildEditorialRoute(article(id = "x", slug = "../search?q=a b#c"))

    m Then "the whole of it travels as one segment"
    assertEquals("editorialArticle/..%2Fsearch%3Fq%3Da%20b%23c", route)
  }

  @Test
  fun `Comments read on by themselves only once some are shown`() = scenario {
    m Given "comments not yet read, some read with more to come, and some after a failure"
    val one = listOf(ArticleComment("c", author = null, body = "b", date = "", edited = false))
    val states = listOf(
      ArticleCommentsUiState(hasMore = true),
      ArticleCommentsUiState(comments = one, hasMore = true),
      ArticleCommentsUiState(comments = one, hasMore = true, loadingMore = true),
      ArticleCommentsUiState(comments = one, hasMore = true, loadMoreFailed = true),
      ArticleCommentsUiState(comments = one, hasMore = false),
    )

    m When "the end of the article comes near, and when it is far"
    val near = states.map { it.asksForMore(nearsItsEnd = true) }
    val far = states.map { it.asksForMore(nearsItsEnd = false) }

    m Then "only those shown with more to come and nothing under way ask for more"
    assertEquals(listOf(false, true, false, false, false), near)
    assertEquals(List(5) { false }, far)
  }
}
