package cm.aptoide.pt.device_api.contract

import cm.aptoide.pt.device_api.editorial.generated.api.EditorialsApi
import cm.aptoide.pt.device_api.editorial.generated.model.EditorialListResponse
import cm.aptoide.pt.device_api.editorial.generated.model.EditorialResponse
import cm.aptoide.pt.device_api.editorial.generated.model.Subtype
import cm.aptoide.pt.device_api.error.DeviceApiException
import cm.aptoide.pt.device_api.error.deviceApiCall
import cm.aptoide.pt.device_api.union.ArticleBlock
import cm.aptoide.pt.test.gherkin.coScenario
import cm.aptoide.pt.test.gherkin.scenario
import com.google.gson.Gson
import kotlinx.coroutines.ExperimentalCoroutinesApi
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory

/**
 * The client generated from the editorial contract: its routes on the wire, what the dev
 * service really answers, and what it must survive of an article written after this build.
 */
@ExperimentalCoroutinesApi
internal class EditorialContractTest {

  private val gson = Gson()
  private val server = MockWebServer()
  private lateinit var api: EditorialsApi

  @BeforeEach
  fun setUp() {
    server.start()
    api = Retrofit.Builder()
      .baseUrl(server.url("/"))
      .addConverterFactory(GsonConverterFactory.create())
      .build()
      .create(EditorialsApi::class.java)
  }

  @AfterEach
  fun tearDown() = server.shutdown()

  private fun answer(body: String) = server.enqueue(MockResponse().setBody(body))

  @Test
  fun `The list of articles names every parameter as the contract does`() = coScenario {
    m Given "a service that answers a page of articles"
    answer(Fixtures.editorial("editorials"))

    m When "the list is requested with every parameter the client uses"
    val page = api.listEditorials(
      locale = "pt-PT",
      app = "com.epicgames.fortnite",
      subtype = Subtype.GAME_OF_THE_WEEK,
      cursor = "ZWRsOjM=",
      limit = 25,
      variant = "aptoide-games",
    )

    m Then "the route is the list, at the root of the host"
    val url = server.takeRequest().requestUrl!!
    assertEquals("/editorials", url.encodedPath)
    m And "each value goes under its contract name, the kind of article as its wire value"
    assertEquals(
      mapOf(
        "locale" to "pt-PT",
        "app" to "com.epicgames.fortnite",
        "subtype" to "game_of_the_week",
        "cursor" to "ZWRsOjM=",
        "limit" to "25",
        "variant" to "aptoide-games",
      ),
      url.queryParameterNames.associateWith { url.queryParameter(it) },
    )
    m And "the answer is read"
    assertEquals(3, page.items?.size)
    assertEquals("ZWRsOjM=", page.nextCursor)
  }

  @Test
  fun `A list asked with nothing sends nothing`() = coScenario {
    m Given "a service that answers a page of articles"
    answer(Fixtures.editorial("editorials"))

    m When "the list is requested with no parameter"
    api.listEditorials()

    m Then "no parameter goes: no variant, no page number, no defaults of the client's choosing"
    val url = server.takeRequest().requestUrl!!
    assertEquals(emptySet<String>(), url.queryParameterNames)
  }

  @Test
  fun `An article is addressed by its slug alone`() = coScenario {
    m Given "a service that answers an article"
    answer(Fixtures.editorial("editorial"))

    m When "the article of a slug is requested"
    val article = api.getEditorial(slug = "app-of-the-week-fortnite")

    m Then "the slug is in the path and nothing is in the query"
    val url = server.takeRequest().requestUrl!!
    assertEquals("/editorials/app-of-the-week-fortnite", url.encodedPath)
    assertEquals(emptySet<String>(), url.queryParameterNames)
    assertEquals("App of the Week: Fortnitro", article.title)
  }

  @Test
  fun `A slug cannot reach another route`() = coScenario {
    m Given "a service that answers an article"
    answer(Fixtures.editorial("editorial"))

    m When "an article is requested by a slug with a path and a query in it"
    api.getEditorial(slug = "../config?variant=x")

    m Then "the whole of it travels as one path segment"
    val url = server.takeRequest().requestUrl!!
    assertEquals("/editorials/..%2Fconfig%3Fvariant=x", url.encodedPath)
    assertEquals(emptySet<String>(), url.queryParameterNames)
  }

  @Test
  fun `The comments of an article hang from its slug`() = coScenario {
    m Given "a service that answers a page of comments"
    answer(
      """
      {"items":[{"id":"c-1","body":"Nice","author_name":"Ana",
        "created_at":"2026-07-15T11:45:11.425483Z","updated_at":"2026-07-16T08:00:00Z"}],
       "total":12,"next_cursor":"b2Zm"}
      """
    )

    m When "the comments of an article are requested from a cursor"
    val page = api.listComments(slug = "app-of-the-week-fortnite", cursor = "b2Zm", limit = 25)

    m Then "the route is under the article"
    val url = server.takeRequest().requestUrl!!
    assertEquals("/editorials/app-of-the-week-fortnite/comments", url.encodedPath)
    assertEquals(
      mapOf("cursor" to "b2Zm", "limit" to "25"),
      url.queryParameterNames.associateWith { url.queryParameter(it) },
    )
    m And "the page is read, with how many comments the article has in all"
    assertEquals(12, page.total)
    assertEquals("b2Zm", page.nextCursor)
    val comment = page.items.orEmpty().single()
    assertEquals("c-1", comment.id)
    assertEquals("Ana", comment.authorName)
    assertEquals("2026-07-16T08:00:00Z", comment.updatedAt)
  }

  @Test
  fun `An article the service does not have is a refusal callers can tell`() = coScenario {
    m Given "a service that answers that it has no such article"
    server.enqueue(
      MockResponse().setResponseCode(404)
        .setHeader("Content-Type", "application/problem+json")
        .setBody(
          """{"type":"about:blank","title":"Not Found","status":404,
            "detail":"Editorial 'nope' was not found.","instance":"/editorials/nope"}"""
        )
    )

    m When "the article is requested"
    val refusal = assertThrows(DeviceApiException::class.java) {
      kotlinx.coroutines.runBlocking { deviceApiCall { api.getEditorial(slug = "nope") } }
    }

    m Then "the refusal says the article is not there"
    assertEquals(404, refusal.statusCode)
  }

  @Test
  fun `The recorded list is read`() = scenario {
    m Given "the recorded list of articles"
    m When "it is read"
    val list = gson.read<EditorialListResponse>(Fixtures.editorial("editorials"))

    m Then "it says how many articles there are in all and where the next page starts"
    assertEquals(5, list.total)
    assertEquals("ZWRsOjM=", list.nextCursor)
    m And "each article carries what a card shows"
    val first = list.items.orEmpty().first()
    assertEquals("app-of-the-week-fortnite", first.slug)
    assertEquals(Subtype.APP_OF_THE_WEEK, first.subtype)
    assertEquals("App of the Week: Fortnitro", first.title)
    assertEquals("2026-07-20T09:59:15.335022Z", first.publishedAt)
    assertEquals(
      listOf(Subtype.APP_OF_THE_WEEK, Subtype.GAME_OF_THE_WEEK, Subtype.NEWS),
      list.items.orEmpty().map { it.subtype },
    )
  }

  @Test
  fun `The blocks of the recorded article are told apart by their kind`() = scenario {
    m Given "the recorded article"
    m When "it is read"
    val article = gson.read<EditorialResponse>(Fixtures.editorial("editorial"))

    m Then "each block is of its own kind, in the written order"
    val blocks = article.blocks.orEmpty()
    assertEquals(6, blocks.size)
    val heading = assertInstanceOf(ArticleBlock.Heading::class.java, blocks[0]).block
    val paragraph = assertInstanceOf(ArticleBlock.Paragraph::class.java, blocks[1]).block
    val image = assertInstanceOf(ArticleBlock.Image::class.java, blocks[2]).block
    val app = assertInstanceOf(ArticleBlock.AppEmbed::class.java, blocks[3]).block
    assertInstanceOf(ArticleBlock.Paragraph::class.java, blocks[4])
    val button = assertInstanceOf(ArticleBlock.CtaAction::class.java, blocks[5]).block
    m And "each carries its own content"
    assertEquals("Fortnite is back on Aptoide", heading.text)
    assertEquals(2, heading.level)
    assertEquals(true, paragraph.text?.contains("**Fortnite**"))
    assertEquals("Fortnite", image.alt)
    assertEquals("com.epicgames.fortnite", app.packageName)
    assertNull(app.summary)
    assertEquals("Download Fortnite", button.label)
    assertEquals("https://aptoide.com/app/com.epicgames.fortnite", button.url)
  }

  @Test
  fun `A video block is read`() = scenario {
    m Given "an article with a video, which the recorded one does not have"
    val article = """{"slug":"s","blocks":[{"kind":"video","url":"https://v.test/1"}]}"""

    m When "it is read"
    val block = gson.read<EditorialResponse>(article).blocks.orEmpty().single()

    m Then "the block is a video with its address"
    assertEquals("https://v.test/1", assertInstanceOf(ArticleBlock.Video::class.java, block).block.url)
  }

  @Test
  fun `A block this build does not know costs that block and nothing else`() = scenario {
    m Given "an article with a quote, a block without a kind and a null among its blocks"
    val article = """
      {"slug":"s","title":"T","blocks":[
        {"kind":"quote","text":"Later","by":{"name":"x"}},
        {"text":"no kind"},
        null,
        {"kind":"paragraph","text":"Known","later":[1,2]}
      ]}
    """

    m When "it is read"
    val read = gson.read<EditorialResponse>(article)

    m Then "what is not known is marked as such, with the kind the service sent"
    val blocks = read.blocks.orEmpty()
    assertEquals(ArticleBlock.Unknown("quote"), blocks[0])
    assertEquals(ArticleBlock.Unknown(null), blocks[1])
    assertEquals(ArticleBlock.Unknown(null), blocks[2])
    m And "the block that is known is whole, and so is the article"
    val known = assertInstanceOf(ArticleBlock.Paragraph::class.java, blocks[3]).block
    assertEquals("Known", known.text)
    assertEquals("T", read.title)
  }

  @Test
  fun `An article of a kind this build does not know has no kind`() = scenario {
    m Given "an article of a kind added after this build, with no blocks at all"
    val article = """{"slug":"s","subtype":"interview","title":"T"}"""

    m When "it is read"
    val read = gson.read<EditorialResponse>(article)

    m Then "the kind is absent and the rest is intact"
    assertNull(read.subtype)
    assertNull(read.blocks)
    assertEquals("s", read.slug)
    assertEquals("T", read.title)
  }
}
