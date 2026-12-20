package cm.aptoide.pt.play_and_earn.sessions.data.model

import androidx.annotation.Keep
import com.google.gson.annotations.SerializedName

/** `GET /api/v1/account/status` (AND-951). A missing field tells nothing. */
@Keep
internal data class AccountStatusJson(
  val restricted: Boolean?,
  /**
   * AND-1011 (B4): when the account may redeem for the first time, "YYYY-MM-DDTHH:MM:SSZ"; null
   * when it has no reward yet or the rule is off, and absent on older backends.
   */
  @SerializedName("first_redeem_at") val firstRedeemAt: String? = null,
)
