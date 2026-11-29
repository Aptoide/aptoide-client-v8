package com.aptoide.android.aptoidegames.play_and_earn.presentation.sessions

import cm.aptoide.pt.aptoide_network.play_and_earn.PaEIntegrityToken
import cm.aptoide.pt.campaigns.data.PaEMissionsRepository
import cm.aptoide.pt.campaigns.domain.PaEMission
import cm.aptoide.pt.campaigns.domain.PaEMissions
import cm.aptoide.pt.play_and_earn.sessions.data.PaESessionsRepository
import cm.aptoide.pt.play_and_earn.sessions.domain.SessionEndInfo
import cm.aptoide.pt.play_and_earn.sessions.domain.SessionInfo
import cm.aptoide.pt.play_and_earn.sessions.domain.SessionStartInfo
import cm.aptoide.pt.test.gherkin.coScenario
import com.aptoide.android.aptoidegames.analytics.AnalyticsSender
import com.aptoide.android.aptoidegames.analytics.GenericAnalytics
import com.aptoide.android.aptoidegames.play_and_earn.data.InMemoryPreferencesDataStore
import com.aptoide.android.aptoidegames.play_and_earn.data.PaEIntegrityDays
import com.aptoide.android.aptoidegames.play_and_earn.data.PaEPreferencesRepository
import com.aptoide.android.aptoidegames.play_and_earn.domain.integrity.IntegrityGateway
import com.aptoide.android.aptoidegames.play_and_earn.domain.integrity.IntegrityTokenProvider
import com.aptoide.android.aptoidegames.play_and_earn.domain.integrity.PaEIntegrityTokens
import com.aptoide.android.aptoidegames.play_and_earn.domain.integrity.PaESessionIntegrity
import com.aptoide.android.aptoidegames.play_and_earn.domain.integrity.PlayIntegrityTokens
import com.aptoide.android.aptoidegames.play_and_earn.domain.integrity.sessionRequestHash
import com.aptoide.android.aptoidegames.play_and_earn.domain.risk.PaEDeviceReport
import com.aptoide.android.aptoidegames.play_and_earn.domain.sessions.PaESessionRefusals
import com.aptoide.android.aptoidegames.play_and_earn.domain.sessions.PaESessionStartResult
import com.aptoide.android.aptoidegames.play_and_earn.presentation.analytics.PaEAnalytics
import com.aptoide.android.aptoidegames.play_and_earn.presentation.missions.PaEMissionManager
import com.aptoide.android.aptoidegames.play_and_earn.presentation.missions.PlayTimeMissionChecker
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.currentTime
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Test
import java.io.IOException
import java.util.concurrent.TimeUnit

// AND-961: the account's first session of the day carries a Play Integrity token, until one that
// carried it is accepted; nothing about it ever keeps a session from starting.
@OptIn(ExperimentalCoroutinesApi::class)
internal class PaESessionManagerIntegrityTest {

  private class FakeSessionsRepository : PaESessionsRepository {
    var startFailure: Throwable? = null
    val starts = mutableListOf<Pair<String, PaEIntegrityToken?>>() // game, integrity

    override suspend fun startSession(
      packageName: String,
      integrity: PaEIntegrityToken?,
    ): Result<SessionStartInfo> {
      starts += packageName to integrity
      return startFailure?.let { Result.failure(it) }
        ?: Result.success(SessionStartInfo(sessionId = "session-${starts.size}", ttl = 180))
    }

    override suspend fun heartbeatSession(
      sessionId: String,
      packageName: String,
      sequence: Int,
      seconds: Int
    ) = Result.failure<SessionInfo>(UnsupportedOperationException())

    override suspend fun endSession(sessionId: String, packageName: String) =
      Result.failure<SessionEndInfo>(UnsupportedOperationException())
  }

  private class FakeMissionsRepository : PaEMissionsRepository {
    override suspend fun getCampaignMissions(packageName: String, forceRefresh: Boolean) =
      Result.success(PaEMissions(checkpoints = emptyList(), missions = emptyList()))

    override suspend fun getEventMissions() = Result.success(emptyList<PaEMission>())

    override fun observeCampaignMissions(packageName: String): Flow<Result<PaEMissions>> =
      emptyFlow()

    override suspend fun getCachedMissions(packageName: String): PaEMissions? = null

    override suspend fun markMissionAsCompleted(packageName: String, missionTitle: String) = Unit
  }

  /** Google, faked: a token per request, or none while [answers] is false. */
  private class FakeTokens : PaEIntegrityTokens {
    val asked = mutableListOf<String>()
    var answers = true

    override suspend fun tokenFor(requestHash: String): PaEIntegrityToken? {
      asked += requestHash
      return if (answers) PaEIntegrityToken("token-${asked.size}", APP) else null
    }
  }

  private val sessions = FakeSessionsRepository()
  private val missions = FakeMissionsRepository()
  private val tokens = FakeTokens()
  private var wallet: String? = WALLET

  // Noon, UTC.
  private var wallClock = TimeUnit.DAYS.toMillis(20_000) + TimeUnit.HOURS.toMillis(12)
  private var elapsed = 1_000_000L
  private val days = PaEIntegrityDays(InMemoryPreferencesDataStore(), nowMillis = { wallClock })

  private fun manager(
    integrityTokens: PaEIntegrityTokens = tokens,
    deviceReport: PaEDeviceReport = PaEDeviceReport.None,
  ) = PaESessionManager(
    paESessionsRepository = sessions,
    paeMissionsRepository = missions,
    paeMissionManager = PaEMissionManager(PlayTimeMissionChecker(), missions),
    paEPreferencesRepository = PaEPreferencesRepository(InMemoryPreferencesDataStore()),
    paEAnalytics = PaEAnalytics(GenericAnalytics(object : AnalyticsSender {})),
    paESessionRefusals = PaESessionRefusals(),
    deviceReport = deviceReport,
    sessionIntegrity = PaESessionIntegrity(
      walletAddress = { wallet },
      tokens = integrityTokens,
      days = days,
      elapsedMillis = { elapsed },
    ),
  )

  @Test
  fun `The first session of the day carries a token for its own hash`() = coScenario {
    m Given "a signed-in account with no session today"
    val manager = manager()

    m When "a game's session starts"
    val result = manager.createSession(GAME)

    m Then "Google was asked with the session hash, and the start carried the token"
    assertEquals(PaESessionStartResult.Started, result)
    assertEquals(listOf(sessionRequestHash(WALLET, GAME)), tokens.asked)
    assertEquals(listOf(GAME to PaEIntegrityToken("token-1", APP)), sessions.starts)
  }

  @Test
  fun `The next session the same day carries none and asks Google nothing`() = coScenario {
    m Given "today's first session started with a token"
    val manager = manager()
    manager.createSession(GAME)

    m When "another game's session starts later the same day"
    wallClock += TimeUnit.HOURS.toMillis(11)
    manager.createSession(OTHER_GAME)

    m Then "Google was asked once, and the second start carried no token"
    assertEquals(1, tokens.asked.size)
    assertEquals(OTHER_GAME to null, sessions.starts.last())
  }

  @Test
  fun `A new day in UTC asks again`() = coScenario {
    m Given "a session started with a token before midnight UTC"
    wallClock = TimeUnit.DAYS.toMillis(20_001) - 1
    val manager = manager()
    manager.createSession(GAME)

    m When "the next session starts just after midnight UTC"
    wallClock += 1
    manager.createSession(OTHER_GAME)

    m Then "it carries a new token"
    assertEquals(2, tokens.asked.size)
    assertEquals(OTHER_GAME to PaEIntegrityToken("token-2", APP), sessions.starts.last())
  }

  @Test
  fun `Another account the same day asks again`() = coScenario {
    m Given "a session started with a token for one account"
    val manager = manager()
    manager.createSession(GAME)

    m When "the user signs in with another wallet and a session starts"
    wallet = "0x2222222222222222222222222222222222222222"
    manager.createSession(OTHER_GAME)

    m Then "a token was asked for the new account's hash and carried"
    assertEquals(sessionRequestHash(wallet!!, OTHER_GAME), tokens.asked.last())
    assertEquals(OTHER_GAME to PaEIntegrityToken("token-2", APP), sessions.starts.last())
  }

  @Test
  fun `No token from Google is not asked again until the back-off ends`() = coScenario {
    m Given "Google giving no token to the first start"
    tokens.answers = false
    val manager = manager()
    manager.createSession(GAME)

    m When "Google answers again; a start comes just before the back-off ends, one at its end"
    tokens.answers = true
    elapsed += PaESessionIntegrity.RETRY_AFTER_MILLIS - 1
    manager.createSession(OTHER_GAME)
    elapsed += 1
    manager.createSession(THIRD_GAME)

    m Then "the first two starts went without a token, the third with one"
    assertEquals(
      listOf(GAME to null, OTHER_GAME to null, THIRD_GAME to PaEIntegrityToken("token-2", APP)),
      sessions.starts
    )
    assertEquals(2, tokens.asked.size)
  }

  @Test
  fun `A start that carried a token but failed does not count for the day`() = coScenario {
    m Given "a start with a token that the backend did not accept"
    val manager = manager()
    sessions.startFailure = IOException("offline")
    manager.createSession(GAME)

    m When "the next poll starts the session again"
    sessions.startFailure = null
    manager.createSession(GAME)

    m Then "that start asks for a new token and carries it, never the first one again"
    assertEquals(2, tokens.asked.size)
    assertEquals(
      listOf(GAME to PaEIntegrityToken("token-1", APP), GAME to PaEIntegrityToken("token-2", APP)),
      sessions.starts
    )
    assertNotEquals(sessions.starts[0].second, sessions.starts[1].second)
  }

  @Test
  fun `A token request that hangs delays the start by 10 seconds at most`() =
    coScenario { scope ->
      m Given "Google never answering, and a device report that takes 3 seconds"
      val hanging = object : IntegrityGateway {
        override suspend fun prepare(cloudProjectNumber: Long) =
          IntegrityTokenProvider { CompletableDeferred<String>().await() }
      }
      val manager = manager(
        integrityTokens = PlayIntegrityTokens(
          cloudProjectNumber = 1L,
          isPlayServicesAvailable = { true },
          gateway = hanging,
          appPackage = APP,
        ),
        deviceReport = { delay(3_000) },
      )
      val startedAt = scope.currentTime

      m When "a session starts"
      val result = manager.createSession(GAME)

      m Then "it started without a token after 10 seconds: the two waits did not add up"
      assertEquals(PaESessionStartResult.Started, result)
      assertEquals(listOf(GAME to null), sessions.starts)
      assertEquals(10_000L, scope.currentTime - startedAt)
    }

  @Test
  fun `Signed out nothing is asked of Google`() = coScenario {
    m Given "no account signed in"
    wallet = null
    val manager = manager()

    m When "a session starts"
    manager.createSession(GAME)

    m Then "Google was not asked and the start carried no token"
    assertEquals(emptyList<String>(), tokens.asked)
    assertEquals(listOf(GAME to null), sessions.starts)
  }

  private companion object {
    const val GAME = "com.example.game"
    const val OTHER_GAME = "com.example.other"
    const val THIRD_GAME = "com.example.third"
    const val WALLET = "0xAbCdEf0123456789abcdef0123456789ABCDEF01"
    const val APP = "cm.aptoide.pt.dev"
  }
}
