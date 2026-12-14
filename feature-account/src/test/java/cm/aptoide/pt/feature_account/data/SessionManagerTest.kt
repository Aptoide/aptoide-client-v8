package cm.aptoide.pt.feature_account.data

import cm.aptoide.pt.device_api.error.DeviceApiException
import cm.aptoide.pt.feature_account.domain.SignedOutException
import cm.aptoide.pt.test.gherkin.coScenario
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import java.io.IOException

/**
 * The rules of a session: when a token is used as it is, when it is renewed first, and what
 * a renewal that fails costs. A refresh token is good once, so a second renewal with the
 * same one would end the session for good: every rule here is about never sending one.
 */
@ExperimentalCoroutinesApi
internal class SessionManagerTest {

  private class World(
    scope: TestScope,
    initial: Int? = 1,
    expiresAt: Long = HOUR,
    var now: Long = 0,
  ) {
    val store = FakeSessionStore(initial?.let { session(it, expiresAt) })
    val renewal = FakeRenewal { refresh ->
      // refresh-1 gives the pair 2, and so on
      tokens(refresh.substringAfter('-').toInt() + 1, expiresAt = now + HOUR)
    }

    // Its own supervised scope on the scheduler of the test, as the application has
    val manager = SessionManager(
      store = store,
      renewal = renewal,
      clock = { now },
      scope = CoroutineScope(SupervisorJob() + StandardTestDispatcher(scope.testScheduler)),
    )
  }

  @Test
  fun `A token with time left is used as it is`() = coScenario { scope ->
    m Given "a session whose access token runs out in an hour"
    val world = World(scope)

    m When "a token is asked for"
    val token = world.manager.token()

    m Then "it is the stored one, and nothing was renewed"
    assertEquals("access-1", token)
    assertEquals(emptyList<String>(), world.renewal.asked)
  }

  @Test
  fun `A token about to run out is renewed first`() = coScenario { scope ->
    m Given "a session whose access token runs out in half a minute"
    val world = World(scope, expiresAt = HOUR, now = HOUR - MINUTE / 2)

    m When "a token is asked for"
    val token = world.manager.token()

    m Then "the pair is renewed with the stored refresh token, and the new token is given"
    assertEquals(listOf("refresh-1"), world.renewal.asked)
    assertEquals("access-2", token)
    m And "the new pair is what is stored"
    assertEquals(tokens(2, expiresAt = world.now + HOUR), world.store.current?.tokens)
    assertEquals("someone@example.com", world.store.current?.email)
  }

  @Test
  fun `Without a session there is no token and nothing is asked`() = coScenario { scope ->
    m Given "no session"
    val world = World(scope, initial = null)

    m When "a token is asked for, and a renewal after a refusal"
    val token = world.manager.token()
    val renewed = world.manager.renewed(rejected = "access-1")

    m Then "there is none, and the service was not called"
    assertNull(token)
    assertNull(renewed)
    assertEquals(emptyList<String>(), world.renewal.asked)
  }

  @Test
  fun `A refused token is renewed`() = coScenario { scope ->
    m Given "a session whose token the service refused before its time"
    val world = World(scope)

    m When "a renewal is asked for that token"
    val token = world.manager.renewed(rejected = "access-1")

    m Then "the pair is renewed and stored"
    assertEquals("access-2", token)
    assertEquals(listOf("write:access-2"), world.store.log)
  }

  @Test
  fun `Two callers refused at once renew once`() = coScenario { scope ->
    m Given "a session, and a renewal that takes a while"
    val world = World(scope)
    world.renewal.gate = CompletableDeferred()

    m When "two callers ask to renew the same refused token"
    val first = scope.async { world.manager.renewed(rejected = "access-1") }
    val second = scope.async { world.manager.renewed(rejected = "access-1") }
    scope.runCurrent()
    world.renewal.gate!!.complete(Unit)

    m Then "both get the new token, and the refresh token was used once"
    assertEquals("access-2", first.await())
    assertEquals("access-2", second.await())
    assertEquals(listOf("refresh-1"), world.renewal.asked)
  }

  @Test
  fun `A caller refused with a token already replaced gets the new one`() = coScenario { scope ->
    m Given "a session already renewed since the caller made its request"
    val world = World(scope, initial = 2)

    m When "it asks to renew the token it was refused with"
    val token = world.manager.renewed(rejected = "access-1")

    m Then "it gets the stored token, and nothing is renewed again"
    assertEquals("access-2", token)
    assertEquals(emptyList<String>(), world.renewal.asked)
  }

  @Test
  fun `A caller that goes away does not stop a renewal under way`() = coScenario { scope ->
    m Given "a renewal that the service has started to answer"
    val world = World(scope)
    world.renewal.gate = CompletableDeferred()
    val caller = scope.launch { world.manager.renewed(rejected = "access-1") }
    world.renewal.entered.await()

    m When "the caller is cancelled before the answer arrives"
    caller.cancel()
    world.renewal.gate!!.complete(Unit)
    scope.testScheduler.advanceUntilIdle()

    m Then "the new pair is stored all the same: the old refresh token is spent"
    assertEquals("access-2", world.store.current?.tokens?.access)
  }

  @Test
  fun `A renewal the service refuses ends the session`() = coScenario { scope ->
    m Given "a session whose refresh token the service no longer takes"
    val world = World(scope)
    world.renewal.answer = { throw DeviceApiException.Unauthorized("Unauthorized") }

    m When "a renewal is asked for"
    val failure = runCatching { world.manager.renewed(rejected = "access-1") }.exceptionOrNull()

    m Then "the caller is told it is signed out, and the session is gone"
    assertInstanceOf(SignedOutException::class.java, failure)
    assertNull(world.store.current)
  }

  @Test
  fun `A renewal that cannot connect keeps the session`() = coScenario { scope ->
    m Given "a session, and no connection"
    val world = World(scope)
    world.renewal.answer = { throw IOException("no route") }

    m When "a renewal is asked for"
    val failure = runCatching { world.manager.renewed(rejected = "access-1") }.exceptionOrNull()

    m Then "the failure reaches the caller and the session is as it was"
    assertInstanceOf(IOException::class.java, failure)
    assertEquals(session(1), world.store.current)
    assertEquals(emptyList<String>(), world.store.log)
  }

  @Test
  fun `A renewal the service fails in another way keeps the session`() = coScenario { scope ->
    m Given "a session, and a service whose source is down"
    val world = World(scope)
    world.renewal.answer = { throw DeviceApiException.Upstream("down") }

    m When "a renewal is asked for"
    val failure = runCatching { world.manager.renewed(rejected = "access-1") }.exceptionOrNull()

    m Then "the failure reaches the caller and the session is as it was"
    assertInstanceOf(DeviceApiException.Upstream::class.java, failure)
    assertEquals(session(1), world.store.current)
  }

  @Test
  fun `A token still good is used when renewing ahead of time fails`() = coScenario { scope ->
    m Given "a token that runs out in half a minute, and no connection to renew it"
    val world = World(scope, expiresAt = HOUR, now = HOUR - MINUTE / 2)
    world.renewal.answer = { throw IOException("no route") }

    m When "a token is asked for"
    val token = world.manager.token()

    m Then "the stored one is given: it still has its half minute"
    assertEquals("access-1", token)
  }

  @Test
  fun `A token that ran out is not used when renewing fails`() = coScenario { scope ->
    m Given "a token that ran out a minute ago, and no connection to renew it"
    val world = World(scope, expiresAt = HOUR, now = HOUR + MINUTE)
    world.renewal.answer = { throw IOException("no route") }

    m When "a token is asked for"
    val failure = runCatching { world.manager.token() }.exceptionOrNull()

    m Then "the failure reaches the caller, and the session is kept for another try"
    assertInstanceOf(IOException::class.java, failure)
    assertEquals(session(1), world.store.current)
  }

  @Test
  fun `Renewing ahead of time that the service refuses ends the session`() = coScenario { scope ->
    m Given "a token about to run out, and a refresh token the service no longer takes"
    val world = World(scope, expiresAt = HOUR, now = HOUR - MINUTE / 2)
    world.renewal.answer = { throw DeviceApiException.Unauthorized("Unauthorized") }

    m When "a token is asked for"
    val failure = runCatching { world.manager.token() }.exceptionOrNull()

    m Then "the caller is told it is signed out, even with half a minute left on the token"
    assertInstanceOf(SignedOutException::class.java, failure)
    assertNull(world.store.current)
  }

  @Test
  fun `Signing out while renewing leaves no session`() = coScenario { scope ->
    m Given "a renewal that the service has started to answer"
    val world = World(scope)
    world.renewal.gate = CompletableDeferred()
    val renewing = scope.async { world.manager.renewed(rejected = "access-1") }
    world.renewal.entered.await()

    m When "the session is ended, and the answer arrives after"
    val ending = scope.launch { world.manager.end() }
    scope.runCurrent()
    world.renewal.gate!!.complete(Unit)
    renewing.await()
    ending.join()

    m Then "the end comes last: the late pair is not what is left"
    assertEquals(listOf("write:access-2", "clear"), world.store.log)
    assertNull(world.store.current)
  }

  @Test
  fun `A renewed pair that could not be saved is still the one used`() = coScenario { scope ->
    m Given "a session, and a disk that refuses the next write"
    val world = World(scope)
    world.store.failNextWrite = IOException("disk full")

    m When "the pair is renewed, a token is asked for, and the pair is renewed again"
    val renewed = world.manager.renewed(rejected = "access-1")
    val token = world.manager.token()
    val again = world.manager.renewed(rejected = "access-2")

    // The old refresh token is spent the moment the service answers. Going back to the pair
    // on disk would present it a second time, which ends the session for good
    m Then "the new pair is used, and the spent refresh token is never sent again"
    assertEquals("access-2", renewed)
    assertEquals("access-2", token)
    assertEquals("access-3", again)
    assertEquals(listOf("refresh-1", "refresh-2"), world.renewal.asked)
    m And "the next pair reaches the disk"
    assertEquals(listOf("failed:access-2", "write:access-3"), world.store.log)
    assertEquals("access-3", world.store.current?.tokens?.access)
  }

  @Test
  fun `Ending the session forgets a pair that was never saved`() = coScenario { scope ->
    m Given "a renewed pair that could not be saved"
    val world = World(scope)
    world.store.failNextWrite = IOException("disk full")
    world.manager.renewed(rejected = "access-1")

    m When "the session is ended, and a token is asked for"
    world.manager.end()
    val token = world.manager.token()

    m Then "there is none"
    assertNull(token)
  }

  @Test
  fun `A session that starts is stored, and one that ends is cleared`() = coScenario { scope ->
    m Given "no session"
    val world = World(scope, initial = null)

    m When "one starts, a token is asked for, and it ends"
    world.manager.start(session(5))
    val token = world.manager.token()
    world.manager.end()

    m Then "the token was the one of that session, and nothing is left"
    assertEquals("access-5", token)
    assertEquals(listOf("write:access-5", "clear"), world.store.log)
  }
}
