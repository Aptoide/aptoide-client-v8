package cm.aptoide.pt.campaigns.data.model

import androidx.annotation.Keep
import com.google.gson.JsonObject
import com.google.gson.annotations.SerializedName

@Keep
internal data class PaEMissionsJson(
  val checkpoints: List<PaEMissionJson>,
  val missions: List<PaEMissionJson>,
  @SerializedName("campaign_id") val campaignId: Long?,
  // AND-985: the serving campaign's name. Absent on older backends, null when it has none.
  @SerializedName("campaign_name") val campaignName: String? = null,
  @SerializedName("mmp_click_url") val mmpClickUrl: String?,
  val attribution: PaEAttributionJson?,
  // AND-920: `APTOIDE` or `MMP`, who tracks the campaign. Absent on older backends.
  val tracking: String?,
  // AND-916: `APPSFLYER` or `ADJUST`, the MMP behind `mmp_click_url`. Absent without a link.
  val mmp: String?,
)

// The user's status for the game's campaign; only sent to signed-in users.
@Keep
internal data class PaEAttributionJson(
  val status: String?,
  val reason: String?,
  // AND-1005: ISO-8601 in UTC ("2026-12-20T10:15:30Z"), once the install is confirmed.
  @SerializedName("confirmed_at") val confirmedAt: String? = null,
)

// Response of GET /api/missions (grouped by mission type). Each section is null when absent.
@Keep
internal data class PaEEventMissionsJson(
  @SerializedName("play_time") val playTime: List<PaEMissionJson>?,
  val streak: List<PaEMissionJson>?,
  val checkpoint: List<PaEMissionJson>?,
  val event: List<PaEMissionJson>?,
)

@Keep
internal data class PaEMissionJson(
  val title: String,
  val description: String?,
  val icon: String?,
  val type: PaEMissionTypeJson,
  val arguments: JsonObject,
  val units: Int,
  val progress: PaEMissionProgressJson?,
)

@Keep
internal data class PaEMissionProgressJson(
  val current: Int?,
  val target: Int,
  val type: PaEMissionProgressTypeJson,
  val status: PaEMissionStatusJson?
)

@Keep
internal enum class PaEMissionTypeJson {
  PLAY_TIME,
  STREAK,
  CHECKPOINT,
  EVENT
}

@Keep
internal enum class PaEMissionProgressTypeJson {
  @SerializedName("gxp") GXP,
  @SerializedName("seconds") SECONDS,
  @SerializedName("count") COUNT
}

@Keep
internal enum class PaEMissionStatusJson {
  // Server sends lowercase; "completed" is confirmed, "pending"/"in_progress" pending backend confirmation.
  @SerializedName("pending") PENDING,
  @SerializedName("in_progress") IN_PROGRESS,
  @SerializedName("completed") COMPLETED,
}
