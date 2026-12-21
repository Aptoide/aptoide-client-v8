package com.aptoide.android.aptoidegames.editorial

import cm.aptoide.pt.feature_apps.data.emptyApp
import cm.aptoide.pt.feature_editorial.domain.ArticleMeta
import cm.aptoide.pt.feature_editorial.domain.ArticleType
import cm.aptoide.pt.feature_home.domain.Bundle
import cm.aptoide.pt.feature_home.domain.BundleContent
import cm.aptoide.pt.feature_home.domain.Type
import cm.aptoide.pt.feature_home.domain.WidgetAction
import cm.aptoide.pt.feature_home.domain.WidgetActionType
import cm.aptoide.pt.test.gherkin.scenario
import com.aptoide.android.aptoidegames.home.isEditorialCardRow
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.net.URLDecoder

// The articles a row of the home shows without asking for them: a home answered whole says
// them, one card or a row of several, and a row of v7 says none and reads its own.
internal class EditorialRowTest {

  private fun meta(slug: String) = ArticleMeta(
    id = slug,
    title = "A title",
    url = "",
    caption = "",
    summary = "What the article is about",
    image = "",
    subtype = ArticleType.NEWS,
    date = "2026-12-20 10:00:00",
    views = 12,
    slug = slug,
  )

  private fun row(
    content: BundleContent?,
    title: String = "Editorial",
    actions: List<WidgetAction> = emptyList(),
  ) = Bundle(
    title = title,
    actions = actions,
    type = Type.EDITORIAL,
    tag = "home-editorial",
    content = content,
  )

  @Test
  fun `A row of several articles shows them all, in the order the home said them`() = scenario {
    m Given "a row of a home answered whole, with three articles"
    val articles = listOf(meta("mech-arena"), meta("free-fire"), meta("roblox"))
    val bundle = row(content = BundleContent.Articles(articles))

    m When "the row is asked which articles it already has"
    val said = bundle.saidArticles()

    m Then "it has the three, in that order"
    assertEquals(articles, said)
  }

  @Test
  fun `A card of one article shows that article`() = scenario {
    m Given "a single article placed on a home answered whole"
    val article = meta("mech-arena")
    val bundle = row(content = BundleContent.Article(article), title = "")

    m When "the row is asked which articles it already has"
    val said = bundle.saidArticles()

    m Then "it has that one"
    assertEquals(listOf(article), said)
  }

  @Test
  fun `A row of v7 has no articles of its own and reads them`() = scenario {
    m Given "the Editorial row of the v7 home, which says nothing of what it shows"
    val bundle = row(content = null)

    m When "the row is asked which articles it already has"
    val said = bundle.saidArticles()

    m Then "it has none to show without reading"
    assertNull(said)
  }

  @Test
  fun `A row that holds something else has no articles`() = scenario {
    m Given "a row that holds apps"
    val bundle = row(content = BundleContent.Apps(listOf(emptyApp)))

    m When "the row is asked which articles it already has"
    val said = bundle.saidArticles()

    m Then "it has none"
    assertNull(said)
  }

  @Test
  fun `A row of several articles with a title and a See All is the row of the experiment`() =
    scenario {
      m Given "the articles row of a home answered whole, with its See All"
      val seeAll = WidgetAction(
        type = WidgetActionType.BUTTON,
        tag = "home-editorial-more",
        url = "",
      )
      val bundle = row(
        content = BundleContent.Articles(listOf(meta("mech-arena"), meta("roblox"))),
        actions = listOf(seeAll),
      )

      m When "it is asked whether it is the editorial row of the experiment"
      val isRow = bundle.isEditorialCardRow()

      m Then "it is, as today's row is"
      assertTrue(isRow)
    }

  @Test
  fun `A row of articles with no title, or with no See All, is not the row of the experiment`() =
    scenario {
      m Given "an articles row with no title, and one with a title that offers no more"
      val seeAll = WidgetAction(
        type = WidgetActionType.BUTTON,
        tag = "home-editorial-more",
        url = "",
      )
      val articles = BundleContent.Articles(listOf(meta("mech-arena")))
      val untitled = row(content = articles, title = "", actions = listOf(seeAll))
      val whole = row(content = articles)

      m When "each is asked whether it is the editorial row of the experiment"
      val areRows = listOf(untitled, whole).map { it.isEditorialCardRow() }

      m Then "neither is: each is drawn as it is"
      assertEquals(listOf(false, false), areRows)
    }

  @Test
  fun `The See All of a row keeps a title the service wrote whole on its way to the list`() =
    scenario {
      m Given "a row whose title has the characters a route gives a meaning to"
      val title = "Tips / Tricks? 100% #1"

      m When "the route of its See All is built"
      val route = buildSeeMoreEditorialsRoute(
        title = title,
        bundleTag = "home-editorial-more",
        subtype = null,
      )

      m Then "the title travels encoded, so the route is still the list's, with that title"
      assertEquals(
        "seeMoreEditorials/Tips%20%2F%20Tricks%3F%20100%25%20%231/home-editorial-more" +
          "?subtype=null",
        route,
      )
      assertEquals(title, URLDecoder.decode(route.split("/")[1], Charsets.UTF_8.name()))
    }
}
