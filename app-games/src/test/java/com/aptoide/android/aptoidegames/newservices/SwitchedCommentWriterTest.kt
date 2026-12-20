package com.aptoide.android.aptoidegames.newservices

import cm.aptoide.pt.device_api.catalog.CatalogVariant
import cm.aptoide.pt.device_api.editorial.generated.api.EditorialsApi
import cm.aptoide.pt.device_api.editorial.generated.model.CommentResponse
import cm.aptoide.pt.device_api.editorial.generated.model.CommentWriteRequest
import cm.aptoide.pt.feature_account.domain.Account
import cm.aptoide.pt.feature_account.domain.AccountState
import cm.aptoide.pt.feature_account.domain.Authorized
import cm.aptoide.pt.feature_account.domain.BearerSource
import cm.aptoide.pt.feature_account.domain.DisplayName
import cm.aptoide.pt.feature_account.domain.DisplayNames
import cm.aptoide.pt.feature_account.domain.SignedOutException
import cm.aptoide.pt.feature_editorial.data.CommentWriting
import cm.aptoide.pt.feature_editorial.data.deviceapi.DeviceApiEditorialDataSource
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
import java.util.Optional

/**
 * Writing under an article: for whoever is signed in, where the config has the articles of
 * the new services and the account on, and signed with the name they chose.
 */
@ExperimentalCoroutinesApi
internal class SwitchedCommentWriterTest {

  private class Service : EditorialsApi by notFaked() {
    val calls = mutableListOf<String>()
    val sent = mutableListOf<CommentWriteRequest>()
    var refused: String? = null
    var answer: CompletableDeferred<Unit>? = null

    override suspend fun createComment(
      slug: String,
      commentWriteRequest: CommentWriteRequest,
      authorization: String?,
    ): CommentResponse {
      calls += "post $slug $authorization"
      if (authorization == refused) throw refusal(401)
      answer?.await()
      sent += commentWriteRequest
      return CommentResponse(id = "c-new", body = commentWriteRequest.body)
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
    editorial: Boolean = true,
    account: Boolean = true,
  ) {
    val service = Service()
    val bound = Bound(signedIn)
    private val surfaces = SurfaceBackend(
      object : FeatureFlags {
        override suspend fun getFlag(key: String, default: Boolean) = when (key) {
          "v1_editorial" -> editorial
          "v1_account" -> account
          "v1_appview" -> true
          else -> default
        }
      },
      forced = null,
    )
    val writer = SwitchedCommentWriter(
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
      editorial = {
        DeviceApiEditorialDataSource(
          api = service,
          variant = CatalogVariant.AptoideGames,
          storeName = "aptoide-games",
          locale = { null },
          dispatcher = StandardTestDispatcher(scope.testScheduler),
        )
      },
    )
  }

  @Test
  fun `With the articles on v7 or the account off, nothing can be written or is asked`() =
    coScenario { scope ->
      m Given "a config with the articles on v7, and one with the account off"
      val worlds = listOf(World(scope, editorial = false), World(scope, account = false))

      m When "the article asks whether the reader may write, and a comment is sent anyway"
      val told = worlds.map { it.writer.writing.first() }
      val sent = worlds.map { runCatching { it.writer.post(ARTICLE, "First!") } }

      m Then "they may not, the comment failed, and no request was made"
      assertEquals(List(2) { CommentWriting.UNAVAILABLE }, told)
      assertEquals(listOf(true, true), sent.map { it.isFailure })
      assertEquals(List(2) { emptyList<String>() }, worlds.map { it.service.calls })
    }

  @Test
  fun `Whether the reader may write follows the account`() = coScenario { scope ->
    m Given "nobody signed in"
    val world = World(scope, signedIn = false)
    val told = mutableListOf<CommentWriting>().also {
      scope.backgroundScope.launch { world.writer.writing.toList(it) }
    }
    scope.runCurrent()

    m When "a comment is sent anyway, and then someone signs in"
    val sent = runCatching { world.writer.post(ARTICLE, "First!") }
    world.bound.held.value = AccountState.SignedIn("maria@example.com")
    scope.runCurrent()

    m Then "the comment said nobody was signed in, and asked nothing"
    assertInstanceOf(SignedOutException::class.java, sent.exceptionOrNull())
    assertEquals(emptyList<String>(), world.service.calls)
    m And "the article went from asking for a sign-in to ready"
    assertEquals(listOf(CommentWriting.SIGNED_OUT, CommentWriting.READY), told)
  }

  @Test
  fun `A comment is signed with the chosen name, and the article told of it`() =
    coScenario { scope ->
      m Given "a reader called Maria, and one who chose no name"
      val maria = World(scope)
      val nobody = World(scope, name = DisplayName.Anonymous)
      val changes = mutableListOf<String>().also {
        scope.backgroundScope.launch { maria.writer.changes.toList(it) }
      }
      scope.runCurrent()

      m When "each writes under the article"
      listOf(maria, nobody).forEach { it.writer.post(ARTICLE, "Running great") }
      scope.runCurrent()

      m Then "the first is signed Maria, and the second has no name at all"
      assertEquals(
        listOf(
          CommentWriteRequest(body = "Running great", authorName = "Maria"),
          CommentWriteRequest(body = "Running great", authorName = null),
        ),
        maria.service.sent + nobody.service.sent,
      )
      assertEquals(listOf("post $ARTICLE Bearer t0k3n"), maria.service.calls)
      m And "the article was told its comments changed"
      assertEquals(listOf(ARTICLE), changes)
    }

  @Test
  fun `A token the service refuses is renewed, and the comment written with the new one`() =
    coScenario { scope ->
      m Given "a reader whose token the service no longer takes"
      val world = World(scope).apply { service.refused = "Bearer t0k3n" }

      m When "they write a comment"
      world.writer.post(ARTICLE, "First!")

      m Then "it was tried, refused, and written once with the renewed token"
      assertEquals(
        listOf("post $ARTICLE Bearer t0k3n", "post $ARTICLE Bearer fr3sh"),
        world.service.calls,
      )
      assertEquals(1, world.service.sent.size)
    }

  @Test
  fun `A reader who leaves while a comment is on its way still has it written`() =
    coScenario { scope ->
      m Given "a reader who sends a comment, the answer not yet in"
      val world = World(scope)
      val answer = CompletableDeferred<Unit>().also { world.service.answer = it }
      val changes = mutableListOf<String>().also {
        scope.backgroundScope.launch { world.writer.changes.toList(it) }
      }
      val sending = scope.launch { world.writer.post(ARTICLE, "First!") }
      scope.runCurrent()

      m When "they leave the article before it comes"
      sending.cancel()
      answer.complete(Unit)
      scope.runCurrent()

      // Stopped half way, the comment could be kept by the service and unknown to the app
      m Then "the comment was written, and the article told"
      assertEquals(1, world.service.sent.size)
      assertEquals(listOf(ARTICLE), changes)
    }

  private companion object {
    const val ARTICLE = "an-article"
  }
}

private fun refusal(status: Int) = HttpException(
  Response.error<Any>(status, "".toResponseBody("text/plain".toMediaType()))
)
