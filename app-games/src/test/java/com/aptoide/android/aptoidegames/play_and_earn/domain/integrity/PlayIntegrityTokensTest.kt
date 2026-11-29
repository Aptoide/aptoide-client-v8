package com.aptoide.android.aptoidegames.play_and_earn.domain.integrity

import cm.aptoide.pt.aptoide_network.play_and_earn.PaEIntegrityToken
import cm.aptoide.pt.test.gherkin.coScenario
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import java.io.IOException

// AND-961: a Play Integrity token when Google gives one in time, otherwise none, never an error.
@OptIn(ExperimentalCoroutinesApi::class)
internal class PlayIntegrityTokensTest {

  /** Google, faked: what preparing a provider and asking it for a token do. */
  private class FakeGateway : IntegrityGateway {
    val prepared = mutableListOf<Long>()
    var prepareGate: CompletableDeferred<Unit>? = null
    var prepareError: Exception? = null

    /** Each request, as (provider number, request hash). */
    val requests = mutableListOf<Pair<Int, String>>()
    var requestGate: CompletableDeferred<Unit>? = null
    val requestErrors = ArrayDeque<Exception>()
    private var tokens = 0

    override suspend fun prepare(cloudProjectNumber: Long): IntegrityTokenProvider {
      prepared += cloudProjectNumber
      val provider = prepared.size
      prepareGate?.await()
      prepareError?.let { throw it }
      return IntegrityTokenProvider { requestHash ->
        requests += provider to requestHash
        requestGate?.await()
        requestErrors.removeFirstOrNull()?.let { throw it }
        "token-${++tokens}"
      }
    }
  }

  private val gateway = FakeGateway()
  private var playServicesAvailable = true

  private fun tokens(cloudProjectNumber: Long = PROJECT) = PlayIntegrityTokens(
    cloudProjectNumber = cloudProjectNumber,
    isPlayServicesAvailable = { playServicesAvailable },
    gateway = gateway,
    appPackage = APP,
  )

  @Test
  fun `Google's token comes back with the app's package`() = coScenario {
    m Given "Google answering"
    val tokens = tokens()

    m When "a token is asked for a request hash"
    val token = tokens.tokenFor("hash-1")

    m Then "it is Google's token with this app's package, for that hash and the project"
    assertEquals(PaEIntegrityToken("token-1", APP), token)
    assertEquals(listOf(1 to "hash-1"), gateway.requests)
    assertEquals(listOf(PROJECT), gateway.prepared)
  }

  @Test
  fun `Without a Cloud project number nothing is asked of Google`() = coScenario {
    m Given "a build whose Cloud project number is not set"
    val tokens = tokens(cloudProjectNumber = 0L)

    m When "a token is asked for"
    val token = tokens.tokenFor("hash-1")

    m Then "there is none, and Google was not called"
    assertNull(token)
    assertEquals(emptyList<Long>(), gateway.prepared)
    assertEquals(emptyList<Pair<Int, String>>(), gateway.requests)
  }

  @Test
  fun `Without Google Play services there is no token`() = coScenario {
    m Given "a phone without Google Play services"
    playServicesAvailable = false

    m When "a token is asked for"
    val token = tokens().tokenFor("hash-1")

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
      val token = tokens().tokenFor("hash-1")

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
    val token = tokens().tokenFor("hash-1")

    m Then "there is none, and the caller had control back at exactly 10 seconds"
    assertNull(token)
    assertEquals(10_000L, scope.currentTime - startedAt)
  }

  @Test
  fun `An error from Google gives no token`() = coScenario {
    m Given "Google failing the request, then failing to prepare"
    gateway.requestErrors += IOException("network")
    val tokens = tokens()

    m When "a token is asked for, then again with a new instance whose prepare fails"
    val first = tokens.tokenFor("hash-1")
    gateway.prepareError = IllegalStateException("API not available")
    val second = tokens().tokenFor("hash-2")

    m Then "neither gives a token, and nothing was thrown"
    assertNull(first)
    assertNull(second)
  }

  @Test
  fun `An expired provider is prepared again once and the request retried once`() =
    coScenario {
      m Given "the prepared provider having expired"
      gateway.requestErrors += IntegrityProviderInvalidException()
      val tokens = tokens()

      m When "a token is asked for"
      val token = tokens.tokenFor("hash-1")

      m Then "a second provider was prepared and gave the token for the same hash"
      assertEquals(PaEIntegrityToken("token-1", APP), token)
      assertEquals(listOf(PROJECT, PROJECT), gateway.prepared)
      assertEquals(listOf(1 to "hash-1", 2 to "hash-1"), gateway.requests)
    }

  @Test
  fun `A provider still invalid after preparing it again gives no token`() = coScenario {
    m Given "every provider reported invalid"
    gateway.requestErrors += IntegrityProviderInvalidException()
    gateway.requestErrors += IntegrityProviderInvalidException()
    gateway.requestErrors += IntegrityProviderInvalidException()

    m When "a token is asked for"
    val token = tokens().tokenFor("hash-1")

    m Then "there is none after one new provider and one retry"
    assertNull(token)
    assertEquals(2, gateway.prepared.size)
    assertEquals(2, gateway.requests.size)
  }

  @Test
  fun `The provider is prepared once and kept for the next requests`() = coScenario {
    m Given "a token already obtained"
    val tokens = tokens()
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
    val tokens = tokens()

    m When "two tokens are asked for at once, then the provider is ready"
    val asked = listOf("hash-1", "hash-2").map { scope.async { tokens.tokenFor(it) } }
    scope.runCurrent()
    gateway.prepareGate?.complete(Unit)
    val answers = asked.awaitAll()

    m Then "one provider was prepared and both got a token"
    assertEquals(1, gateway.prepared.size)
    assertEquals(setOf("token-1", "token-2"), answers.map { it?.token }.toSet())
  }

  private companion object {
    const val PROJECT = 123_456_789_012L
    const val APP = "cm.aptoide.pt.dev"
  }
}
