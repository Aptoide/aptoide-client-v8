package com.aptoide.android.aptoidegames.play_and_earn.presentation.analytics

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import cm.aptoide.pt.campaigns.data.PaEMissionsFetch
import cm.aptoide.pt.campaigns.domain.PaEMission
import cm.aptoide.pt.campaigns.domain.PaEMissionStatus
import cm.aptoide.pt.campaigns.domain.PaEMissions
import cm.aptoide.pt.campaigns.domain.PaETracking
import cm.aptoide.pt.campaigns.domain.tracking
import cm.aptoide.pt.wallet.datastore.WalletCoreDataSource
import com.aptoide.android.aptoidegames.play_and_earn.di.PaEPreferencesDataStore
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import timber.log.Timber
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/*
 * AND-1023: the mission funnel's "once" rules. The first session of a game, each progress
 * milestone and each completion are told once per account, game and mission, across app
 * restarts: what was told is kept in [PaEFunnelMarks].
 *
 * "Credited" on the client: the backend credits a mission's units when it confirms the mission
 * (the `mission_completed` event of a heartbeat carries the units it earned) and pays them into
 * the balance a moment later, from a queue. The app never sees the payout itself, and a rise of
 * the balance cannot be told apart from the bonus or another game's mission. So the funnel's
 * "credited" is the backend's confirmation with units above zero. The backend's user_rewards
 * stays the count to trust; the event is there to draw the funnel.
 */

/** A mission's progress in whole percent, 100 when completed; null without any progress. */
internal fun PaEMission.progressPercent(): Int? {
  val progress = progress ?: return null
  if (progress.status == PaEMissionStatus.COMPLETED) return 100
  if (progress.target <= 0) return null
  return (progress.getNormalizedProgress() * 100).toInt().coerceIn(0, 100)
}

/** What a missions sync has to tell of one mission. */
internal data class PaEMissionNews(val milestones: List<Int>, val completed: Boolean)

/** The "once" rules, on the marks kept so far: a key per thing told, with a value. */
internal object PaEMissionFunnelRules {

  /** A mission's completion was told; any progress below it is no longer news either. */
  const val COMPLETED_TOLD = 1000

  private const val STARTED = 1

  fun sessionKey(owner: String, packageName: String) = "s|$owner|$packageName"

  fun missionKey(owner: String, packageName: String, missionId: String) =
    "m|$owner|$packageName|$missionId"

  /**
   * Whether a session start is the account's first of the game: the first one this app sees,
   * unless the game's missions show it was played before (a session from before this version).
   */
  fun sessionStarted(marks: MutableMap<String, Int>, key: String, playedBefore: Boolean): Boolean {
    if (marks.containsKey(key)) return false
    marks[key] = STARTED
    return !playedBefore
  }

  /**
   * A sync saw a mission at [percent]. The first sight of a mission tells nothing, so a mission
   * finished before this version is not told late. After that, each milestone passed since the
   * last sight, and a completion not told yet.
   */
  fun observed(
    marks: MutableMap<String, Int>,
    key: String,
    percent: Int,
  ): PaEMissionNews {
    val completed = percent >= 100
    val last = marks[key]
    if (last == null) {
      marks[key] = if (completed) COMPLETED_TOLD else percent
      return PaEMissionNews(milestones = emptyList(), completed = false)
    }
    if (last >= COMPLETED_TOLD) return PaEMissionNews(milestones = emptyList(), completed = false)
    val milestones = PAE_MILESTONES.filter { it in (last + 1)..percent }
    marks[key] = if (completed) COMPLETED_TOLD else maxOf(last, percent)
    return PaEMissionNews(milestones = milestones, completed = completed)
  }

  /** The backend confirmed a mission in a session: true the first time it is told. */
  fun confirmed(marks: MutableMap<String, Int>, key: String): Boolean {
    if ((marks[key] ?: 0) >= COMPLETED_TOLD) return false
    marks[key] = COMPLETED_TOLD
    return true
  }
}

/** Where the funnel keeps what it told: one atomic change at a time. */
interface PaEFunnelMarks {
  suspend fun <R> update(change: (MutableMap<String, Int>) -> R): R
}

/**
 * The marks, in the Play & Earn preferences. At most [MAX_MARKS] are kept, the oldest going
 * first; nothing here is sent anywhere. What cannot be read back starts again from none.
 */
@Singleton
class PaEFunnelMarksStore @Inject constructor(
  @PaEPreferencesDataStore private val dataStore: DataStore<Preferences>,
) : PaEFunnelMarks {

  private val gson = Gson()
  private val type = object : TypeToken<LinkedHashMap<String, Int>>() {}.type

  override suspend fun <R> update(change: (MutableMap<String, Int>) -> R): R {
    var result: R? = null
    dataStore.edit { preferences ->
      val marks = preferences[KEY]
        ?.let { runCatching { gson.fromJson<LinkedHashMap<String, Int>>(it, type) }.getOrNull() }
        ?: LinkedHashMap()
      result = change(marks)
      val kept = marks.entries.toList().takeLast(MAX_MARKS).associate { it.key to it.value }
      preferences[KEY] = gson.toJson(kept)
    }
    @Suppress("UNCHECKED_CAST")
    return result as R
  }

  private companion object {
    val KEY = stringPreferencesKey("pae_funnel_marks")
    const val MAX_MARKS = 1000
  }
}

/**
 * The mission funnel's steps that need memory (AND-1023): the first session, the progress
 * milestones, the completion and the credit. Each told once per account, game and mission,
 * whether the app learnt it in a session or from a later sync. Never fails its caller.
 */
@Singleton
class PaEMissionFunnel internal constructor(
  private val marks: PaEFunnelMarks,
  private val owner: suspend () -> String?,
  private val analytics: PaEAnalytics,
) {

  @Inject
  constructor(
    marks: PaEFunnelMarksStore,
    wallet: WalletCoreDataSource,
    analytics: PaEAnalytics,
  ) : this(marks = marks, owner = { wallet.getCurrentWalletAddress() }, analytics = analytics)

  // The tracking of each game whose missions were synced in this process: the install tap
  // (which has no missions at hand) reads it, `unknown` before any sync.
  private val trackings = ConcurrentHashMap<String, PaETracking>()

  fun trackingOf(packageName: String): PaETracking? = trackings[packageName]

  /** A session started: `pae_session_start`, saying whether it is the first of the game. */
  suspend fun sessionStarted(packageName: String, missions: PaEMissions?) = contained {
    val tracking = missions?.tracking()
    tracking?.let { trackings[packageName] = it }
    val playedBefore = missions?.missions.orEmpty().any { (it.progressPercent() ?: 0) > 0 }
    val key = PaEMissionFunnelRules.sessionKey(ownerKey(), packageName)
    val first = marks.update { PaEMissionFunnelRules.sessionStarted(it, key, playedBefore) }
    analytics.sendPaESessionStart(packageName, first = first, tracking = tracking)
  }

  /** The backend confirmed [mission] in a session's heartbeat, with the units it earned. */
  suspend fun missionConfirmed(
    packageName: String,
    mission: PaEMission,
    earnedUnits: Int,
    tracking: PaETracking?,
  ) = contained {
    val missionId = paeMissionId(mission.title)
    val key = PaEMissionFunnelRules.missionKey(ownerKey(), packageName, missionId)
    if (marks.update { PaEMissionFunnelRules.confirmed(it, key) }) {
      tellCompleted(
        packageName = packageName,
        mission = mission,
        missionId = missionId,
        units = earnedUnits.takeIf { it > 0 } ?: mission.units,
        tracking = tracking,
        source = PaEFunnelSource.SESSION,
      )
    }
  }

  /** A game's missions came from the backend: milestones passed, completions not told yet. */
  suspend fun missionsSynced(packageName: String, missions: PaEMissions) = contained {
    val tracking = missions.tracking()
    tracking?.let { trackings[packageName] = it }
    val owner = ownerKey()
    missions.missions.forEach { mission ->
      val percent = mission.progressPercent() ?: return@forEach
      val missionId = paeMissionId(mission.title)
      val key = PaEMissionFunnelRules.missionKey(owner, packageName, missionId)
      val news = marks.update { PaEMissionFunnelRules.observed(it, key, percent) }
      news.milestones.forEach { milestone ->
        analytics.sendPaEMissionProgress(packageName, mission.type, milestone, tracking)
      }
      if (news.completed) {
        tellCompleted(
          packageName = packageName,
          mission = mission,
          missionId = missionId,
          units = mission.units,
          tracking = tracking,
          source = PaEFunnelSource.SYNC,
        )
      }
    }
  }

  /** Reads every missions answer, for as long as the app runs. */
  suspend fun listen(fetches: Flow<PaEMissionsFetch>) =
    fetches.collect { missionsSynced(it.packageName, it.missions) }

  private fun tellCompleted(
    packageName: String,
    mission: PaEMission,
    missionId: String,
    units: Int,
    tracking: PaETracking?,
    source: PaEFunnelSource,
  ) {
    analytics.sendPaEMissionCompleted(
      packageName = packageName,
      missionId = missionId,
      missionType = mission.type,
      units = units,
      tracking = tracking,
      source = source,
    )
    if (units > 0) {
      analytics.sendPaERewardCredited(
        packageName = packageName,
        missionId = missionId,
        missionType = mission.type,
        units = units,
        tracking = tracking,
        source = source,
      )
    }
  }

  private suspend fun ownerKey(): String = owner()?.takeIf { it.isNotBlank() } ?: NO_OWNER

  private suspend fun contained(block: suspend () -> Unit) {
    try {
      block()
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Timber.w(e, "P&E mission funnel")
    }
  }

  private companion object {
    const val NO_OWNER = "none"
  }
}
