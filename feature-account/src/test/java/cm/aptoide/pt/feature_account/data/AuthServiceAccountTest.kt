package cm.aptoide.pt.feature_account.data

import cm.aptoide.pt.device_api.auth.generated.api.UserApi
import cm.aptoide.pt.device_api.auth.generated.model.AuthorizeBody
import cm.aptoide.pt.device_api.auth.generated.model.AuthorizeType
import cm.aptoide.pt.device_api.auth.generated.model.CodeAuthResponse
import cm.aptoide.pt.device_api.auth.generated.model.ConfirmDeletionBody
import cm.aptoide.pt.device_api.auth.generated.model.DeletionRequestResponse
import cm.aptoide.pt.device_api.auth.generated.model.OAuth2Data
import cm.aptoide.pt.device_api.auth.generated.model.OAuth2Response
import cm.aptoide.pt.device_api.auth.generated.model.UserProfile
import cm.aptoide.pt.device_api.error.DeviceApiException
import cm.aptoide.pt.device_api.union.AuthorizeResult
import cm.aptoide.pt.feature_account.domain.AccountFailure
import cm.aptoide.pt.feature_account.domain.AccountState
import cm.aptoide.pt.feature_account.domain.Authorized
import cm.aptoide.pt.feature_account.domain.CodeChallenge
import cm.aptoide.pt.feature_account.domain.DeletionChallenge
import cm.aptoide.pt.feature_account.domain.DisplayName
import cm.aptoide.pt.feature_account.domain.DisplayNames
import cm.aptoide.pt.feature_account.domain.SessionTokens
import cm.aptoide.pt.test.fakes.notFaked
import cm.aptoide.pt.test.gherkin.coScenario
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import java.io.IOException

/**
 * Signing in by a code sent to an address, signing out and deleting the account, against a
 * service that answers what each test says: what goes to the service at each step, and what
 * each of its answers means to whoever asked.
 */
@ExperimentalCoroutinesApi
internal class AuthServiceAccountTest {

  private class Service : UserApi by notFaked() {
    val calls = mutableListOf<String>()
    var authorize: (type: AuthorizeType) -> AuthorizeResult = { type ->
      when (type) {
        AuthorizeType.EMAIL ->
          AuthorizeResult.Code(CodeAuthResponse(type = "CODE", state = "st-1"))

        else -> pair(2)
      }
    }
    var onDeletionConfirmed: () -> Unit = {}
    var onMe: (authorization: String) -> Unit = {}

    override suspend fun getMe(authorization: String): UserProfile {
      calls += "me:$authorization"
      onMe(authorization)
      return UserProfile()
    }

    override suspend fun authorize(
      type: AuthorizeType,
      authorizeBody: AuthorizeBody,
      state: String?,
      accepted: List<String>?,
    ): AuthorizeResult {
      val terms = accepted?.joinToString("+")
      calls += listOfNotNull(type.value, authorizeBody.credential, state, terms).joinToString(":")
      check(authorizeBody.supported == null) { "nothing is sent that was not chosen" }
      return authorize(type)
    }

    override suspend fun requestDeletion(authorization: String): DeletionRequestResponse {
      calls += "delete-request:$authorization"
      return DeletionRequestResponse(state = "del-1")
    }

    override suspend fun confirmDeletion(
      authorization: String,
      confirmDeletionBody: ConfirmDeletionBody,
    ) {
      calls += confirmDeletionBody.run { "delete-confirm:$authorization:$state:$code" }
      onDeletionConfirmed()
    }
  }

  private class Names : DisplayNames {
    val held = MutableStateFlow<DisplayName>(DisplayName.Named("Maria"))
    override val name: Flow<DisplayName> = held

    override suspend fun choose(name: String?) = error("not chosen here")

    override suspend fun forget() {
      held.value = DisplayName.NotAsked
    }
  }

  private class World(scope: TestScope, signedIn: Boolean = false, lifetime: Long? = null) {
    var now = 1_000_000L
    val service = Service()
    val store = FakeSessionStore(if (signedIn) session(1, expiresAt = now + HOUR) else null)
    val names = Names()
    val tokens = AuthServiceTokens(service, clock = { now }, lifetimeSeconds = lifetime)
    val sessions = SessionManager(
      store = store,
      renewal = tokens,
      clock = { now },
      scope = CoroutineScope(SupervisorJob() + StandardTestDispatcher(scope.testScheduler)),
    )
    val account = AuthServiceAccount(
      api = service,
      tokens = tokens,
      sessions = sessions,
      authorized = Authorized(sessions),
      names = names,
    )

    suspend fun failureOf(block: suspend () -> Unit) = runCatching { block() }.exceptionOrNull()
  }

  @Test
  fun `Asking for a code sends the address and keeps the state for the next step`() =
    coScenario { scope ->
      m Given "a service that sends codes"
      val world = World(scope)

      m When "a code is asked for an address written with space around it"
      val challenge = world.account.requestCode("  someone@example.com ")

      m Then "the address goes as the credential of the email step, without the space"
      assertEquals(listOf("EMAIL:someone@example.com"), world.service.calls)
      m And "the address and the state of the answer are what the next step needs"
      assertEquals(CodeChallenge(email = "someone@example.com", state = "st-1"), challenge)
      assertNull(world.store.current)
    }

  @Test
  fun `What the service answers to the email step says what went wrong`() = coScenario { scope ->
    m Given "each way the email step fails"
    val failures = mapOf<Exception, Class<out AccountFailure>>(
      DeviceApiException.Invalid("not an address") to AccountFailure.InvalidEmail::class.java,
      DeviceApiException.RateLimited("too many") to AccountFailure.TooManyRequests::class.java,
      DeviceApiException.Upstream("delivery") to AccountFailure.DeliveryFailed::class.java,
      IOException("no route") to AccountFailure.NoConnection::class.java,
      DeviceApiException.Generic(500, "boom") to AccountFailure.Unexpected::class.java,
    )

    m When "a code is asked for under each"
    val told = failures.keys.map { failure ->
      val world = World(scope)
      world.service.authorize = { throw failure }
      world.failureOf { world.account.requestCode("someone@example.com") }
    }

    m Then "each is told as what it is, and keeps what caused it"
    assertEquals(failures.values.toList(), told.map { it?.javaClass })
    assertEquals(failures.keys.toList(), told.map { it?.cause })
  }

  @Test
  fun `An answer to the email step that is not a code request is unexpected`() =
    coScenario { scope ->
      m Given "answers that are a pair of tokens, of a later type, and a code without a state"
      val answers = listOf(
        pair(2),
        AuthorizeResult.Unknown("PASSKEY"),
        AuthorizeResult.Code(CodeAuthResponse(type = "CODE", state = null)),
      )

      m When "a code is asked for under each"
      val told = answers.map { answer ->
        val world = World(scope)
        world.service.authorize = { answer }
        world.failureOf { world.account.requestCode("someone@example.com") }
      }

      m Then "each is an unexpected failure, not a crash and not a step forward"
      told.forEach { assertInstanceOf(AccountFailure.Unexpected::class.java, it) }
    }

  @Test
  fun `The code goes with the state and the accepted terms, and the session starts`() =
    coScenario { scope ->
      m Given "a code that was asked for"
      val world = World(scope)
      val challenge = world.account.requestCode("someone@example.com")

      m When "the code is given, typed with a space"
      world.account.signIn(challenge, code = " 123456")

      m Then "it goes as the credential of the code step, with the state and both terms"
      assertEquals("CODE:123456:st-1:TOS+PRIVACY", world.service.calls.last())
      m And "the session holds the address and the pair, good for as long as the service said"
      val stored = world.store.current
      assertEquals("someone@example.com", stored?.email)
      assertEquals(
        SessionTokens("access-2", "refresh-2", accessExpiresAt = world.now + HOUR),
        stored?.tokens,
      )
      assertEquals(AccountState.SignedIn("someone@example.com"), world.account.state.first())
      m And "a name left by a session that ended on its own does not sign this person's writes"
      assertEquals(DisplayName.NotAsked, world.names.held.value)
    }

  @Test
  fun `A code the service refuses is wrong or expired, and no session starts`() =
    coScenario { scope ->
      m Given "the two ways the service refuses a code"
      val refusals = listOf(
        DeviceApiException.Unauthorized("Unauthorized"),
        DeviceApiException.Invalid("code"),
      )

      m When "a code is given under each"
      val worlds = refusals.map { refusal ->
        World(scope).also { it.service.authorize = { throw refusal } }
      }
      val told = worlds.map { world ->
        world.failureOf {
          world.account.signIn(CodeChallenge("someone@example.com", "st-1"), "000000")
        }
      }

      m Then "each is told as a wrong or expired code, and nobody is signed in"
      told.forEach { assertInstanceOf(AccountFailure.WrongOrExpiredCode::class.java, it) }
      worlds.forEach { assertNull(it.store.current) }
      m And "the name on the device is as it was: nobody new came in"
      worlds.forEach { assertEquals(DisplayName.Named("Maria"), it.names.held.value) }
    }

  @Test
  fun `Too many tries, or no connection, at the code step are told as such`() =
    coScenario { scope ->
      m Given "a limit that was reached, and no connection"
      val failures = mapOf<Exception, Class<out AccountFailure>>(
        DeviceApiException.RateLimited("too many") to AccountFailure.TooManyRequests::class.java,
        IOException("no route") to AccountFailure.NoConnection::class.java,
      )

      m When "a code is given under each"
      val told = failures.keys.map { failure ->
        val world = World(scope)
        world.service.authorize = { throw failure }
        world.failureOf { world.account.signIn(CodeChallenge("someone@example.com", "st-1"), "1") }
      }

      m Then "each is told as what it is"
      assertEquals(failures.values.toList(), told.map { it?.javaClass })
    }

  @Test
  fun `A pair that lacks a token or its lifetime starts no session`() = coScenario { scope ->
    m Given "pairs without an access token, a refresh token or a lifetime, and no pair"
    // A lifetime of nothing is no lifetime: every call would renew, and each renewal is one
    // more chance to lose the answer that carries the next refresh token
    val answers = listOf(
      AuthorizeResult.OAuth2(OAuth2Response(data = OAuth2Data(null, 3600, "refresh-2"))),
      AuthorizeResult.OAuth2(OAuth2Response(data = OAuth2Data("access-2", 3600, " "))),
      AuthorizeResult.OAuth2(OAuth2Response(data = OAuth2Data("access-2", null, "refresh-2"))),
      AuthorizeResult.OAuth2(OAuth2Response(data = OAuth2Data("access-2", 0, "refresh-2"))),
      AuthorizeResult.OAuth2(OAuth2Response(data = null)),
      AuthorizeResult.Code(CodeAuthResponse(state = "again")),
    )

    m When "a code is given under each"
    val worlds = answers.map { answer -> World(scope).also { it.service.authorize = { answer } } }
    val told = worlds.map { world ->
      world.failureOf { world.account.signIn(CodeChallenge("someone@example.com", "st-1"), "1") }
    }

    m Then "each is unexpected, and nobody is signed in with half a session"
    told.forEach { assertInstanceOf(AccountFailure.Unexpected::class.java, it) }
    worlds.forEach { assertNull(it.store.current) }
  }

  @Test
  fun `A renewal sends the refresh token and answers the new pair`() = coScenario { scope ->
    m Given "a service that answers a new pair"
    val world = World(scope)

    m When "a pair is renewed"
    val renewed = world.tokens.renew("refresh-1")

    m Then "the refresh token is the credential of the refresh step, and nothing else goes"
    assertEquals(listOf("REFRESH:refresh-1"), world.service.calls)
    assertEquals(SessionTokens("access-2", "refresh-2", world.now + HOUR), renewed)
  }

  @Test
  fun `A build can say how long a token lasts, for a check on a phone`() = coScenario { scope ->
    m Given "a build told that tokens last ninety seconds, whatever the service says"
    val world = World(scope, lifetime = 90)

    m When "a pair is renewed"
    val renewed = world.tokens.renew("refresh-1")

    m Then "the pair is taken to run out in ninety seconds, not in the hour of the service"
    assertEquals(world.now + 90_000, renewed.accessExpiresAt)
  }

  @Test
  fun `Signing out ends the session and forgets the name`() = coScenario { scope ->
    m Given "someone signed in, with a name"
    val world = World(scope, signedIn = true)

    m When "they sign out"
    world.account.signOut()

    m Then "nothing is left on the device, and the service was not called"
    assertNull(world.store.current)
    assertEquals(DisplayName.NotAsked, world.names.held.value)
    assertEquals(AccountState.SignedOut, world.account.state.first())
    assertEquals(emptyList<String>(), world.service.calls)
  }

  @Test
  fun `Deleting the account asks for a code, then confirms with it`() = coScenario { scope ->
    m Given "someone signed in"
    val world = World(scope, signedIn = true)

    m When "they ask to delete the account and confirm with the code"
    val challenge = world.account.requestDeletion()
    world.account.confirmDeletion(challenge, code = "654321 ")

    m Then "both steps carry the token, the second the state of the first"
    assertEquals(DeletionChallenge("del-1"), challenge)
    assertEquals(
      listOf(
        "delete-request:Bearer access-1",
        "me:Bearer access-1",
        "delete-confirm:Bearer access-1:del-1:654321",
      ),
      world.service.calls,
    )
    m And "nothing of the account is left on the device"
    assertNull(world.store.current)
    assertEquals(DisplayName.NotAsked, world.names.held.value)
  }

  @Test
  fun `A wrong deletion code keeps the account, and is tried once`() = coScenario { scope ->
    m Given "someone signed in who asked to delete, and a service that refuses the code"
    val world = World(scope, signedIn = true)
    val challenge = world.account.requestDeletion()
    world.service.onDeletionConfirmed = { throw DeviceApiException.Unauthorized("Unauthorized") }

    m When "a wrong code is given"
    val failure = world.failureOf { world.account.confirmDeletion(challenge, "000000") }

    m Then "it is told as a wrong or expired code"
    assertInstanceOf(AccountFailure.WrongOrExpiredCode::class.java, failure)
    m And "the service was asked once: a refusal here is of the code, not of the token"
    assertEquals(1, world.service.calls.count { it.startsWith("delete-confirm") })
    assertEquals(0, world.service.calls.count { it.startsWith("REFRESH") })
    m And "the session and the name are as they were"
    assertEquals("access-1", world.store.current?.tokens?.access)
    assertEquals(DisplayName.Named("Maria"), world.names.held.value)
  }

  @Test
  fun `A token the service no longer takes is renewed before the code is tried`() =
    coScenario { scope ->
      m Given "someone who asked to delete, on a phone whose clock runs behind"
      val world = World(scope, signedIn = true)
      val challenge = world.account.requestDeletion()
      m And "a token the phone takes for good, which the service already refuses"
      world.service.onMe = { authorization ->
        if (authorization == "Bearer access-1") throw DeviceApiException.Unauthorized("no")
      }

      m When "the right code is given"
      world.account.confirmDeletion(challenge, "654321")

      // The service answers a wrong code and a refused token alike. Without the check the
      // person would be told the code is wrong, for every code, with no way out
      m Then "the token is renewed on a route that spends nothing, and the code goes with it"
      assertEquals(
        listOf(
          "me:Bearer access-1",
          "REFRESH:refresh-1",
          "me:Bearer access-2",
          "delete-confirm:Bearer access-2:del-1:654321",
        ),
        world.service.calls.drop(1),
      )
      assertNull(world.store.current)
    }

  @Test
  fun `A session the service ended is told as signed out, not as a wrong code`() =
    coScenario { scope ->
      m Given "someone who asked to delete, and whose session the service has ended since"
      val world = World(scope, signedIn = true)
      val challenge = world.account.requestDeletion()
      world.service.onMe = { throw DeviceApiException.Unauthorized("no") }
      world.service.authorize = { throw DeviceApiException.Unauthorized("no") }

      m When "a code is given"
      val failure = world.failureOf { world.account.confirmDeletion(challenge, "654321") }

      m Then "it is told as signed out, and the code was never sent"
      assertInstanceOf(AccountFailure.SignedOut::class.java, failure)
      assertEquals(0, world.service.calls.count { it.startsWith("delete-confirm") })
    }

  @Test
  fun `An account that was deleted is gone even when the device fails to forget it`() =
    coScenario { scope ->
      m Given "someone who asked to delete, on a device whose store fails to clear"
      val world = World(scope, signedIn = true)
      val challenge = world.account.requestDeletion()
      world.store.failNextClear = IOException("disk")

      m When "the right code is given"
      val failure = world.failureOf { world.account.confirmDeletion(challenge, "654321") }

      // Told as a failure, the person would try again with a code that is spent, and read
      // that it is wrong, about an account that no longer exists
      m Then "the deletion went through"
      assertNull(failure)
    }

  @Test
  fun `What holds an address does not print it`() = coScenario {
    m Given "a code on its way to an address, and someone signed in"
    val challenge = CodeChallenge(email = "someone@example.com", state = "st-1")
    val signedIn = AccountState.SignedIn("someone@example.com")

    m When "each is printed, as a log line or a crash report would"
    val printed = "$challenge $signedIn"

    m Then "neither the address nor the handle of the code is in it"
    assertFalse(printed.contains("someone"), printed)
    assertFalse(printed.contains("st-1"), printed)
  }

  @Test
  fun `Deleting when signed out says so and calls nothing`() = coScenario { scope ->
    m Given "nobody signed in"
    val world = World(scope)

    m When "a deletion is asked for"
    val failure = world.failureOf { world.account.requestDeletion() }

    m Then "it is told as signed out, and the service was not called"
    assertInstanceOf(AccountFailure.SignedOut::class.java, failure)
    assertEquals(emptyList<String>(), world.service.calls)
  }

  private companion object {
    fun pair(n: Int) = AuthorizeResult.OAuth2(
      OAuth2Response(
        type = "OAUTH2",
        signup = false,
        data = OAuth2Data(accessToken = "access-$n", expiresIn = 3600, refreshToken = "refresh-$n"),
      )
    )
  }
}
