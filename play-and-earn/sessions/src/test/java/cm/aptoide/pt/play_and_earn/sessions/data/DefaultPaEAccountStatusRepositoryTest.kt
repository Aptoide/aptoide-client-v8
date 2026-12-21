package cm.aptoide.pt.play_and_earn.sessions.data

import cm.aptoide.pt.aptoide_network.play_and_earn.PaERestrictionInfo
import cm.aptoide.pt.aptoide_network.play_and_earn.PaERestrictionReason
import cm.aptoide.pt.play_and_earn.sessions.data.model.AccountStatusJson
import cm.aptoide.pt.test.gherkin.coScenario
import com.google.gson.Gson
import com.google.gson.JsonSyntaxException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.MethodSource
import retrofit2.HttpException
import retrofit2.Response
import java.io.IOException
import java.time.Instant

// AND-951: the account status is a convenience, not a control: a clear answer is that answer,
// anything else is "could not tell", and its failures are nobody's crash.
@OptIn(ExperimentalCoroutinesApi::class)
internal class DefaultPaEAccountStatusRepositoryTest {

  private class FakeAccountStatusApi : AccountStatusApi {
    var answer: AccountStatusJson? = null
    var error: Throwable? = null

    override suspend fun getAccountStatus(): AccountStatusJson =
      error?.let { throw it } ?: answer ?: throw IllegalStateException("No answer")
  }

  private val api = FakeAccountStatusApi()

  @Test
  fun `A restricted account is restricted`() = coScenario { scope ->
    m Given "the backend says the account is restricted"
    api.answer = AccountStatusJson(restricted = true)

    m When "the status is asked"
    val status = repository(scope).getStatus().status

    m Then "it is restricted"
    assertEquals(PaEAccountStatus.RESTRICTED, status)
  }

  @Test
  fun `An account in good standing is not restricted`() = coScenario { scope ->
    m Given "the backend says the account is not restricted"
    api.answer = AccountStatusJson(restricted = false)

    m When "the status is asked"
    val status = repository(scope).getStatus().status

    m Then "it is not restricted"
    assertEquals(PaEAccountStatus.NOT_RESTRICTED, status)
  }

  @Test
  fun `An answer without the field cannot tell`() = coScenario { scope ->
    m Given "the backend answers without a restricted field"
    api.answer = AccountStatusJson(restricted = null)

    m When "the status is asked"
    val status = repository(scope).getStatus().status

    m Then "it cannot tell"
    assertEquals(PaEAccountStatus.UNKNOWN, status)
  }

  @ParameterizedTest(name = "{0}")
  @MethodSource("failures")
  fun `Any failure cannot tell`(name: String, error: Throwable) = coScenario { scope ->
    m Given "the status call fails with $name"
    api.error = error

    m When "the status is asked"
    val status = repository(scope).getStatus().status

    m Then "it cannot tell, and the failure does not escape"
    assertEquals(PaEAccountStatus.UNKNOWN, status)
  }

  // AND-1008 (backend B1): with RISK_EXPOSE_RESTRICTION_REASON on, why and until when.
  @Test
  fun `A restricted account comes with its reason and end`() = coScenario { scope ->
    m Given "the backend says the account is restricted for country changes until a time"
    api.answer = AccountStatusJson(
      restricted = true,
      reason = "country_changes",
      endsAt = "2026-12-21T10:00:00Z",
      permanent = false,
    )

    m When "the status is asked"
    val answer = repository(scope).getStatus()

    m Then "it is restricted, with that reason and end"
    assertEquals(
      PaEAccountStatusAnswer(
        PaEAccountStatus.RESTRICTED,
        PaERestrictionInfo(
          PaERestrictionReason.COUNTRY_CHANGES,
          Instant.parse("2026-12-21T10:00:00Z"),
          permanent = false,
        ),
      ),
      answer
    )
  }

  @Test
  fun `A restricted account without details has no restriction info`() = coScenario { scope ->
    m Given "the backend, with the switch off, only says the account is restricted"
    api.answer = AccountStatusJson(restricted = true)

    m When "the status is asked"
    val answer = repository(scope).getStatus()

    m Then "it is restricted, and nothing more is known"
    assertEquals(PaEAccountStatusAnswer(PaEAccountStatus.RESTRICTED), answer)
  }

  @Test
  fun `An account in good standing carries no restriction`() = coScenario { scope ->
    m Given "the backend says the account is fine, with the switch on (three nulls)"
    api.answer = AccountStatusJson(restricted = false, reason = "manual", permanent = true)

    m When "the status is asked"
    val answer = repository(scope).getStatus()

    m Then "it is not restricted, with no restriction info"
    assertEquals(PaEAccountStatusAnswer(PaEAccountStatus.NOT_RESTRICTED), answer)
  }

  @Test
  fun `The body is read with the backend's field names`() = coScenario { scope ->
    m Given "the backend's JSON body"
    val json = """{"restricted":true,"reason":"manual","ends_at":null,"permanent":true,""" +
      """"first_redeem_at":null}"""

    m When "it is read as the status body"
    val body = Gson().fromJson(json, AccountStatusJson::class.java)

    m Then "each field is read"
    assertEquals(AccountStatusJson(true, "manual", null, true), body)
  }

  // Nothing to report through: the repository takes no exception handler at all.
  // AND-1011 (B4): the first-redeem time comes with the status, and is optional.
  @Test
  fun `The first-redeem time is read with the status`() = coScenario { scope ->
    m Given "the backend says the account may first redeem at 2026-12-21 10:00 UTC"
    api.answer = AccountStatusJson(restricted = false, firstRedeemAt = "2026-12-21T10:00:00Z")

    m When "the status is asked"
    val answer = repository(scope).getStatus()

    m Then "the time comes with the answer"
    assertEquals(
      PaEAccountStatusAnswer(
        status = PaEAccountStatus.NOT_RESTRICTED,
        firstRedeemAt = Instant.parse("2026-12-21T10:00:00Z"),
      ),
      answer
    )
  }

  @Test
  fun `A missing or unreadable first-redeem time is none, and the status still counts`() =
    coScenario { scope ->
      m Given "answers without the time, with null, and with a time that is not one"
      val bodies = listOf(
        """{"restricted": true}""",
        """{"restricted": true, "first_redeem_at": null}""",
        """{"restricted": true, "first_redeem_at": "tomorrow"}""",
      )

      m When "the status is asked for each"
      val answers = bodies.map { body ->
        api.answer = Gson().fromJson(body, AccountStatusJson::class.java)
        repository(scope).getStatus()
      }

      m Then "each is restricted, with no time"
      answers.forEach { assertEquals(PaEAccountStatusAnswer(PaEAccountStatus.RESTRICTED), it) }
    }

  private fun repository(scope: TestScope) =
    DefaultPaEAccountStatusRepository(
      api = api,
      dispatcher = StandardTestDispatcher(scope.testScheduler),
    )

  companion object {
    private fun httpError(code: Int, body: String) = HttpException(
      Response.error<Any>(code, body.toResponseBody("application/json".toMediaType()))
    )

    @JvmStatic
    fun failures() = listOf(
      arrayOf("a network failure", IOException("offline")),
      arrayOf("a server error", httpError(500, """{"detail":"Internal error"}""")),
      arrayOf("a 502 page", httpError(502, "<html>Bad gateway</html>")),
      arrayOf("an expired sign-in", httpError(401, """{"detail":"Not authenticated"}""")),
      arrayOf("a malformed body", JsonSyntaxException("Expected BOOLEAN")),
    )
  }
}
