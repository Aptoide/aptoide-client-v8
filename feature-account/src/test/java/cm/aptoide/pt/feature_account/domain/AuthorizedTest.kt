package cm.aptoide.pt.feature_account.domain

import cm.aptoide.pt.device_api.error.DeviceApiException
import cm.aptoide.pt.test.gherkin.coScenario
import kotlinx.coroutines.ExperimentalCoroutinesApi
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Test
import retrofit2.HttpException
import retrofit2.Response

/** A call that needs a token: which token it carries, and what a refusal of it does. */
@ExperimentalCoroutinesApi
internal class AuthorizedTest {

  private class Tokens(var current: String? = "access-1", val next: String? = "access-2") :
    BearerSource {
    val renewedFor = mutableListOf<String>()

    override suspend fun token() = current

    override suspend fun renewed(rejected: String): String? {
      renewedFor += rejected
      current = next
      return next
    }
  }

  @Test
  fun `A call carries the token as a bearer`() = coScenario {
    m Given "a session"
    val tokens = Tokens()
    val sent = mutableListOf<String>()

    m When "a call is made"
    val answer = Authorized(tokens).call { authorization ->
      sent += authorization
      "done"
    }

    m Then "it carries the bearer, once, and its answer is the answer"
    assertEquals(listOf("Bearer access-1"), sent)
    assertEquals("done", answer)
    assertEquals(emptyList<String>(), tokens.renewedFor)
  }

  @Test
  fun `A refused call is tried once more with a new token`() = coScenario {
    m Given "a session whose token the service refuses"
    val tokens = Tokens()
    val sent = mutableListOf<String>()

    m When "a call is made"
    val answer = Authorized(tokens).call { authorization ->
      sent += authorization
      if (authorization == "Bearer access-1") throw DeviceApiException.Unauthorized("no")
      "done"
    }

    m Then "the token is renewed and the call is made again with the new one"
    assertEquals(listOf("access-1"), tokens.renewedFor)
    assertEquals(listOf("Bearer access-1", "Bearer access-2"), sent)
    assertEquals("done", answer)
  }

  @Test
  fun `A refusal the caller did not translate is renewed all the same`() = coScenario {
    m Given "a call that hands a generated route as it is, and a token the service refuses"
    val tokens = Tokens()
    val sent = mutableListOf<String>()
    val refusal = HttpException(
      Response.error<Unit>(401, """{"status":401,"title":"Unauthorized"}""".toResponseBody())
    )

    m When "the call is made"
    val answer = Authorized(tokens).call { authorization ->
      sent += authorization
      if (authorization == "Bearer access-1") throw refusal
      "done"
    }

    // A route called without the wrapper of the device API throws what the HTTP client
    // throws. Missing that would lose the renewal without a word
    m Then "the token is renewed and the call made again"
    assertEquals(listOf("Bearer access-1", "Bearer access-2"), sent)
    assertEquals("done", answer)
  }

  @Test
  fun `A second refusal reaches the caller`() = coScenario {
    m Given "a service that refuses whatever token it gets"
    val tokens = Tokens()
    var calls = 0

    m When "a call is made"
    val failure = runCatching {
      Authorized(tokens).call<Unit> {
        calls++
        throw DeviceApiException.Unauthorized("no")
      }
    }.exceptionOrNull()

    m Then "it is tried twice and no more, and the refusal reaches the caller"
    assertEquals(2, calls)
    assertEquals(listOf("access-1"), tokens.renewedFor)
    assertInstanceOf(DeviceApiException.Unauthorized::class.java, failure)
  }

  @Test
  fun `Signed out, nothing is called`() = coScenario {
    m Given "no session"
    val tokens = Tokens(current = null)
    var calls = 0

    m When "a call is made"
    val failure = runCatching { Authorized(tokens).call { calls++ } }.exceptionOrNull()

    m Then "the caller is told it is signed out, and no request was made"
    assertInstanceOf(SignedOutException::class.java, failure)
    assertEquals(0, calls)
  }

  @Test
  fun `A session that ends while renewing is told as signed out`() = coScenario {
    m Given "a session that is gone by the time its token is refused"
    val tokens = Tokens(next = null)

    m When "a call is made and refused"
    val failure = runCatching {
      Authorized(tokens).call<Unit> { throw DeviceApiException.Unauthorized("no") }
    }.exceptionOrNull()

    m Then "the caller is told it is signed out"
    assertInstanceOf(SignedOutException::class.java, failure)
  }

  @Test
  fun `A failure that is not a refusal is not tried again`() = coScenario {
    m Given "a service that says the limit of the day was reached"
    val tokens = Tokens()
    var calls = 0

    m When "a call is made"
    val failure = runCatching {
      Authorized(tokens).call<Unit> {
        calls++
        throw DeviceApiException.RateLimited("Daily review limit reached")
      }
    }.exceptionOrNull()

    m Then "it reaches the caller after one try, and the token is left alone"
    assertEquals(1, calls)
    assertEquals(emptyList<String>(), tokens.renewedFor)
    assertInstanceOf(DeviceApiException.RateLimited::class.java, failure)
  }

  @Test
  fun `A call made once is not tried again when it is refused`() = coScenario {
    m Given "a step whose refusal may mean a wrong code and not a bad token"
    val tokens = Tokens()
    var calls = 0

    m When "it is made once and refused"
    val failure = runCatching {
      Authorized(tokens).once<Unit> {
        calls++
        throw DeviceApiException.Unauthorized("no")
      }
    }.exceptionOrNull()

    m Then "the refusal reaches the caller after one try, and nothing is renewed"
    assertEquals(1, calls)
    assertEquals(emptyList<String>(), tokens.renewedFor)
    assertInstanceOf(DeviceApiException.Unauthorized::class.java, failure)
  }
}
