package cm.aptoide.pt.feature_apps.data.deviceapi

import cm.aptoide.pt.device_api.catalog.CatalogVariant
import cm.aptoide.pt.device_api.error.DeviceApiException
import cm.aptoide.pt.device_api.generated.api.AppsApi
import cm.aptoide.pt.device_api.generated.model.OwnReviewResponse
import cm.aptoide.pt.device_api.generated.model.ReviewPutRequest
import cm.aptoide.pt.device_api.generated.model.ReviewResponse
import cm.aptoide.pt.device_api.generated.model.ReviewsResponse
import cm.aptoide.pt.feature_apps.domain.OwnReview
import cm.aptoide.pt.feature_apps.domain.OwnReviewDraft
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

  private data class OwnCall(
    val route: String,
    val packageName: String,
    val authorization: String?,
    val sent: ReviewPutRequest? = null,
  )

  private class Service(private vararg val pages: ReviewsResponse) : AppsApi by notFaked() {
    val calls = mutableListOf<Call>()
    var failure: Exception? = null
    var refusedCursor: String? = null

    // The review of whoever bears the token, which the service keeps one of per app
    var own: OwnReviewResponse? = null
    val ownCalls = mutableListOf<OwnCall>()
    var ownFailure: Exception? = null

    override suspend fun getOwnReview(
      packageName: String,
      authorization: String?,
    ): OwnReviewResponse {
      ownCalls += OwnCall("get", packageName, authorization)
      ownFailure?.let { throw it }
      return own ?: throw refusal(404)
    }

    override suspend fun putOwnReview(
      packageName: String,
      reviewPutRequest: ReviewPutRequest,
      authorization: String?,
    ): OwnReviewResponse {
      ownCalls += OwnCall("put", packageName, authorization, reviewPutRequest)
      ownFailure?.let { throw it }
      return OwnReviewResponse(
        rating = reviewPutRequest.rating,
        title = reviewPutRequest.title,
        body = reviewPutRequest.body,
        authorName = reviewPutRequest.authorName,
        createdAt = "2026-07-01T22:30:00Z",
        updatedAt = "2026-07-01T22:30:00Z",
      ).also { own = it }
    }

    override suspend fun deleteOwnReview(packageName: String, authorization: String?) {
      ownCalls += OwnCall("delete", packageName, authorization)
      ownFailure?.let { throw it }
      if (own == null) throw refusal(404)
      own = null
    }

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
  fun `One's own review is read with the bearer, and having written none is an answer`() =
    coScenario { scope ->
      m Given "an app the reader reviewed and later changed, and one they did not review"
      val reviewed = Service().apply {
        own = OwnReviewResponse(
          rating = 4,
          title = " ",
          body = " Good ",
          authorName = "Maria",
          createdAt = "2026-06-30T10:00:00Z",
          updatedAt = "2026-07-01T22:30:00Z",
        )
      }
      val untouched = Service()

      m When "each is asked for the reader's review"
      val read = listOf(reviewed, untouched).map {
        dataSource(it, scope).ownReview("com.some.game", "Bearer t0k3n")
      }

      m Then "the one written comes as it was last changed, and the other is none"
      assertEquals(
        listOf(
          OwnReview(
            rating = 4,
            title = null,
            body = "Good",
            author = "Maria",
            date = "2026-07-01 23:30:00",
          ),
          null,
        ),
        read,
      )
      m And "both were asked with the bearer"
      assertEquals(
        List(2) { listOf(OwnCall("get", "com.some.game", "Bearer t0k3n")) },
        listOf(reviewed.ownCalls, untouched.ownCalls),
      )
    }

  @Test
  fun `A write carries the stars, the text and the name, and leaves out what was not given`() =
    coScenario { scope ->
      m Given "a review of five stars signed Maria, and one of two stars and nothing else"
      val service = Service()
      val dataSource = dataSource(service, scope)

      m When "both are written"
      val kept = dataSource.writeOwnReview(
        packageName = "com.some.game",
        draft = OwnReviewDraft(rating = 5, title = "Great", body = " Loved it \n"),
        authorName = "Maria",
        authorization = "Bearer t0k3n",
      )
      dataSource.writeOwnReview(
        packageName = "com.other.game",
        draft = OwnReviewDraft(rating = 2, title = null, body = "  "),
        authorName = null,
        authorization = "Bearer t0k3n",
      )

      // A name left out is an anonymous review: an empty one would be a name of nothing
      m Then "each went with the bearer, the second with no text and no name at all"
      assertEquals(
        listOf(
          OwnCall(
            route = "put",
            packageName = "com.some.game",
            authorization = "Bearer t0k3n",
            sent = ReviewPutRequest(
              rating = 5,
              title = "Great",
              body = "Loved it",
              authorName = "Maria",
            ),
          ),
          OwnCall(
            route = "put",
            packageName = "com.other.game",
            authorization = "Bearer t0k3n",
            sent = ReviewPutRequest(rating = 2, title = null, body = null, authorName = null),
          ),
        ),
        service.ownCalls,
      )
      m And "the first came back as the service kept it"
      assertEquals(
        OwnReview(
          rating = 5,
          title = "Great",
          body = "Loved it",
          author = "Maria",
          date = "2026-07-01 23:30:00",
        ),
        kept,
      )
    }

  @Test
  fun `A review longer than the service takes is read up to what it takes`() =
    coScenario { scope ->
      m Given "a review kept with a text, a title and a name beyond every limit"
      val service = Service().apply {
        own = OwnReviewResponse(
          rating = 9,
          title = "t".repeat(300),
          body = "b".repeat(3_999) + "\uD83D\uDE00\uD83D\uDE00",
          authorName = "n".repeat(100),
        )
      }

      m When "it is read"
      val read = dataSource(service, scope).ownReview("com.some.game", "Bearer t0k3n")

      // Drawn whole it could stall the screen, and an edit would send it back to be refused
      m Then "each is cut at its limit, no emoji in half, and the stars are five at most"
      assertEquals(
        OwnReview(
          rating = 5,
          title = "t".repeat(256),
          body = "b".repeat(3_999) + "\uD83D\uDE00",
          author = "n".repeat(64),
          date = "",
        ),
        read,
      )
    }

  @Test
  fun `Deleting a review removes it, and one that is gone already is done`() =
    coScenario { scope ->
      m Given "an app the reader reviewed"
      val service = Service().apply { own = OwnReviewResponse(rating = 3) }
      val dataSource = dataSource(service, scope)

      m When "the review is deleted, and deleted again"
      val outcomes = List(2) {
        runCatching { dataSource.deleteOwnReview("com.some.game", "Bearer t0k3n") }
      }

      m Then "both went with the bearer, and neither failed"
      assertEquals(
        List(2) { OwnCall("delete", "com.some.game", "Bearer t0k3n") },
        service.ownCalls,
      )
      assertEquals(listOf(true, true), outcomes.map { it.isSuccess })
      assertNull(service.own)
    }

  @Test
  fun `A refused token and the limit of a day reach the caller as what they are`() =
    coScenario { scope ->
      m Given "a service that refuses the token, and one that had its reviews of the day"
      val refusing = Service().apply { ownFailure = refusal(401) }
      val full = Service().apply { ownFailure = refusal(429) }
      val draft = OwnReviewDraft(rating = 5, title = null, body = "Good")

      m When "a review is read, written and deleted on the first, and written on the second"
      val refused = dataSource(refusing, scope).let {
        listOf(
          runCatching { it.ownReview("com.some.game", "Bearer old") },
          runCatching { it.writeOwnReview("com.some.game", draft, null, "Bearer old") },
          runCatching { it.deleteOwnReview("com.some.game", "Bearer old") },
        )
      }
      val limited = runCatching {
        dataSource(full, scope).writeOwnReview("com.some.game", draft, null, "Bearer t0k3n")
      }

      // Whoever holds the session renews the token on the first, and tries once more
      m Then "each refusal is told as one, and the limit as a limit"
      refused.forEach {
        assertInstanceOf(DeviceApiException.Unauthorized::class.java, it.exceptionOrNull())
      }
      assertInstanceOf(DeviceApiException.RateLimited::class.java, limited.exceptionOrNull())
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
