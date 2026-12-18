package com.aptoide.android.aptoidegames.home

import cm.aptoide.pt.feature_apps.data.File
import cm.aptoide.pt.feature_apps.data.emptyApp
import cm.aptoide.pt.feature_apps.domain.AppOrigin
import cm.aptoide.pt.feature_apps.domain.Rating
import cm.aptoide.pt.feature_editorial.domain.Article
import cm.aptoide.pt.feature_editorial.domain.ArticleMeta
import cm.aptoide.pt.feature_editorial.domain.ArticleType
import cm.aptoide.pt.feature_editorial.domain.Paragraph
import cm.aptoide.pt.feature_home.domain.Bundle
import cm.aptoide.pt.feature_home.domain.BundleContent
import cm.aptoide.pt.feature_home.domain.PromoDestination
import cm.aptoide.pt.feature_home.domain.Type
import cm.aptoide.pt.feature_home.domain.WidgetAction
import cm.aptoide.pt.feature_home.domain.WidgetActionType
import cm.aptoide.pt.test.gherkin.scenario
import com.aptoide.android.aptoidegames.analytics.presentation.withItemPosition
import com.aptoide.android.aptoidegames.appview.buildAppViewRoute
import com.aptoide.android.aptoidegames.experiments.declaredExperiments
import com.aptoide.android.aptoidegames.experiments.homeEditorial
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.EnumSource
import org.junit.jupiter.params.provider.EnumSource.Mode.EXCLUDE

// The Editorial row of the home in the editorial experiment: which row it is, the app an
// article is about, how that app is read for the card, and where a tap on it leads.
@ExperimentalCoroutinesApi
internal class HomeEditorialTest {

  private val seeAll = WidgetAction(
    type = WidgetActionType.BUTTON,
    tag = "editorial-more",
    url = "getStoreWidgets/store_name=aptoide-games",
  )

  private fun row(
    type: Type = Type.EDITORIAL,
    actions: List<WidgetAction> = listOf(seeAll),
  ) = Bundle(title = "Editorial", actions = actions, type = type, tag = "editorial")

  private fun app(name: String) = emptyApp.copy(name = name, packageName = "com.$name")

  private fun paragraph(app: cm.aptoide.pt.feature_apps.data.App? = null) = Paragraph(
    title = null,
    message = "Some words",
    action = null,
    media = emptyList(),
    app = app,
  )

  private fun article(vararg paragraphs: Paragraph) = Article(
    id = "841",
    title = "Destiny: Rising brings the looter-shooter to mobile",
    caption = "",
    subtype = ArticleType.GAME_OF_THE_WEEK,
    image = "",
    date = "",
    views = 0,
    relatedTag = "",
    content = paragraphs.toList(),
  )

  private fun meta(id: String = "841", slug: String? = null) = ArticleMeta(
    id = id,
    title = "A title",
    url = "https://ws75.aptoide.com/api/7/card/get/id=$id",
    caption = "",
    summary = "",
    image = "",
    subtype = ArticleType.OTHER,
    date = "",
    views = 0,
    slug = slug,
  )

  @BeforeEach
  fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

  @AfterEach
  fun tearDown() = Dispatchers.resetMain()

  @Test
  fun `The experiment has today's cards as control and the card with its app as the other arm`() =
    scenario {
      m Given "the experiments this build can run"
      m When "the editorial one is looked up"
      val experiment = declaredExperiments.firstOrNull { it.key == "home_editorial" }

      m Then "it has two arms and today's row is the control"
      assertEquals(listOf("cards", HOME_EDITORIAL_APP_CARD), experiment?.arms)
      assertEquals("cards", experiment?.control)
      assertEquals("exp_home_editorial", experiment?.configKey)
      m And "it is the one the slot is given"
      assertEquals(homeEditorial, experiment)
    }

  @Test
  fun `The Editorial row with a See All is the row`() = scenario {
    m Given "the second row of the production home, with its See All"
    val bundle = row()

    m When "it is asked whether it is the editorial row of the experiment"
    val isRow = bundle.isEditorialCardRow()

    m Then "it is"
    assertTrue(isRow)
  }

  @Test
  fun `An Editorial row without a See All is not the row`() = scenario {
    m Given "an Editorial row whose other articles could not be reached from a single card"
    val bundle = row(actions = emptyList())

    m When "it is asked whether it is the editorial row of the experiment"
    val isRow = bundle.isEditorialCardRow()

    m Then "it is not: it stays as it is in both arms"
    assertFalse(isRow)
  }

  @Test
  fun `An Editorial row drawn without its title is not the row`() = scenario {
    m Given "an Editorial row with a See All whose title is not drawn, so neither is the See All"
    val bundle = row().copy(title = "")

    m When "it is asked whether it is the editorial row of the experiment"
    val isRow = bundle.isEditorialCardRow()

    m Then "it is not: a single card would leave its other articles out of reach"
    assertFalse(isRow)
  }

  @Test
  fun `A card of a home answered whole is not the row`() = scenario {
    m Given "a promo card drawn in the place of an Editorial row"
    val card = row().copy(
      content = BundleContent.Promo(
        headline = "Read now",
        subtitle = null,
        image = null,
        leadsTo = PromoDestination.ToArticle("game-of-the-week"),
      )
    )

    m When "it is asked whether it is the editorial row of the experiment"
    val isRow = card.isEditorialCardRow()

    m Then "it is not"
    assertFalse(isRow)
  }

  @ParameterizedTest
  @EnumSource(Type::class, names = ["EDITORIAL"], mode = EXCLUDE)
  fun `A row of another type with a See All is not the row`(type: Type) = scenario {
    m Given "a row of type $type with a See All"
    val bundle = row(type = type)

    m When "it is asked whether it is the editorial row of the experiment"
    val isRow = bundle.isEditorialCardRow()

    m Then "it is not"
    assertFalse(isRow)
  }

  @Test
  fun `An article without paragraphs has no app`() = scenario {
    m Given "an article with no paragraphs"
    val article = article()

    m When "its app is looked for"
    val app = firstAppOf(article)

    m Then "there is none"
    assertNull(app)
  }

  @Test
  fun `An article whose paragraphs name no app has no app`() = scenario {
    m Given "an article of three paragraphs without an app"
    val article = article(paragraph(), paragraph(), paragraph())

    m When "its app is looked for"
    val app = firstAppOf(article)

    m Then "there is none"
    assertNull(app)
  }

  @Test
  fun `The app of an article is found in whatever paragraph names it`() = scenario {
    m Given "an article whose app is in its second paragraph, as the first of production is"
    val destiny = app("destiny")
    val article = article(paragraph(), paragraph(destiny), paragraph())

    m When "its app is looked for"
    val app = firstAppOf(article)

    m Then "it is that app"
    assertEquals(destiny, app)
  }

  @Test
  fun `Of two apps in an article the first is its app`() = scenario {
    m Given "an article naming one app in its second paragraph and another in its fourth"
    val first = app("first")
    val article = article(paragraph(), paragraph(first), paragraph(), paragraph(app("second")))

    m When "its app is looked for"
    val app = firstAppOf(article)

    m Then "it is the first one"
    assertEquals(first, app)
  }

  @Test
  fun `An article is read for its card as its screen reads it`() = scenario {
    m Given "an article listed by the new services, with a slug, and one of v7, without"
    val byNewServices = meta(id = "game-of-the-week", slug = "game-of-the-week")
    val ofV7 = meta(id = "841")

    m When "the source each is read by is asked for"
    val sources = listOf(byNewServices.articleSource(), ofV7.articleSource())

    m Then "the first goes by its slug and the second by its id, as their routes do"
    assertEquals(listOf("slug=game-of-the-week", "id=841"), sources)
  }

  @Test
  fun `A tap on the app opens its page as the first item of the row`() = scenario {
    m Given "the app of the card"
    val destiny = app("destiny")

    m When "the route its line opens is asked for"
    val route = editorialAppRoute(destiny)

    m Then "it is the app's page, at position 0 of the row"
    assertEquals(buildAppViewRoute(destiny).withItemPosition(0), route)
    assertTrue(route.contains("itemPosition=0"))
  }

  @Test
  fun `The facts of the app are its rating and size when it has them`() = scenario {
    m Given "an app of the new services rated 4.0 of 3.2 GB, and one with neither"
    val rated = emptyApp.copy(
      origin = AppOrigin.DEVICE_API,
      pRating = Rating(avgRating = 4.0, totalVotes = 120, votes = emptyList()),
      file = emptyApp.file.copy(size = 3_200_000_000),
      developerName = "Bungie",
    )
    val bare = emptyApp.copy(
      origin = AppOrigin.DEVICE_API,
      pRating = Rating(avgRating = 0.0, totalVotes = 0, votes = emptyList()),
      file = File(md5 = "", size = 0, path = "", path_alt = ""),
    )

    m When "the facts of each are asked for"
    val facts = listOf(rated.editorialAppFacts(), bare.editorialAppFacts())

    m Then "the first tells its rating and size, and no developer; the second tells nothing"
    assertEquals(JustArrivedFacts(rating = 4.0, size = 3_200_000_000, developer = null), facts[0])
    assertTrue(facts[1].isEmpty)
  }

  @Test
  fun `An app of the old services with no votes and no size tells nothing`() = scenario {
    m Given "an app of the old services, which always carry a rating and a size, both 0"
    val bare = emptyApp.copy(
      origin = AppOrigin.V7,
      pRating = Rating(avgRating = 0.0, totalVotes = 0, votes = emptyList()),
      file = File(md5 = "", size = 0, path = "", path_alt = ""),
    )

    m When "its facts are asked for"
    val facts = bare.editorialAppFacts()

    m Then "it tells neither a rating of 0 nor a size of 0"
    assertNull(facts.rating)
    assertNull(facts.size)
  }

  @Test
  fun `The card has the app of its article once it is read`() = scenario {
    m Given "an article whose app is in its second paragraph, still being read"
    val destiny = app("destiny")
    val answer = CompletableDeferred<Article>()
    val asked = mutableListOf<String>()
    val viewModel = EditorialAppViewModel(source = "slug=game-of-the-week") {
      asked += it
      answer.await()
    }
    val whileRead = viewModel.uiState.value

    m When "the article arrives"
    answer.complete(article(paragraph(), paragraph(destiny)))

    m Then "the card had no app while it was read, and has the app now"
    assertEquals(EditorialAppUiState.Loading, whileRead)
    assertEquals(EditorialAppUiState.Found(destiny), viewModel.uiState.value)
    m And "the article was asked for by the source it was given"
    assertEquals(listOf("slug=game-of-the-week"), asked)
  }

  @Test
  fun `An article without an app leaves the card without one`() = scenario {
    m Given "an article that names no app"
    val viewModel = EditorialAppViewModel(source = "id=841") { article(paragraph()) }

    m When "it has been read"
    val state = viewModel.uiState.value

    m Then "the card has no app"
    assertEquals(EditorialAppUiState.None, state)
  }

  @Test
  fun `An article that cannot be read leaves the card without an app`() = scenario {
    m Given "an article whose reading fails"
    val viewModel = EditorialAppViewModel(source = "id=841") { throw IOException("offline") }

    m When "its reading has failed"
    val state = viewModel.uiState.value

    m Then "the card has no app, and no error"
    assertEquals(EditorialAppUiState.None, state)
  }

  @Test
  fun `A reading that is cancelled is not taken for an article without an app`() = scenario {
    m Given "an article whose reading is cancelled, as when its home goes away"
    val viewModel = EditorialAppViewModel(source = "id=841") {
      throw CancellationException("gone")
    }

    m When "its state is read"
    val state = viewModel.uiState.value

    m Then "the card was not told there is no app"
    assertEquals(EditorialAppUiState.Loading, state)
  }

  @Test
  fun `The article of a card is read once`() = scenario {
    m Given "a card whose article has been read"
    var reads = 0
    val viewModel = EditorialAppViewModel(source = "id=841") {
      reads++
      article(paragraph(app("destiny")))
    }

    m When "its state is read again and again"
    repeat(3) { viewModel.uiState.value }

    m Then "the article was asked for once"
    assertEquals(1, reads)
  }
}
