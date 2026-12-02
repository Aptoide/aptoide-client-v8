package cm.aptoide.pt.play_and_earn.sessions.data.model

import androidx.annotation.Keep
import com.google.gson.annotations.SerializedName

/**
 * `POST /api/v1/risk/signals` (AND-960): what the device checks found, each by its name, as
 * `fired`, `clear` or `failed`. A null signature is left out of the body.
 */
@Keep
internal data class RiskSignalsRequestJson(
  @SerializedName("checks") val checks: Map<String, String>,
  @SerializedName("app_signature") val appSignature: String?,
)

/** The backend only says it received the report, never what it made of it. */
@Keep
internal data class RiskSignalsAnswerJson(
  val received: Boolean?,
)
