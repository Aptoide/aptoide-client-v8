package cm.aptoide.pt.play_and_earn.sessions.data

import cm.aptoide.pt.exception_handler.ExceptionHandler
import cm.aptoide.pt.play_and_earn.sessions.data.model.RiskSignalsAnswerJson
import cm.aptoide.pt.play_and_earn.sessions.data.model.RiskSignalsRequestJson
import cm.aptoide.pt.test.gherkin.coScenario
import com.google.gson.Gson
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import retrofit2.HttpException
import retrofit2.Response
import java.io.IOException

// AND-960: the app sends what its device checks found; the backend only says it received it.
@OptIn(ExperimentalCoroutinesApi::class)
internal class DefaultPaERiskSignalsRepositoryTest {

  private class FakeRiskSignalsApi : RiskSignalsApi {
    val requests = mutableListOf<RiskSignalsRequestJson>()
    var error: Throwable? = null

    override suspend fun send(request: RiskSignalsRequestJson): RiskSignalsAnswerJson {
      requests += request
      return error?.let { throw it } ?: RiskSignalsAnswerJson(received = true)
    }
  }

  private class RecordingExceptionHandler : ExceptionHandler {
    val recorded = mutableListOf<Throwable>()
    override fun recordException(exception: Throwable) {
      recorded += exception
    }
  }

  private val api = FakeRiskSignalsApi()
  private val exceptionHandler = RecordingExceptionHandler()
  private val gson = Gson()

  private fun repository(scope: TestScope) = DefaultPaERiskSignalsRepository(
    api = api,
    dispatcher = StandardTestDispatcher(scope.testScheduler),
    exceptionHandler = exceptionHandler,
  )

  private fun httpError(code: Int) = HttpException(
    Response.error<Any>(code, "{}".toResponseBody("application/json".toMediaType()))
  )

  @Test
  fun `The body carries every check by name and the app signature`() = coScenario { scope ->
    m Given "two checks ran"
    val checks = linkedMapOf("xposed" to "fired", "root_files" to "clear")

    m When "the report is sent"
    val result = repository(scope).send(checks, appSignature = "ab".repeat(32))

    m Then "it succeeds, with both checks and the signature in the body"
    assertTrue(result.isSuccess)
    assertEquals(
      listOf(
        """{"checks":{"xposed":"fired","root_files":"clear"},""" +
          """"app_signature":"${"ab".repeat(32)}"}"""
      ),
      api.requests.map(gson::toJson)
    )
  }

  @Test
  fun `A signature that could not be read is left out`() = coScenario { scope ->
    m Given "the app could not read its own signature"
    val checks = mapOf("debugger" to "failed")

    m When "the report is sent"
    repository(scope).send(checks, appSignature = null)

    m Then "the body has the checks only"
    assertEquals(
      listOf("""{"checks":{"debugger":"failed"}}"""),
      api.requests.map(gson::toJson)
    )
  }

  @Test
  fun `Being offline is a plain failure, not an error report`() = coScenario { scope ->
    m Given "there is no network"
    val offline = IOException("offline")
    api.error = offline

    m When "the report is sent"
    val result = repository(scope).send(mapOf("xposed" to "clear"), appSignature = null)

    m Then "it fails with that error and nothing goes to Crashlytics"
    assertSame(offline, result.exceptionOrNull())
    assertEquals(emptyList<Throwable>(), exceptionHandler.recorded)
  }

  @ParameterizedTest(name = "HTTP {0}")
  @ValueSource(ints = [401, 403, 500, 503])
  fun `A backend or gateway that turns it down is a plain failure too`(code: Int) =
    coScenario { scope ->
      m Given "the answer is $code"
      api.error = httpError(code)

      m When "the report is sent"
      val result = repository(scope).send(mapOf("xposed" to "clear"), appSignature = null)

      m Then "it fails and nothing goes to Crashlytics"
      assertTrue(result.isFailure)
      assertEquals(emptyList<Throwable>(), exceptionHandler.recorded)
    }

  @Test
  fun `An answer that is not the expected one is reported`() = coScenario { scope ->
    m Given "the answer cannot be read"
    val unreadable = IllegalStateException("Expected BEGIN_OBJECT")
    api.error = unreadable

    m When "the report is sent"
    val result = repository(scope).send(mapOf("xposed" to "clear"), appSignature = null)

    m Then "it fails and the error goes to Crashlytics"
    assertTrue(result.isFailure)
    assertEquals(listOf<Throwable>(unreadable), exceptionHandler.recorded)
  }

  @Test
  fun `A report the backend calls malformed is our bug, and is reported`() = coScenario { scope ->
    m Given "the backend answers 422"
    val malformed = httpError(422)
    api.error = malformed

    m When "the report is sent"
    val result = repository(scope).send(mapOf("xposed" to "clear"), appSignature = null)

    m Then "it fails and the error goes to Crashlytics"
    assertTrue(result.isFailure)
    assertEquals(listOf<Throwable>(malformed), exceptionHandler.recorded)
  }
}
