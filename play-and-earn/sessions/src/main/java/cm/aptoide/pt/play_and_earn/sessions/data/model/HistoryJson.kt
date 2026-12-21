package cm.aptoide.pt.play_and_earn.sessions.data.model

import androidx.annotation.Keep
import com.google.gson.annotations.SerializedName

/**
 * `GET /api/v1/account/history` (AND-1012, backend B2). Everything is nullable: Gson fills a
 * missing field with null whatever Kotlin says, and the mapping decides what a gap means.
 */
@Keep
internal data class HistoryJson(
  val earned: List<EarnedJson>? = null,
  val redeemed: List<RedeemedJson>? = null,
  @SerializedName("earned_has_more") val earnedHasMore: Boolean? = null,
  @SerializedName("redeemed_has_more") val redeemedHasMore: Boolean? = null,
)

/** A credited reward. `kind` is `mission` or `sign_in_bonus` (no game then). */
@Keep
internal data class EarnedJson(
  val title: String?,
  @SerializedName("package") val packageName: String?,
  @SerializedName("app_name") val appName: String?,
  val units: Long?,
  val at: String?,
  val kind: String? = null,
)

/**
 * A redeem. `reward` is the redeem type (e.g. `ROBLOX_ROBUX`); `status` is `requested`, `sent`,
 * `being_checked` or `not_approved`.
 */
@Keep
internal data class RedeemedJson(
  val reward: String?,
  val units: Long?,
  val at: String?,
  val status: String?,
  @SerializedName("units_returned") val unitsReturned: Boolean?,
)
