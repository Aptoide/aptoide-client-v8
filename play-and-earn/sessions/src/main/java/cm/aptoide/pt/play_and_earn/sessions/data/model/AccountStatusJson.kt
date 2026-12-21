package cm.aptoide.pt.play_and_earn.sessions.data.model

import androidx.annotation.Keep
import com.google.gson.annotations.SerializedName

/**
 * `GET /api/v1/account/status` (AND-951). A missing field tells nothing.
 *
 * [reason], [endsAt] and [permanent] (AND-1008, backend B1) say why and until when; they are
 * absent while the backend's `RISK_EXPOSE_RESTRICTION_REASON` is off, and null when the account
 * is not restricted.
 */
@Keep
internal data class AccountStatusJson(
  val restricted: Boolean?,
  val reason: String? = null,
  @SerializedName("ends_at") val endsAt: String? = null,
  val permanent: Boolean? = null,
  /**
   * AND-1011 (B4): when the account may redeem for the first time, "YYYY-MM-DDTHH:MM:SSZ"; null
   * when it has no reward yet or the rule is off, and absent on older backends.
   */
  @SerializedName("first_redeem_at") val firstRedeemAt: String? = null,
)
