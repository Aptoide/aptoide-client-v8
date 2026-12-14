package cm.aptoide.pt.feature_apps.data.deviceapi

import cm.aptoide.pt.device_api.catalog.CatalogVariant
import cm.aptoide.pt.device_api.error.DeviceApiException
import cm.aptoide.pt.device_api.generated.api.AppsApi
import cm.aptoide.pt.device_api.generated.model.ReviewResponse
import cm.aptoide.pt.device_api.generated.model.ReviewsResponse
import cm.aptoide.pt.feature_apps.domain.Review
import cm.aptoide.pt.test.fakes.notFaked
import cm.aptoide.pt.test.gherkin.coScenario
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import retrofit2.HttpException
import retrofit2.Response
import java.io.IOException
import java.time.ZoneId

// What goes on the wire for the reviews of an app, and what comes of the answer. The list is
// ordered by the language it is asked in, so the language and the catalog go with every page.
@ExperimentalCoroutinesApi
internal class DeviceApiReviewsDataSourceTest {

  private data class Call(
    val packageName: String,
    val cursor: String?,
    val limit: Int?,
    val variant: String?,
    val locale: String?,
    val country: String?,
  )

  private class Service(private vararg val pages: ReviewsResponse) : AppsApi by notFaked() {
    val calls = mutableListOf<Call>()
    var failure: Exception? = null
    var refusedCursor: String? = null

    override suspend fun listReviews(
      packageName: String,
      cursor: String?,
      limit: Int?,
      variant: String?,
      locale: String?,
      country: String?,
    ): ReviewsResponse {
      calls += Call(packageName, cursor, limit, variant, locale, country)
      failure?.let { throw it }
      if (cursor != null && cursor == refusedCursor) throw refusal(422)
      // The page a cursor points to: the first for none, else the one after its giver
      return if (cursor == null) pages.first()
      else pages[pages.indexOfFirst { it.nextCursor == cursor } + 1]
    }
  }

  private fun dataSource(
    service: Service,
    scope: TestScope,
    locale: () -> String? = { "pt-PT" },
  ) =
    DeviceApiReviewsDataSource(
      api = service,
      variant = CatalogVariant.AptoideGames,
      locale = locale,
      zone = { ZoneId.of("Europe/Lisbon") },
      dispatcher = StandardTestDispatcher(scope.testScheduler),
    )

  private fun review(
    id: String?,
    rating: Int? = 5,
    body: String? = "Good",
    title: String? = null,
  ) = ReviewResponse(id = id, rating = rating, body = body, title = title)

  @Test
  fun `Every page of the reviews goes with the catalog and the language`() = coScenario { scope ->
    m Given "an app whose reviews come in two pages"
    val service = Service(
      ReviewsResponse(items = listOf(review("r2")), nextCursor = "next"),
      ReviewsResponse(items = listOf(review("r1")), nextCursor = null),
    )
    val pager = dataSource(service, scope).reviews("com.some.game")

    m When "both pages are read"
    val first = pager.next()
    val second = pager.next()
    val third = pager.next()

    // The service orders the list by the language: a page asked without it is of another list
    m Then "each asked for the app in the catalog and the language, the second by the cursor"
    assertEquals(
      listOf(
        Call("com.some.game", null, 25, "aptoide-games", "pt-PT", null),
        Call("com.some.game", "next", 25, "aptoide-games", "pt-PT", null),
      ),
      service.calls,
    )
    m And "the list is read in the order served, and ends where the service says"
    assertEquals(listOf("r2"), first?.items?.map { it.id })
    assertEquals(true, first?.hasMore)
    assertEquals(listOf("r1"), second?.items?.map { it.id })
    assertEquals(false, second?.hasMore)
    assertNull(third)
  }

  @Test
  fun `A list goes on in the language it was started in`() = coScenario { scope ->
    m Given "a phone whose language changes from Portuguese to English while a list is read"
    val service = Service(
      ReviewsResponse(items = listOf(review("r2")), nextCursor = "next"),
      ReviewsResponse(items = listOf(review("r1")), nextCursor = null),
    )
    var language = "pt-PT"
    val dataSource = dataSource(service, scope, locale = { language })
    val pager = dataSource.reviews("com.some.game")

    m When "the first page is read, the language changes, and the second is read"
    pager.next()
    language = "en-GB"
    pager.next()
    dataSource.reviews("com.some.game").next()

    // A cursor is of the list it was served for: in another language it is another list
    m Then "the second page went in Portuguese too, and a list started after goes in English"
    assertEquals(listOf("pt-PT", "pt-PT", "en-GB"), service.calls.map { it.locale })
  }

  @Test
  fun `A cursor the service no longer takes starts the list over, in the same language`() =
    coScenario { scope ->
      m Given "an app with two pages of reviews, whose cursor the service refuses"
      val service = Service(
        ReviewsResponse(items = listOf(review("r2")), nextCursor = "next"),
        ReviewsResponse(items = listOf(review("r1")), nextCursor = null),
      )
      service.refusedCursor = "next"
      val pager = dataSource(service, scope).reviews("com.some.game")

      m When "the first page is read, and then the next"
      pager.next()
      val again = pager.next()

      m Then "the list was read again from its first page, and says it started over"
      assertEquals(listOf(null, "next", null), service.calls.map { it.cursor })
      assertEquals(List(3) { "pt-PT" }, service.calls.map { it.locale })
      assertEquals(List(3) { "aptoide-games" }, service.calls.map { it.variant })
      assertEquals(listOf("r2"), again?.items?.map { it.id })
      assertEquals(true, again?.restarted)
    }

  @Test
  fun `A phone without a language of the service asks with no preference`() =
    coScenario { scope ->
      m Given "a data source with no language to ask in"
      val service = Service(ReviewsResponse(items = emptyList()))

      m When "the reviews of an app are read"
      val step = dataSource(service, scope, locale = { null }).reviews("com.some.game").next()

      m Then "no language goes, and an app without reviews is an empty list, not a failure"
      assertNull(service.calls.single().locale)
      assertEquals(emptyList<Review>(), step?.items)
      assertEquals(false, step?.hasMore)
    }

  @Test
  fun `A review is read as written, at the time of day of the phone`() = coScenario { scope ->
    m Given "a review signed and titled, written at 23:30 on the clock of the service in July"
    val service = Service(
      ReviewsResponse(
        items = listOf(
          ReviewResponse(
            id = "r1",
            authorName = " Maria ",
            authorAvatarUrl = "https://example.com/a.png",
            rating = 4,
            title = "Fun",
            body = "Plays well.\nCrashes at times.",
            createdAt = "2026-07-20T23:30:00Z",
            helpfulVotes = 3,
          )
        )
      )
    )

    m When "it is read on a phone in Lisbon"
    val read = dataSource(service, scope).reviews("com.some.game").next()?.items

    m Then "it holds the name, the stars, the title and the text, dated half past midnight"
    assertEquals(
      listOf(
        Review(
          id = "r1",
          author = "Maria",
          rating = 4,
          title = "Fun",
          body = "Plays well.\nCrashes at times.",
          date = "2026-07-21 00:30:00",
        )
      ),
      read,
    )
  }

  @Test
  fun `A review with nothing to show of it is left out, and one half filled is kept`() =
    coScenario { scope ->
      m Given "reviews without an id, without stars that can be drawn, or with nothing written"
      val service = Service(
        ReviewsResponse(
          items = listOf(
            review(id = null),
            review(id = " "),
            review(id = "none", rating = null),
            review(id = "zero", rating = 0),
            review(id = "six", rating = 6),
            review(id = "empty", body = " ", title = null),
            review(id = "title-only", body = null, title = "Great"),
            ReviewResponse(id = "bare", rating = 1, body = "Bad", createdAt = "then"),
          )
        )
      )

      m When "they are read"
      val read = dataSource(service, scope).reviews("com.some.game").next()?.items

      m Then "only the two with stars and something written are kept"
      assertEquals(
        listOf(
          Review("title-only", author = null, rating = 5, title = "Great", body = "", date = ""),
          Review("bare", author = null, rating = 1, title = null, body = "Bad", date = ""),
        ),
        read,
      )
    }

  @Test
  fun `A failure of the service or of the connection reaches the caller as it is`() =
    coScenario { scope ->
      m Given "a service that is down, and a phone that is offline"
      val down = Service().apply { failure = refusal(503) }
      val offline = Service().apply { failure = IOException("offline") }

      m When "the reviews are read from each"
      val refused = runCatching { dataSource(down, scope).reviews("a.b").next() }
      val unreachable = runCatching { dataSource(offline, scope).reviews("a.b").next() }

      m Then "the first is a failure of the service, the second the one of the connection"
      assertInstanceOf(DeviceApiException::class.java, refused.exceptionOrNull())
      assertInstanceOf(IOException::class.java, unreachable.exceptionOrNull())
    }
}

private fun refusal(status: Int) = HttpException(
  Response.error<Any>(status, "".toResponseBody("text/plain".toMediaType()))
)
