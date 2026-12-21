package cm.aptoide.pt.campaigns.data

import cm.aptoide.pt.campaigns.data.database.PaeMissionDao
import cm.aptoide.pt.campaigns.data.database.model.toDomain
import cm.aptoide.pt.campaigns.data.database.model.toEntity
import cm.aptoide.pt.campaigns.data.model.PaEAttributionJson
import cm.aptoide.pt.campaigns.data.model.PaEMissionJson
import cm.aptoide.pt.campaigns.data.model.PaEMissionProgressJson
import cm.aptoide.pt.campaigns.data.model.PaEMissionProgressTypeJson
import cm.aptoide.pt.campaigns.data.model.PaEMissionStatusJson
import cm.aptoide.pt.campaigns.data.model.PaEMissionTypeJson
import cm.aptoide.pt.campaigns.data.model.PaEMissionsJson
import cm.aptoide.pt.campaigns.domain.PaEAttribution
import cm.aptoide.pt.campaigns.domain.PaEAttributionStatus
import cm.aptoide.pt.campaigns.domain.PaEMission
import cm.aptoide.pt.campaigns.domain.PaEMissionProgress
import cm.aptoide.pt.campaigns.domain.PaEMissionProgressType
import cm.aptoide.pt.campaigns.domain.PaEMissionStatus
import cm.aptoide.pt.campaigns.domain.PaEMissionType
import cm.aptoide.pt.campaigns.domain.PaEMissions
import cm.aptoide.pt.campaigns.domain.PaEMmpPlatform
import cm.aptoide.pt.campaigns.domain.PaETracking
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.time.Instant
import java.time.DateTimeException
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
internal class DefaultPaEMissionsRepository @Inject constructor(
  private val paeCampaignsApi: PaECampaignsApi,
  private val paeMissionDao: PaeMissionDao,
  private val dispatcher: CoroutineDispatcher,
  private val fetches: PaEMissionsFetches = PaEMissionsFetches(),
) : PaEMissionsRepository {

  // AND-901/AND-920: the Room cache keeps only the missions, so the tracking of the last fetch
  // lives here and a cached read still carries the backend's answer within the process. After a
  // process death it is null again and derived from the missions.
  private val trackings = ConcurrentHashMap<String, PaETracking>()

  override suspend fun getCampaignMissions(
    packageName: String,
    forceRefresh: Boolean
  ): Result<PaEMissions> =
    withContext(dispatcher) {
      try {
        if (!forceRefresh) {
          getCachedMissions(packageName)?.let { return@withContext Result.success(it) }
        }

        val missions = fetchMissions(packageName)
        Result.success(missions)
      } catch (e: Throwable) {
        e.printStackTrace()
        Result.failure(e)
      }
    }

  override fun observeCampaignMissions(packageName: String): Flow<Result<PaEMissions>> = flow {
    try {
      val missions = fetchMissions(packageName)
      emit(Result.success(missions))
    } catch (e: Throwable) {
      e.printStackTrace()
      // Fall back to cache only when the network request fails
      val cached = getCachedMissions(packageName)
      if (cached != null) {
        emit(Result.success(cached))
      } else {
        emit(Result.failure(e))
      }
    }
  }.flowOn(dispatcher)

  override suspend fun getCachedMissions(packageName: String): PaEMissions? = try {
    val cachedMissions = paeMissionDao.getAppMissions(packageName)
    if (cachedMissions.isEmpty()) {
      null
    } else {
      val missions = cachedMissions.map { it.toDomain() }
      val checkpoints = missions.filter { it.type == PaEMissionType.CHECKPOINT }
      val regularMissions = missions.filter { it.type != PaEMissionType.CHECKPOINT }
      PaEMissions(
        checkpoints = checkpoints,
        missions = regularMissions,
        tracking = trackings[packageName],
        fromCache = true,
      )
    }
  } catch (e: Throwable) {
    e.printStackTrace()
    null
  }

  override suspend fun getEventMissions(): Result<List<PaEMission>> =
    withContext(dispatcher) {
      try {
        val events = paeCampaignsApi.getMissions(missionType = "EVENT").event.orEmpty()
        Result.success(events.map(PaEMissionJson::toDomainModel))
      } catch (e: Throwable) {
        e.printStackTrace()
        Result.failure(e)
      }
    }

  override suspend fun markMissionAsCompleted(packageName: String, missionTitle: String) {
    withContext(dispatcher) {
      try {
        paeMissionDao.updateMissionStatus(
          packageName = packageName,
          missionTitle = missionTitle,
          status = PaEMissionStatus.COMPLETED
        )
      } catch (e: Throwable) {
        e.printStackTrace()
      }
    }
  }

  private suspend fun fetchMissions(packageName: String): PaEMissions {
    val missions = paeCampaignsApi.getCampaignMissions(packageName).toDomainModel()

    val allMissions = missions.checkpoints + missions.missions
    val entities = allMissions.map { it.toEntity(packageName) }
    paeMissionDao.replaceAppMissions(packageName, entities)
    missions.tracking?.let { trackings[packageName] = it } ?: trackings.remove(packageName)
    fetches.fetched(packageName, missions)

    return missions
  }
}

private fun PaEMissionsJson.toDomainModel() = PaEMissions(
  checkpoints = checkpoints.map(PaEMissionJson::toDomainModel),
  missions = missions.map(PaEMissionJson::toDomainModel),
  campaignId = campaignId?.toString(),
  campaignName = campaignName?.trim()?.takeIf { it.isNotEmpty() },
  mmpClickUrl = mmpClickUrl?.takeIf { it.isNotBlank() },
  attribution = attribution?.toDomainModel(),
  tracking = tracking?.let { value ->
    // An unknown tracking (a newer backend) maps to none: the mission types decide.
    PaETracking.fromApi(value)
      .also { if (it == null) Timber.w("Unknown P&E campaign tracking: $value") }
  },
  mmp = mmp?.let { value ->
    // An unknown MMP (a newer backend) maps to none; the click source then falls back to AppsFlyer.
    PaEMmpPlatform.fromApi(value).also { if (it == null) Timber.w("Unknown P&E MMP: $value") }
  },
)

// An unknown status (a newer backend) maps to none: the missions keep showing.
private fun PaEAttributionJson.toDomainModel(): PaEAttribution? {
  val known = PaEAttributionStatus.fromApi(status)
  if (known == null && status != null) Timber.w("Unknown P&E attribution status: $status")
  return known?.let {
    PaEAttribution(status = it, reason = reason, confirmedAt = confirmedAt?.toEpochMillis())
  }
}

private fun String.toEpochMillis(): Long? = try {
  Instant.parse(trim()).toEpochMilli()
} catch (e: DateTimeException) {
  Timber.w("Unreadable P&E confirmed_at: $this")
  null
} catch (e: ArithmeticException) { // a valid instant too far out for epoch millis
  Timber.w("Unreadable P&E confirmed_at: $this")
  null
}

private fun PaEMissionJson.toDomainModel() = PaEMission(
  title = title,
  description = description,
  icon = icon.takeIf { !it.isNullOrBlank() },
  type = this.getType(),
  arguments = arguments,
  units = units,
  progress = progress?.toDomainModel()
)

private fun PaEMissionProgressJson.toDomainModel() = PaEMissionProgress(
  current = current,
  target = target,
  type = this.getProgressType(),
  status = this.getStatus()
)

private fun PaEMissionJson.getType() = when (type) {
  PaEMissionTypeJson.PLAY_TIME -> PaEMissionType.PLAY_TIME
  PaEMissionTypeJson.STREAK -> PaEMissionType.STREAK
  PaEMissionTypeJson.CHECKPOINT -> PaEMissionType.CHECKPOINT
  PaEMissionTypeJson.EVENT -> PaEMissionType.EVENT
}

private fun PaEMissionProgressJson.getProgressType() = when (type) {
  PaEMissionProgressTypeJson.GXP -> PaEMissionProgressType.GXP
  PaEMissionProgressTypeJson.SECONDS -> PaEMissionProgressType.SECONDS
  PaEMissionProgressTypeJson.COUNT -> PaEMissionProgressType.COUNT
}

private fun PaEMissionProgressJson.getStatus() = when (status) {
  PaEMissionStatusJson.PENDING -> PaEMissionStatus.PENDING
  PaEMissionStatusJson.IN_PROGRESS -> PaEMissionStatus.IN_PROGRESS
  PaEMissionStatusJson.COMPLETED -> PaEMissionStatus.COMPLETED
  null -> null
}
