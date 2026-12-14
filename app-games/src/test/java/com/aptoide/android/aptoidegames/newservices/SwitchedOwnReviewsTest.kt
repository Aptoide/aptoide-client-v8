package com.aptoide.android.aptoidegames.newservices

import cm.aptoide.pt.device_api.catalog.CatalogVariant
import cm.aptoide.pt.device_api.generated.api.AppsApi
import cm.aptoide.pt.device_api.generated.model.OwnReviewResponse
import cm.aptoide.pt.device_api.generated.model.ReviewPutRequest
import cm.aptoide.pt.feature_account.domain.Account
import cm.aptoide.pt.feature_account.domain.AccountState
import cm.aptoide.pt.feature_account.domain.Authorized
import cm.aptoide.pt.feature_account.domain.BearerSource
import cm.aptoide.pt.feature_account.domain.DisplayName
import cm.aptoide.pt.feature_account.domain.DisplayNames
import cm.aptoide.pt.feature_account.domain.SignedOutException
import cm.aptoide.pt.feature_apps.data.deviceapi.DeviceApiReviewsDataSource
import cm.aptoide.pt.feature_apps.domain.OwnReview
import cm.aptoide.pt.feature_apps.domain.OwnReviewDraft
import cm.aptoide.pt.feature_apps.domain.OwnReviewState
import cm.aptoide.pt.feature_flags.domain.FeatureFlags
import cm.aptoide.pt.test.fakes.notFaked
import cm.aptoide.pt.test.gherkin.coScenario
import com.aptoide.android.aptoidegames.account.AccountGate
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Test
import retrofit2.HttpException
import retrofit2.Response
import java.time.ZoneId
import java.util.Optional

/**
 * The review a reader writes of an app: there for whoever is signed in, where the config
 * has both the reviews and the account on, and signed with the name they chose.
 */
@ExperimentalCoroutinesApi
internal class SwitchedOwnReviewsTest {

  private class Service : AppsApi by notFaked() {
    var own: OwnReviewResponse? = null
    var failure: Exception? = null
    var refused: String? = null
    var answer: CompletableDeferred<Unit>? = null
    val calls = mutableListOf<String>()
    val sent = mutableListOf<ReviewPutRequest>()

    override suspend fun getOwnReview(
      packageName: String,
      authorization: String?,
    ): OwnReviewResponse {
      calls += "get $packageName $authorization"
      failure?.let { throw it }
      return own ?: throw refusal(404)
    }

    override suspend fun putOwnReview(
      packageName: String,
      reviewPutRequest: ReviewPutRequest,
      authorization: String?,
    ): OwnReviewResponse {
      calls += "put $packageName $authorization"
      failure?.let { throw it }
      if (authorization == refused) throw refusal(401)
      answer?.await()
      sent += reviewPutRequest
      return OwnReviewResponse(
        rating = reviewPutRequest.rating,
        body = reviewPutRequest.body,
        authorName = reviewPutRequest.authorName,
      ).also { own = it }
    }

    override suspend fun deleteOwnReview(packageName: String, authorization: String?) {
      calls += "delete $packageName $authorization"
      failure?.let { throw it }
      own = null
    }
  }

  private class Bound(signedIn: Boolean) : Account by notFaked() {
    val held = MutableStateFlow(
      if (signedIn) AccountState.SignedIn("maria@example.com") else AccountState.SignedOut
    )
    override val state: Flow<AccountState> = held
  }

  private class Names(name: DisplayName) : DisplayNames by notFaked() {
    override val name = MutableStateFlow(name)
  }

  private class World(
    scope: TestScope,
    signedIn: Boolean = true,
    name: DisplayName = DisplayName.Named("Maria"),
    reviews: Boolean = true,
    account: Boolean = true,
  ) {
    val service = Service()
    val bound = Bound(signedIn)
    private val surfaces = SurfaceBackend(
      object : FeatureFlags {
        override suspend fun getFlag(key: String, default: Boolean) = when (key) {
          "v1_reviews" -> reviews
          "v1_account" -> account
          "v1_appview" -> true
          else -> default
        }
      },
      forced = null,
    )
    val repository = SwitchedOwnReviews(
      surfaces = surfaces,
      gate = AccountGate(
        account = Optional.of(bound),
        names = Optional.of(Names(name)),
        surfaces = surfaces,
      ),
      authorized = Authorized(
        object : BearerSource {
          override suspend fun token() =
            "t0k3n".takeIf { account && bound.held.value is AccountState.SignedIn }

          override suspend fun renewed(rejected: String): String? = "fr3sh"
        }
      ),
      reviews = {
        DeviceApiReviewsDataSource(
          api = service,
          variant = CatalogVariant.AptoideGames,
          locale = { null },
          zone = { ZoneId.of("UTC") },
          dispatcher = StandardTestDispatcher(scope.testScheduler),
        )
      },
    )

    /** Everything the app is told about the reader's review of the game, as it comes. */
    fun watch(scope: TestScope): List<OwnReviewState> = mutableListOf<OwnReviewState>().also {
      scope.backgroundScope.launch { repository.of(GAME).toList(it) }
    }
  }

  @Test
  fun `With the reviews or the account off, nothing can be written and nothing is asked`() =
    coScenario { scope ->
      m Given "a config with the reviews off, and one with the account off"
      val worlds = listOf(World(scope, reviews = false), World(scope, account = false))

      m When "the app asks what the reader may do, and a review is written all the same"
      val told = worlds.map { it.repository.of(GAME).first() }
      val written = worlds.map {
        runCatching { it.repository.write(GAME, OwnReviewDraft(5, null, "Good")) }
      }

      m Then "there is nothing to do, the write failed, and no request was made"
      assertEquals(List(2) { OwnReviewState.Unavailable }, told)
      assertEquals(listOf(true, true), written.map { it.isFailure })
      assertEquals(List(2) { emptyList<String>() }, worlds.map { it.service.calls })
    }

  @Test
  fun `Signed out, a review is a sign-in away, and nothing is asked`() = coScenario { scope ->
    m Given "nobody signed in"
    val world = World(scope, signedIn = false)

    m When "the app asks what the reader may do, and a review is written all the same"
    val told = world.repository.of(GAME).first()
    val written = runCatching { world.repository.write(GAME, OwnReviewDraft(5, null, "Good")) }

    m Then "they may sign in, the write says so, and no request was made"
    assertEquals(OwnReviewState.SignedOut, told)
    assertInstanceOf(SignedOutException::class.java, written.exceptionOrNull())
    assertEquals(emptyList<String>(), world.service.calls)
  }

  @Test
  fun `Signed in, the reader's review is read with their token, or that there is none`() =
    coScenario { scope ->
      m Given "a reader who reviewed the game, and one who did not"
      val reviewed = World(scope).apply {
        service.own = OwnReviewResponse(rating = 4, body = "Good", authorName = "Maria")
      }
      val untouched = World(scope)

      m When "the app asks what each may do"
      val told = listOf(reviewed.watch(scope), untouched.watch(scope))
      scope.runCurrent()

      m Then "the first sees their review, and the second that they wrote none"
      assertEquals(
        listOf(
          listOf(
            OwnReviewState.Loading,
            OwnReviewState.Written(
              OwnReview(rating = 4, title = null, body = "Good", author = "Maria", date = "")
            ),
          ),
          listOf(OwnReviewState.Loading, OwnReviewState.None),
        ),
        told,
      )
      assertEquals(listOf("get $GAME Bearer t0k3n"), reviewed.service.calls)
    }

  @Test
  fun `A read that fails is not taken for no review, and a session that ends shows`() =
    coScenario { scope ->
      m Given "a reader signed in, and a service that is down"
      val world = World(scope).apply { service.failure = refusal(503) }
      val told = world.watch(scope)
      scope.runCurrent()

      m When "the session ends"
      world.bound.held.value = AccountState.SignedOut
      scope.runCurrent()

      // Told "none", the reader would be offered to write over a review they cannot see
      m Then "the review was unknown, not none, and now a sign-in is asked for"
      assertEquals(
        listOf(OwnReviewState.Loading, OwnReviewState.Unknown, OwnReviewState.SignedOut),
        told,
      )
    }

  @Test
  fun `A review is signed with the chosen name, and what the app shows follows`() =
    coScenario { scope ->
      m Given "a reader called Maria, and one who chose no name, neither with a review"
      val maria = World(scope)
      val nobody = World(scope, name = DisplayName.Anonymous)
      val told = maria.watch(scope)
      val changes = mutableListOf<String>().also {
        scope.backgroundScope.launch { maria.repository.changes.toList(it) }
      }
      scope.runCurrent()

      m When "each writes a review of the game"
      listOf(maria, nobody).forEach {
        it.repository.write(GAME, OwnReviewDraft(rating = 5, title = null, body = "Loved it"))
      }
      scope.runCurrent()

      m Then "the first is signed Maria, and the second has no name at all"
      assertEquals(
        listOf(
          ReviewPutRequest(rating = 5, body = "Loved it", authorName = "Maria"),
          ReviewPutRequest(rating = 5, body = "Loved it", authorName = null),
        ),
        maria.service.sent + nobody.service.sent,
      )
      // The answer to the write says what was kept: it is not asked for again
      m And "the app was told of the change, and shows the review as it was kept"
      assertEquals(listOf(GAME), changes)
      assertEquals(listOf("get $GAME Bearer t0k3n", "put $GAME Bearer t0k3n"), maria.service.calls)
      assertEquals(
        listOf(
          OwnReviewState.Loading,
          OwnReviewState.None,
          OwnReviewState.Written(
            OwnReview(rating = 5, title = null, body = "Loved it", author = "Maria", date = "")
          ),
        ),
        told,
      )
    }

  @Test
  fun `A review deleted is none again`() = coScenario { scope ->
    m Given "a reader shown their review of the game"
    val world = World(scope).apply { service.own = OwnReviewResponse(rating = 2, body = "Meh") }
    val told = world.watch(scope)
    scope.runCurrent()

    m When "they delete it"
    world.repository.delete(GAME)
    scope.runCurrent()

    m Then "it went with their token, and the app shows none"
    assertEquals(
      listOf("get $GAME Bearer t0k3n", "delete $GAME Bearer t0k3n"),
      world.service.calls,
    )
    assertEquals(OwnReviewState.None, told.last())
    assertEquals(3, told.size)
  }

  @Test
  fun `A token the service refuses is renewed, and the review written with the new one`() =
    coScenario { scope ->
      m Given "a reader whose token the service no longer takes"
      val world = World(scope).apply { service.refused = "Bearer t0k3n" }

      m When "they write a review"
      world.repository.write(GAME, OwnReviewDraft(rating = 5, title = null, body = "Good"))

      m Then "it was tried, refused, and written once with the renewed token"
      assertEquals(
        listOf("put $GAME Bearer t0k3n", "put $GAME Bearer fr3sh"),
        world.service.calls,
      )
      assertEquals(1, world.service.sent.size)
    }

  @Test
  fun `A reader who leaves while a review is on its way still has it written`() =
    coScenario { scope ->
      m Given "a reader shown that they have no review, who sends one"
      val world = World(scope)
      val answer = CompletableDeferred<Unit>().also { world.service.answer = it }
      val told = world.watch(scope)
      val sending = scope.launch {
        world.repository.write(GAME, OwnReviewDraft(rating = 5, title = null, body = "Good"))
      }
      scope.runCurrent()

      m When "they leave the form before the answer comes"
      sending.cancel()
      answer.complete(Unit)
      scope.runCurrent()

      // Stopped half way, the review could be kept by the service and unknown to the app
      m Then "the review was written, and the app shows it"
      assertEquals(1, world.service.sent.size)
      assertEquals(
        OwnReviewState.Written(
          OwnReview(rating = 5, title = null, body = "Good", author = "Maria", date = "")
        ),
        told.last(),
      )
    }

  private companion object {
    const val GAME = "com.some.game"
  }
}

private fun refusal(status: Int) = HttpException(
  Response.error<Any>(status, "".toResponseBody("text/plain".toMediaType()))
)
