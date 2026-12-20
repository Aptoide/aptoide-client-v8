package com.aptoide.android.aptoidegames.play_and_earn.data

import cm.aptoide.pt.test.gherkin.coScenario
import com.aptoide.android.aptoidegames.play_and_earn.domain.mmp.PaEMmpClickOutcome
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import java.io.IOException

// AND-1000: the MMP click's own answer, which used to be thrown away.
internal class OkHttpPaEMmpClickClientTest {

  private val called = mutableListOf<String>()

  /** A client that never reaches the network: every call ends as [answer] says. */
  private fun client(answer: (Interceptor.Chain) -> Response) = OkHttpPaEMmpClickClient(
    OkHttpClient.Builder()
      .addInterceptor { chain ->
        called += chain.request().url.toString()
        answer(chain)
      }
      .build()
  )

  private fun Interceptor.Chain.answer(code: Int) = Response.Builder()
    .request(request())
    .protocol(Protocol.HTTP_1_1)
    .code(code)
    .message("")
    .body("".toResponseBody())
    .build()

  @ParameterizedTest(name = "HTTP {0} is {1}")
  @CsvSource(
    "200, OK",
    "204, OK",
    "302, OK",
    "400, HTTP_ERROR",
    "404, HTTP_ERROR",
    "500, HTTP_ERROR",
  )
  fun `The MMP's status code decides the outcome`(code: Int, expected: PaEMmpClickOutcome) =
    coScenario {
      m Given "an MMP that answers the click with that status code"
      val client = client { it.answer(code) }

      m When "the click link is called"
      val outcome = client.call("https://app.appsflyer.com/x?clickid=click-1")

      m Then "the outcome follows the status code, after one call to that link"
      assertEquals(expected, outcome)
      assertEquals(listOf("https://app.appsflyer.com/x?clickid=click-1"), called)
    }

  @Test
  fun `An error where the link redirected to is not the link's own error`() = coScenario {
    m Given "an MMP that redirects the click to a page that is gone"
    val client = client { chain ->
      val redirect = Response.Builder()
        .request(chain.request())
        .protocol(Protocol.HTTP_1_1)
        .code(301)
        .message("")
        .build()
      chain.answer(404).newBuilder().priorResponse(redirect).build()
    }

    m When "the click link is called"
    val outcome = client.call("https://app.appsflyer.com/x?clickid=click-1")

    m Then "the outcome is a redirect error: the MMP itself took the click"
    assertEquals(PaEMmpClickOutcome.REDIRECT_ERROR, outcome)
  }

  @Test
  fun `A call that never gets an answer is a network error`() = coScenario {
    m Given "no connection to the MMP"
    val client = client { throw IOException("offline") }

    m When "the click link is called"
    val outcome = client.call("https://app.appsflyer.com/x?clickid=click-1")

    m Then "the outcome is a network error"
    assertEquals(PaEMmpClickOutcome.NETWORK_ERROR, outcome)
  }

  @Test
  fun `A link that is not a URL is a bad link`() = coScenario {
    m Given "a click link that is not a URL"
    val client = client { it.answer(200) }

    m When "the click link is called"
    val outcome = client.call("not a url")

    m Then "nothing is called, and the outcome is a bad link"
    assertEquals(PaEMmpClickOutcome.BAD_LINK, outcome)
    assertEquals(emptyList<String>(), called)
  }
}
