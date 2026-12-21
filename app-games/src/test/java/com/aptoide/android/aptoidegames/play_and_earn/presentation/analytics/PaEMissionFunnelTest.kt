package com.aptoide.android.aptoidegames.play_and_earn.presentation.analytics

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import cm.aptoide.pt.campaigns.domain.PaEMission
import cm.aptoide.pt.campaigns.domain.PaEMissionProgress
import cm.aptoide.pt.campaigns.domain.PaEMissionProgressType
import cm.aptoide.pt.campaigns.domain.PaEMissionStatus
import cm.aptoide.pt.campaigns.domain.PaEMissionType
import cm.aptoide.pt.campaigns.domain.PaEMissions
import cm.aptoide.pt.campaigns.domain.PaETracking
import cm.aptoide.pt.test.gherkin.coScenario
import com.google.gson.JsonObject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File

// AND-1023: the mission funnel tells each step once per account, game and mission.
@ExperimentalCoroutinesApi
internal class PaEMissionFunnelTest {

  @TempDir
  lateinit var tempDir: File

  private val recorder = RecordingPaEAnalytics()
  private var wallet: String? = "0xA"
  private val marks = InMemoryFunnelMarks()
  private val funnel = PaEMissionFunnel(marks, owner = { wallet }, analytics = recorder.analytics)

  private fun mission(
    title: String = "Play 10 minutes",
    current: Int? = 0,
    target: Int = 100,
    status: PaEMissionStatus? = PaEMissionStatus.IN_PROGRESS,
    units: Int = 50,
    type: PaEMissionType = PaEMissionType.PLAY_TIME,
  ) = PaEMission(
    title = title, description = null, icon = null, type = type, arguments = JsonObject(),
    units = units,
    progress = PaEMissionProgress(current, target, PaEMissionProgressType.SECONDS, status),
  )

  private fun missions(vararg missions: PaEMission, tracking: PaETracking = PaETracking.APTOIDE) =
    PaEMissions(checkpoints = emptyList(), missions = missions.toList(), tracking = tracking)

  private fun at(percent: Int, title: String = "Play 10 minutes", units: Int = 50) = mission(
    title = title,
    current = percent,
    status = if (percent >= 100) PaEMissionStatus.COMPLETED else PaEMissionStatus.IN_PROGRESS,
    units = units,
  )

  private fun first() = recorder.named("pae_session_start").map { it?.get("first") }

  @Test
  fun `The first session of a game is told first once per account`() = coScenario {
    m Given "an account that never played the game"

    m When "it starts two sessions, then another account starts one"
    funnel.sessionStarted("com.game", missions(at(0)))
    funnel.sessionStarted("com.game", missions(at(0)))
    wallet = "0xB"
    funnel.sessionStarted("com.game", missions(at(0)))

    m Then "the first of each account is the first"
    assertEquals(listOf("yes", "no", "yes"), first())
    assertEquals("aptoide", recorder.named("pae_session_start").first()?.get("tracking"))
  }

  @Test
  fun `A game played before this version is not a first session`() = coScenario {
    m Given "missions that already moved, from sessions this app did not keep"

    m When "the first session this app sees starts"
    funnel.sessionStarted("com.game", missions(at(30)))

    m Then "it is not the first"
    assertEquals(listOf("no"), first())
  }

  @Test
  fun `Each milestone is told once, from the second sight of a mission`() = coScenario {
    m Given "a mission first seen at 10%"
    funnel.missionsSynced("com.game", missions(at(10)))

    m When "it is synced at 55%, again at 60%, then at 80%"
    funnel.missionsSynced("com.game", missions(at(55)))
    funnel.missionsSynced("com.game", missions(at(60)))
    funnel.missionsSynced("com.game", missions(at(80)))

    m Then "25 and 50 are told once, then 75; the first sight told nothing"
    assertEquals(
      listOf(25, 50, 75),
      recorder.named("pae_mission_progress").map { it?.get("milestone") },
    )
    val progress = recorder.named("pae_mission_progress").first()
    assertEquals("com.game", progress?.get("package_name"))
    assertEquals("play_time", progress?.get("mission_type"))
    assertEquals("aptoide", progress?.get("tracking"))
  }

  @Test
  fun `A mission finished before this version is never told`() = coScenario {
    m Given "a mission the first sync already shows completed"

    m When "it is synced twice"
    funnel.missionsSynced("com.game", missions(at(100)))
    funnel.missionsSynced("com.game", missions(at(100)))

    m Then "nothing is told"
    assertEquals(emptyList<Pair<String, Map<String, Any?>?>>(), recorder.logged)
  }

  @Test
  fun `A mission confirmed while no session ran is told on the next sync, once`() = coScenario {
    m Given "a mission seen in progress"
    funnel.missionsSynced("com.game", missions(at(80), tracking = PaETracking.MMP))

    m When "later syncs show it completed"
    funnel.missionsSynced("com.game", missions(at(100), tracking = PaETracking.MMP))
    funnel.missionsSynced("com.game", missions(at(100), tracking = PaETracking.MMP))

    m Then "completed and credited are told once, from the sync, with the mission's units"
    val expected = mapOf(
      "package_name" to "com.game",
      "mission_id" to paeMissionId("Play 10 minutes"),
      "mission_type" to "play_time",
      "units" to 50,
      "tracking" to "mmp",
      "source" to "sync",
    )
    assertEquals(listOf(expected), recorder.named("pae_mission_completed"))
    assertEquals(listOf(expected), recorder.named("pae_reward_credited"))
  }

  @Test
  fun `A mission confirmed in a session is not told again by a sync`() = coScenario {
    m Given "a mission seen in progress"
    funnel.missionsSynced("com.game", missions(at(40)))

    m When "a heartbeat confirms it with the units earned, twice, then a sync shows it completed"
    funnel.missionConfirmed("com.game", at(100), earnedUnits = 45, PaETracking.APTOIDE)
    funnel.missionConfirmed("com.game", at(100), earnedUnits = 45, PaETracking.APTOIDE)
    funnel.missionsSynced("com.game", missions(at(100)))

    m Then "it is told once, from the session, with the units earned"
    val completed = recorder.named("pae_mission_completed")
    assertEquals(1, completed.size)
    assertEquals("session", completed.single()?.get("source"))
    assertEquals(45, completed.single()?.get("units"))
    assertEquals(1, recorder.named("pae_reward_credited").size)
  }

  @Test
  fun `A mission completed by a sync is not told again by a session`() = coScenario {
    m Given "a mission a sync showed completed after seeing it in progress"
    funnel.missionsSynced("com.game", missions(at(40)))
    funnel.missionsSynced("com.game", missions(at(100)))

    m When "a heartbeat replays its confirmation"
    funnel.missionConfirmed("com.game", at(100), earnedUnits = 50, PaETracking.APTOIDE)

    m Then "it was told once"
    assertEquals(1, recorder.named("pae_mission_completed").size)
    assertEquals(1, recorder.named("pae_reward_credited").size)
  }

  @Test
  fun `A mission with no units is completed but not credited`() = coScenario {
    m Given "a mission worth nothing"

    m When "a heartbeat confirms it"
    funnel.missionConfirmed("com.game", at(100, units = 0), earnedUnits = 0, null)

    m Then "completed is told, credited is not, and the tracking is unknown"
    assertEquals("unknown", recorder.named("pae_mission_completed").single()?.get("tracking"))
    assertEquals(emptyList<Map<String, Any?>?>(), recorder.named("pae_reward_credited"))
  }

  @Test
  fun `The same mission of another account or game is told on its own`() = coScenario {
    m Given "a mission confirmed for an account"
    funnel.missionConfirmed("com.game", at(100), earnedUnits = 50, null)

    m When "another game, then another account, confirm a mission of the same title"
    funnel.missionConfirmed("com.other", at(100), earnedUnits = 50, null)
    wallet = "0xB"
    funnel.missionConfirmed("com.game", at(100), earnedUnits = 50, null)

    m Then "each is told"
    assertEquals(3, recorder.named("pae_mission_completed").size)
  }

  @Test
  fun `No parameter carries the mission's title or the wallet`() = coScenario {
    m Given "a mission whose title is the backend's text"
    val title = "Reach level 5 in Dice Roll"
    funnel.sessionStarted("com.game", missions(at(0, title = title)))
    funnel.missionsSynced("com.game", missions(at(10, title = title)))
    funnel.missionsSynced("com.game", missions(at(30, title = title)))

    m When "it is confirmed"
    funnel.missionConfirmed("com.game", at(100, title = title), earnedUnits = 50, null)

    m Then "no value is the title or the wallet; the id is 12 hex digits"
    val values = recorder.logged.flatMap { it.second.orEmpty().values }.map { it.toString() }
    assertFalse(values.any { it.contains(title) || it.contains("0xA") })
    assertTrue(paeMissionId(title).matches(Regex("[0-9a-f]{12}")))
    assertEquals(paeMissionId(title), paeMissionId(title))
  }

  @Test
  fun `A mission a sync first saw completed is still told when a session confirms it`() =
    coScenario {
      m Given "a sync that lands after the backend completed the mission, before the heartbeat"
      funnel.missionsSynced("com.game", missions(at(100)))

      m When "the session's heartbeat confirms it"
      funnel.missionConfirmed("com.game", at(100), earnedUnits = 50, PaETracking.APTOIDE)

      m Then "it is told, from the session"
      assertEquals("session", recorder.named("pae_mission_completed").single()?.get("source"))
      assertEquals(1, recorder.named("pae_reward_credited").size)
    }

  @Test
  fun `A mission listed with no progress yet is told when a later sync shows it completed`() =
    coScenario {
      m Given "an MMP mission listed with no progress, after the install"
      val untouched = mission(current = null, status = null, type = PaEMissionType.EVENT)
      funnel.missionsSynced("com.game", missions(untouched, tracking = PaETracking.MMP))

      m When "the MMP confirms it while no session runs, and the next sync shows it"
      val done = mission(current = 1, target = 1, status = PaEMissionStatus.COMPLETED,
        type = PaEMissionType.EVENT)
      funnel.missionsSynced("com.game", missions(done, tracking = PaETracking.MMP))

      m Then "it is told from the sync"
      val completed = recorder.named("pae_mission_completed").single()
      assertEquals("sync", completed?.get("source"))
      assertEquals("event", completed?.get("mission_type"))
      assertEquals("mmp", completed?.get("tracking"))
    }

  @Test
  fun `A repeating mission is followed again once it starts over`() = coScenario {
    m Given "a mission told completed"
    funnel.missionsSynced("com.game", missions(at(10)))
    funnel.missionsSynced("com.game", missions(at(100)))

    m When "it starts over, then passes 50% and completes again"
    funnel.missionsSynced("com.game", missions(at(5)))
    funnel.missionsSynced("com.game", missions(at(60)))
    funnel.missionsSynced("com.game", missions(at(100)))

    m Then "its milestones and its completion are told again"
    assertEquals(
      listOf(25, 50, 75, 25, 50, 75),
      recorder.named("pae_mission_progress").map { it?.get("milestone") },
    )
    assertEquals(2, recorder.named("pae_mission_completed").size)
  }

  @Test
  fun `The marks keep no wallet address`() = coScenario {
    m Given "an account that played"

    m When "a session starts and a mission is synced"
    funnel.sessionStarted("com.game", missions(at(0)))
    funnel.missionsSynced("com.game", missions(at(10)))

    m Then "no mark holds the address, only its hash"
    assertTrue(marks.marks.isNotEmpty())
    assertFalse(marks.marks.keys.any { it.contains("0xA") })
    assertTrue(marks.marks.keys.all { it.contains(paeShortHash("0xA")) })
  }

  @Test
  fun `A backend's units out of range are bounded`() = coScenario {
    m Given "a heartbeat with an absurd amount"

    m When "it confirms a mission"
    funnel.missionConfirmed("com.game", at(100), earnedUnits = Int.MAX_VALUE, null)

    m Then "the units sent are bounded"
    assertEquals(1_000_000, recorder.named("pae_reward_credited").single()?.get("units"))
  }

  @Test
  fun `What was told outlives the app, in the preferences`() = coScenario { scope ->
    m Given "the funnel told a first session and a completion, kept in the preferences"
    val dataStore = dataStore(scope)
    PaEMissionFunnel(PaEFunnelMarksStore(dataStore), { "0xA" }, recorder.analytics).apply {
      sessionStarted("com.game", missions(at(0)))
      missionConfirmed("com.game", at(100), earnedUnits = 50, null)
    }

    m When "the app starts again, and the same happens"
    PaEMissionFunnel(PaEFunnelMarksStore(dataStore), { "0xA" }, recorder.analytics).apply {
      sessionStarted("com.game", missions(at(0)))
      missionConfirmed("com.game", at(100), earnedUnits = 50, null)
    }

    m Then "neither is told again"
    assertEquals(listOf("yes", "no"), first())
    assertEquals(1, recorder.named("pae_mission_completed").size)
  }

  @Test
  fun `A failing store does not fail the session`() = coScenario {
    m Given "marks that cannot be written"
    val broken = object : PaEFunnelMarks {
      override suspend fun <R> update(change: (MutableMap<String, Int>) -> R): R =
        error("disk full")
    }
    val funnel = PaEMissionFunnel(broken, owner = { "0xA" }, analytics = recorder.analytics)

    m When "a session starts and a mission is confirmed"
    funnel.sessionStarted("com.game", missions(at(0)))
    funnel.missionConfirmed("com.game", at(100), earnedUnits = 50, null)

    m Then "nothing is told, and nothing is thrown"
    assertEquals(emptyList<Pair<String, Map<String, Any?>?>>(), recorder.logged)
  }

  private fun dataStore(scope: TestScope): DataStore<Preferences> =
    PreferenceDataStoreFactory.create(
      scope = CoroutineScope(scope.backgroundScope.coroutineContext),
      produceFile = { File(tempDir, "pae.preferences_pb") },
    )
}
