package com.aptoide.android.aptoidegames.play_and_earn.domain.integrity

import cm.aptoide.pt.aptoide_network.play_and_earn.PaEIntegrityToken
import cm.aptoide.pt.test.gherkin.coScenario
import cm.aptoide.pt.test.gherkin.scenario
import com.google.android.play.core.integrity.model.StandardIntegrityErrorCode
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.IOException

// AND-961: a Play Integrity token when Google gives one in time, otherwise none, never an error;
// after a failure Google is left alone for a minute.
@OptIn(ExperimentalCoroutinesApi::class)
internal class PlayIntegrityTokensTest {

  /** Google, faked: what preparing a provider and asking it for a token do. */
  private class FakeGateway : IntegrityGateway {
    val prepared = mutableListOf<Long>()
    var prepareGate: CompletableDeferred<Unit>? = null
    var prepareError: Throwable? = null

    /** Each request, as (provider number, request hash). */
    val requests = mutableListOf<Pair<Int, String>>()
    var requestGate: CompletableDeferred<Unit>? = null
    val requestErrors = ArrayDeque<Throwable>()

    /** Providers (by number) Google reports expired on every request. */
    val expiredProviders = mutableSetOf<Int>()
    private var tokens = 0

    override suspend fun prepare(cloudProjectNumber: Long): IntegrityTokenProvider {
      prepared += cloudProjectNumber
      val provider = prepared.size
      prepareGate?.await()
      prepareError?.let { throw it }
      return IntegrityTokenProvider { requestHash ->
        requests += provider to requestHash
        requestGate?.await()
        if (provider in expiredProviders) throw IntegrityProviderInvalidException()
        requestErrors.removeFirstOrNull()?.let { throw it }
        "token-${++tokens}"
      }
    }
  }

  private val gateway = FakeGateway()
  private var playServicesAvailable: () -> Boolean = { true }

  private fun TestScope.tokens(cloudProjectNumber: Long = PROJECT) = PlayIntegrityTokens(
    cloudProjectNumber = cloudProjectNumber,
    isPlayServicesAvailable = { playServicesAvailable() },
    gateway = gateway,
    appPackage = APP,
    elapsedMillis = { currentTime },
  )

  @Test
  fun `Google's token comes back with the app's package`() = coScenario { scope ->
    m Given "Google answering"
    val tokens = scope.tokens()

    m When "a token is asked for a request hash"
    val token = tokens.tokenFor("hash-1")

    m Then "it is Google's token with this app's package, for that hash and the project"
    assertEquals(PaEIntegrityToken("token-1", APP), token)
    assertEquals(listOf(1 to "hash-1"), gateway.requests)
    assertEquals(listOf(PROJECT), gateway.prepared)
  }

  @Test
  fun `Without a Cloud project number nothing is asked of Google`() = coScenario { scope ->
    m Given "a build whose Cloud project number is not set"
    val tokens = scope.tokens(cloudProjectNumber = 0L)

    m When "a token is asked for"
    val token = tokens.tokenFor("hash-1")

    m Then "there is none, and Google was not called"
    assertNull(token)
    assertEquals(emptyList<Long>(), gateway.prepared)
    assertEquals(emptyList<Pair<Int, String>>(), gateway.requests)
  }

  @Test
  fun `Without Google Play services there is no token`() = coScenario { scope ->
    m Given "a phone without Google Play services"
    playServicesAvailable = { false }

    m When "a token is asked for"
    val token = scope.tokens().tokenFor("hash-1")

    m Then "there is none, and Google was not called"
    assertNull(token)
    assertEquals(emptyList<Long>(), gateway.prepared)
  }

  @Test
  fun `A provider that takes too long to prepare gives no token after 10 seconds`() =
    coScenario { scope ->
      m Given "Google never finishing to prepare the provider"
      gateway.prepareGate = CompletableDeferred()
      val startedAt = scope.currentTime

      m When "a token is asked for"
      val token = scope.tokens().tokenFor("hash-1")

      m Then "there is none, and the caller had control back at exactly 10 seconds"
      assertNull(token)
      assertEquals(10_000L, scope.currentTime - startedAt)
    }

  @Test
  fun `A token that takes too long gives no token after 10 seconds`() = coScenario { scope ->
    m Given "Google never answering the token request"
    gateway.requestGate = CompletableDeferred()
    val startedAt = scope.currentTime

    m When "a token is asked for"
    val token = scope.tokens().tokenFor("hash-1")

    m Then "there is none, and the caller had control back at exactly 10 seconds"
    assertNull(token)
    assertEquals(10_000L, scope.currentTime - startedAt)
  }

  @Test
  fun `Two callers waiting on a hanging prepare both get control back at 10 seconds`() =
    coScenario { scope ->
      m Given "Google never finishing to prepare the provider"
      gateway.prepareGate = CompletableDeferred()
      val tokens = scope.tokens()
      val startedAt = scope.currentTime

      m When "two tokens are asked for at once, one of them waiting for the other's prepare"
      val asked = listOf("hash-1", "hash-2").map {
        scope.async { tokens.tokenFor(it) to scope.currentTime }
      }
      val answers = asked.awaitAll()

      m Then "both got none at exactly 10 seconds, and one prepare was started"
      assertEquals(List(2) { null to startedAt + 10_000L }, answers)
      assertEquals(1, gateway.prepared.size)
    }

  @Test
  fun `An error from Google gives no token`() = coScenario { scope ->
    m Given "Google failing the request, then failing to prepare"
    gateway.requestErrors += IOException("network")
    val tokens = scope.tokens()

    m When "a token is asked for, then again with a new instance whose prepare fails"
    val first = tokens.tokenFor("hash-1")
    gateway.prepareError = IllegalStateException("API not available")
    val second = scope.tokens().tokenFor("hash-2")

    m Then "neither gives a token, and nothing was thrown"
    assertNull(first)
    assertNull(second)
  }

  @Test
  fun `An error that is not an expired provider is not retried`() = coScenario { scope ->
    m Given "Google failing the request on the network"
    gateway.requestErrors += IOException("network")

    m When "a token is asked for"
    scope.tokens().tokenFor("hash-1")

    m Then "one provider was prepared and asked once"
    assertEquals(1, gateway.prepared.size)
    assertEquals(1, gateway.requests.size)
  }

  @Test
  fun `Missing Play classes on the phone give no token`() = coScenario { scope ->
    m Given "the Play library failing to link, in the gateway, then in the Play services check"
    gateway.prepareError = NoClassDefFoundError("com/google/android/play/core/integrity/x")
    val throughGateway = scope.tokens()

    m When "a token is asked for from each"
    val first = throughGateway.tokenFor("hash-1")
    playServicesAvailable = { throw NoSuchMethodError("isGooglePlayServicesAvailable") }
    val second = scope.tokens().tokenFor("hash-2")

    m Then "neither gives a token, and neither error came out"
    assertNull(first)
    assertNull(second)
  }

  @Test
  fun `After a failure Google is not called again for a minute`() = coScenario { scope ->
    m Given "a token request that failed"
    gateway.requestErrors += IOException("network")
    val tokens = scope.tokens()
    tokens.tokenFor("hash-1")

    m When "tokens are asked for just before a minute has passed, then at the minute"
    scope.advanceTimeBy(PlayIntegrityTokens.COOL_DOWN_MILLIS - 1)
    val tooSoon = tokens.tokenFor("hash-2")
    val requestsTooSoon = gateway.requests.size
    scope.advanceTimeBy(1)
    val atTheMinute = tokens.tokenFor("hash-3")

    m Then "the first gave none without calling Google, the second asked and got a token"
    assertNull(tooSoon)
    assertEquals(1, requestsTooSoon)
    assertEquals(PaEIntegrityToken("token-1", APP), atTheMinute)
  }

  @Test
  fun `A prepare that timed out leaves no provider and is started again after the cool-down`() =
    coScenario { scope ->
      m Given "a prepare that timed out"
      gateway.prepareGate = CompletableDeferred()
      val tokens = scope.tokens()
      tokens.tokenFor("hash-1")

      m When "Google is ready again and a token is asked for once the cool-down is over"
      gateway.prepareGate = null
      scope.advanceTimeBy(PlayIntegrityTokens.COOL_DOWN_MILLIS)
      val token = tokens.tokenFor("hash-2")

      m Then "a new provider was prepared and gave the token"
      assertEquals(PaEIntegrityToken("token-1", APP), token)
      assertEquals(2, gateway.prepared.size)
      assertEquals(listOf(2 to "hash-2"), gateway.requests)
    }

  @Test
  fun `An expired provider is prepared again once and the request retried once`() =
    coScenario { scope ->
      m Given "the prepared provider having expired"
      gateway.requestErrors += IntegrityProviderInvalidException()
      val tokens = scope.tokens()

      m When "a token is asked for, and another right after"
      val token = tokens.tokenFor("hash-1")
      val next = tokens.tokenFor("hash-2")

      m Then "a second provider gave the token for the same hash; no cool-down followed"
      assertEquals(PaEIntegrityToken("token-1", APP), token)
      assertEquals(PaEIntegrityToken("token-2", APP), next)
      assertEquals(listOf(PROJECT, PROJECT), gateway.prepared)
      assertEquals(listOf(1 to "hash-1", 2 to "hash-1", 2 to "hash-2"), gateway.requests)
    }

  @Test
  fun `A provider still invalid after preparing it again gives no token`() =
    coScenario { scope ->
      m Given "every provider reported invalid"
      repeat(3) { gateway.requestErrors += IntegrityProviderInvalidException() }

      m When "a token is asked for"
      val token = scope.tokens().tokenFor("hash-1")

      m Then "there is none after one new provider and one retry"
      assertNull(token)
      assertEquals(2, gateway.prepared.size)
      assertEquals(2, gateway.requests.size)
    }

  @Test
  fun `Two requests that find the provider expired prepare one new provider`() =
    coScenario { scope ->
      m Given "a provider in use, which expires while two requests wait for it"
      val tokens = scope.tokens()
      tokens.tokenFor("hash-0")
      gateway.requestGate = CompletableDeferred()
      gateway.expiredProviders += 1

      m When "two tokens are asked for at once, then Google answers both as expired"
      val asked = listOf("hash-1", "hash-2").map { scope.async { tokens.tokenFor(it) } }
      scope.runCurrent()
      gateway.requestGate?.complete(Unit)
      val answers = asked.awaitAll()

      m Then "one new provider was prepared and both got a token from it"
      assertEquals(2, gateway.prepared.size)
      assertEquals(setOf("token-2", "token-3"), answers.map { it?.token }.toSet())
      assertEquals(listOf(2, 2), gateway.requests.drop(3).map { it.first })
    }

  @Test
  fun `The provider is prepared once and kept for the next requests`() = coScenario { scope ->
    m Given "a token already obtained"
    val tokens = scope.tokens()
    tokens.tokenFor("hash-1")

    m When "two more tokens are asked for"
    val next = listOf(tokens.tokenFor("hash-2"), tokens.tokenFor("hash-3"))

    m Then "each is new, all from the one provider"
    assertEquals(listOf("token-2", "token-3"), next.map { it?.token })
    assertEquals(1, gateway.prepared.size)
    assertEquals(listOf(1, 1, 1), gateway.requests.map { it.first })
  }

  @Test
  fun `Two requests at the same time prepare one provider`() = coScenario { scope ->
    m Given "a provider still being prepared"
    gateway.prepareGate = CompletableDeferred()
    val tokens = scope.tokens()

    m When "two tokens are asked for at once, then the provider is ready"
    val asked = listOf("hash-1", "hash-2").map { scope.async { tokens.tokenFor(it) } }
    scope.runCurrent()
    gateway.prepareGate?.complete(Unit)
    val answers = asked.awaitAll()

    m Then "one provider was prepared and both got a token"
    assertEquals(1, gateway.prepared.size)
    assertEquals(setOf("token-1", "token-2"), answers.map { it?.token }.toSet())
  }

  @Test
  fun `Only Google's provider-invalid code means preparing a new provider`() = scenario {
    m Given "Google's error codes"
    val invalid = StandardIntegrityErrorCode.INTEGRITY_TOKEN_PROVIDER_INVALID
    val others = listOf(
      StandardIntegrityErrorCode.NETWORK_ERROR,
      StandardIntegrityErrorCode.TOO_MANY_REQUESTS,
      StandardIntegrityErrorCode.CLIENT_TRANSIENT_ERROR,
      StandardIntegrityErrorCode.INTERNAL_ERROR,
    )

    m When "each is mapped"
    val mapped = isProviderInvalid(invalid) to others.map(::isProviderInvalid)

    m Then "only the provider-invalid code (-19) is"
    assertEquals(-19, invalid)
    assertTrue(mapped.first)
    assertFalse(mapped.second.any { it })
  }

  private companion object {
    const val PROJECT = 123_456_789_012L
    const val APP = "cm.aptoide.pt.dev"
  }
}
