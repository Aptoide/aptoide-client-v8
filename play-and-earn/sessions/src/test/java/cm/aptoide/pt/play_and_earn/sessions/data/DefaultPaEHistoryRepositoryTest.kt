package cm.aptoide.pt.play_and_earn.sessions.data

import cm.aptoide.pt.play_and_earn.sessions.data.model.EarnedJson
import cm.aptoide.pt.play_and_earn.sessions.data.model.HistoryJson
import cm.aptoide.pt.play_and_earn.sessions.data.model.RedeemedJson
import cm.aptoide.pt.play_and_earn.sessions.domain.PAE_HISTORY_LIMIT
import cm.aptoide.pt.play_and_earn.sessions.domain.PaEEarned
import cm.aptoide.pt.play_and_earn.sessions.domain.PaEEarnedKind
import cm.aptoide.pt.play_and_earn.sessions.domain.PaEHistory
import cm.aptoide.pt.play_and_earn.sessions.domain.PaERedeemStatus
import cm.aptoide.pt.play_and_earn.sessions.domain.PaERedeemed
import cm.aptoide.pt.test.gherkin.coScenario
import com.google.gson.Gson
import com.google.gson.JsonSyntaxException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.MethodSource
import retrofit2.HttpException
import retrofit2.Response
import java.io.IOException
import java.time.Instant

// AND-1012 (C8): the History screen reads the backend's one route (B2). A route that is missing
// or refused at the edge is "not available"; anything else that fails is a failure; neither is a
// crash, and nothing is kept between calls.
@OptIn(ExperimentalCoroutinesApi::class)
internal class DefaultPaEHistoryRepositoryTest {

  private class FakeHistoryApi : PaEHistoryApi {
    var answer: HistoryJson? = null
    var error: Throwable? = null
    var calls = 0
    var limit: Int? = null

    override suspend fun getHistory(limit: Int): HistoryJson {
      calls++
      this.limit = limit
      return error?.let { throw it } ?: answer ?: throw IllegalStateException("No answer")
    }
  }

  private val api = FakeHistoryApi()

  @Test
  fun `Both lists are read, newest first as the backend sends them`() = coScenario { scope ->
    m Given "the backend returns two rewards, the bonus and two redeems"
    api.answer = HistoryJson(
      earned = listOf(
        EarnedJson(
          title = "Reach level 10",
          packageName = "com.blockamo",
          appName = "Blockamo",
          units = 100,
          at = "2026-12-18T15:21:00Z",
          kind = "mission",
        ),
        EarnedJson(
          title = "Play 20 minutes",
          packageName = "com.pixelblast",
          appName = "Pixel Blast",
          units = 40,
          at = "2026-12-17T19:02:00.123456Z",
          kind = "mission",
        ),
        EarnedJson(
          title = "Sign in",
          packageName = null,
          appName = null,
          units = 50,
          at = "2026-12-17T18:40:00Z",
          kind = "sign_in_bonus",
        ),
      ),
      redeemed = listOf(
        RedeemedJson(
          reward = "FREE_FIRE_DIAMOND",
          units = 500,
          at = "2026-12-19T09:30:00Z",
          status = "being_checked",
          unitsReturned = false,
        ),
        RedeemedJson(
          reward = "ROBLOX_ROBUX",
          units = 500,
          at = "2026-12-12T10:05:00Z",
          status = "sent",
          unitsReturned = false,
        ),
      ),
      earnedHasMore = false,
      redeemedHasMore = true,
    )

    m When "the history is asked"
    val answer = repository(scope).getHistory()

    m Then "it is the same rows, in the same order, with the has-more flags"
    assertEquals(
      PaEHistoryAnswer.Loaded(
        PaEHistory(
          earned = listOf(
            PaEEarned(
              title = "Reach level 10",
              appName = "Blockamo",
              packageName = "com.blockamo",
              units = 100,
              at = Instant.parse("2026-12-18T15:21:00Z"),
              kind = PaEEarnedKind.MISSION,
            ),
            PaEEarned(
              title = "Play 20 minutes",
              appName = "Pixel Blast",
              packageName = "com.pixelblast",
              units = 40,
              at = Instant.parse("2026-12-17T19:02:00.123456Z"),
              kind = PaEEarnedKind.MISSION,
            ),
            PaEEarned(
              title = "Sign in",
              appName = null,
              packageName = null,
              units = 50,
              at = Instant.parse("2026-12-17T18:40:00Z"),
              kind = PaEEarnedKind.SIGN_IN_BONUS,
            ),
          ),
          redeemed = listOf(
            PaERedeemed(
              reward = "FREE_FIRE_DIAMOND",
              units = 500,
              at = Instant.parse("2026-12-19T09:30:00Z"),
              status = PaERedeemStatus.BEING_CHECKED,
              unitsReturned = false,
            ),
            PaERedeemed(
              reward = "ROBLOX_ROBUX",
              units = 500,
              at = Instant.parse("2026-12-12T10:05:00Z"),
              status = PaERedeemStatus.SENT,
              unitsReturned = false,
            ),
          ),
          earnedHasMore = false,
          redeemedHasMore = true,
        )
      ),
      answer
    )
  }

  @ParameterizedTest(name = "{0} reads as {1}")
  @MethodSource("statuses")
  fun `Each redeem status maps to its label, an unknown one to being checked`(
    status: String?,
    expected: PaERedeemStatus,
  ) = coScenario { scope ->
    m Given "a redeem with the status $status"
    api.answer = HistoryJson(redeemed = listOf(redeem(status = status)))

    m When "the history is asked"
    val answer = repository(scope).getHistory()

    m Then "its status is $expected"
    assertEquals(expected, answer.history().redeemed.single().status)
  }

  @Test
  fun `A redeem not approved says whether its units came back`() = coScenario { scope ->
    m Given "two rejected redeems, one with its units returned"
    api.answer = HistoryJson(
      redeemed = listOf(
        redeem(status = "not_approved", unitsReturned = true),
        redeem(status = "not_approved", unitsReturned = false),
      )
    )

    m When "the history is asked"
    val redeemed = repository(scope).getHistory().history().redeemed

    m Then "each says it"
    assertEquals(listOf(true, false), redeemed.map { it.unitsReturned })
  }

  @Test
  fun `Missing title, game and time are kept as unknown, not invented`() = coScenario { scope ->
    m Given "a mission reward with no title, no game name and a time that is not one"
    api.answer = HistoryJson(
      earned = listOf(
        EarnedJson(
          title = null,
          packageName = "com.x",
          appName = null,
          units = 10,
          at = "yesterday",
          kind = "mission",
        ),
        EarnedJson(title = "T", packageName = null, appName = null, units = 5, at = null),
      )
    )

    m When "the history is asked"
    val earned = repository(scope).getHistory().history().earned

    m Then "the unknown parts are null and a row without a kind is a mission"
    assertEquals(
      listOf(
        PaEEarned(null, null, "com.x", 10, null, PaEEarnedKind.MISSION),
        PaEEarned("T", null, null, 5, null, PaEEarnedKind.MISSION),
      ),
      earned
    )
  }

  @Test
  fun `A row without units is left out, and missing lists are empty`() = coScenario { scope ->
    m Given "one reward without units and no redeemed list at all"
    api.answer = HistoryJson(
      earned = listOf(
        EarnedJson(title = "T", packageName = null, appName = null, units = null, at = null),
      ),
      redeemed = null,
    )

    m When "the history is asked"
    val history = repository(scope).getHistory().history()

    m Then "both lists are empty and nothing more is said to exist"
    assertEquals(PaEHistory(emptyList(), emptyList(), false, false), history)
  }

  @Test
  fun `The body is read with the backend's field names`() = coScenario {
    m Given "the backend's JSON body"
    val json = """{"earned":[{"title":"Reach level 10","package":"com.x","app_name":"X",""" +
      """"units":100,"at":"2026-12-18T15:21:00Z","kind":"mission"}],""" +
      """"redeemed":[{"reward":"ROBLOX_ROBUX","units":500,"at":"2026-12-12T10:05:00Z",""" +
      """"status":"not_approved","units_returned":true}],""" +
      """"earned_has_more":true,"redeemed_has_more":false}"""

    m When "it is read as the history body"
    val body = Gson().fromJson(json, HistoryJson::class.java)

    m Then "every field is read"
    assertEquals(
      HistoryJson(
        earned = listOf(
          EarnedJson("Reach level 10", "com.x", "X", 100, "2026-12-18T15:21:00Z", "mission")
        ),
        redeemed = listOf(
          RedeemedJson("ROBLOX_ROBUX", 500, "2026-12-12T10:05:00Z", "not_approved", true)
        ),
        earnedHasMore = true,
        redeemedHasMore = false,
      ),
      body
    )
  }

  @ParameterizedTest(name = "{0}")
  @MethodSource("notAvailable")
  fun `A route missing or refused at the edge is not available`(name: String, error: Throwable) =
    coScenario { scope ->
      m Given "the history call fails with $name"
      api.error = error

      m When "the history is asked"
      val answer = repository(scope).getHistory()

      m Then "History is not available"
      assertEquals(PaEHistoryAnswer.NotAvailable, answer)
    }

  @ParameterizedTest(name = "{0}")
  @MethodSource("failures")
  fun `Any other failure is a failure, not a crash`(name: String, error: Throwable) =
    coScenario { scope ->
      m Given "the history call fails with $name"
      api.error = error

      m When "the history is asked"
      val answer = repository(scope).getHistory()

      m Then "it failed"
      assertEquals(PaEHistoryAnswer.Failed, answer)
    }

  @Test
  fun `A cancelled request stays cancelled`() = coScenario { scope ->
    m Given "the history call is cancelled"
    api.error = CancellationException("left the screen")

    m When "the history is asked"
    m Then "the cancellation goes on"
    assertThrows<CancellationException> { repository(scope).getHistory() }
  }

  @Test
  fun `Nothing is kept between calls`() = coScenario { scope ->
    m Given "a repository that answered once"
    api.answer = HistoryJson()
    val repository = repository(scope)
    repository.getHistory()

    m When "the history is asked again"
    repository.getHistory()

    m Then "the backend is asked again"
    assertEquals(2, api.calls)
  }

  @Test
  fun `The app asks for its page size, so the screen's note says the same number`() =
    coScenario { scope ->
      m Given "a backend that answers"
      api.answer = HistoryJson()

      m When "the history is asked"
      repository(scope).getHistory()

      m Then "it asks for the latest 50 of each"
      assertEquals(PAE_HISTORY_LIMIT, api.limit)
      assertEquals(50, api.limit)
    }

  @Test
  fun `A kind this app does not know reads as a mission`() = coScenario { scope ->
    m Given "a reward of a new kind"
    api.answer = HistoryJson(
      earned = listOf(EarnedJson("T", "com.x", "X", 10, null, kind = "referral")),
    )

    m When "the history is asked"
    val earned = repository(scope).getHistory().history().earned.single()

    m Then "it is shown as a mission"
    assertEquals(PaEEarnedKind.MISSION, earned.kind)
  }

  private fun PaEHistoryAnswer.history(): PaEHistory {
    assertTrue(this is PaEHistoryAnswer.Loaded, "Expected the history, got $this")
    return (this as PaEHistoryAnswer.Loaded).history
  }

  private fun repository(scope: TestScope) = DefaultPaEHistoryRepository(
    api = api,
    dispatcher = StandardTestDispatcher(scope.testScheduler),
  )

  companion object {
    private fun redeem(status: String?, unitsReturned: Boolean? = false) = RedeemedJson(
      reward = "ROBLOX_ROBUX",
      units = 500,
      at = "2026-12-12T10:05:00Z",
      status = status,
      unitsReturned = unitsReturned,
    )

    private fun httpError(code: Int, body: String) = HttpException(
      Response.error<Any>(code, body.toResponseBody("application/json".toMediaType()))
    )

    @JvmStatic
    fun statuses() = listOf(
      arrayOf<Any?>("requested", PaERedeemStatus.REQUESTED),
      arrayOf<Any?>("sent", PaERedeemStatus.SENT),
      arrayOf<Any?>("being_checked", PaERedeemStatus.BEING_CHECKED),
      arrayOf<Any?>("not_approved", PaERedeemStatus.NOT_APPROVED),
      arrayOf<Any?>("refunded", PaERedeemStatus.BEING_CHECKED),
      arrayOf<Any?>(null, PaERedeemStatus.BEING_CHECKED),
    )

    @JvmStatic
    fun notAvailable() = listOf(
      arrayOf("a 404 (the route is not there)", httpError(404, """{"detail":"Not Found"}""")),
      arrayOf("a 500", httpError(500, """{"detail":"Internal error"}""")),
      arrayOf("a 502 page", httpError(502, "<html>Bad gateway</html>")),
      arrayOf("a 403 from the edge (API Shield)", httpError(403, "<html>Forbidden</html>")),
    )

    @JvmStatic
    fun failures() = listOf(
      arrayOf("a network failure", IOException("offline")),
      arrayOf("an expired sign-in", httpError(401, """{"detail":"Not authenticated"}""")),
      arrayOf("a bad request", httpError(422, """{"detail":"limit"}""")),
      arrayOf("a malformed body", JsonSyntaxException("Expected BEGIN_OBJECT")),
    )
  }
}
