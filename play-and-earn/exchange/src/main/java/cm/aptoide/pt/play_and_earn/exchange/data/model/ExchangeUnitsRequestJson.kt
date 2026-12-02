package cm.aptoide.pt.play_and_earn.exchange.data.model

import androidx.annotation.Keep
import cm.aptoide.pt.play_and_earn.exchange.domain.RedeemType
import com.google.gson.annotations.SerializedName

@Keep
internal data class ExchangeUnitsRequestJson(
  val email: String,
  @SerializedName("redeem_type") val redeemType: RedeemType,
  // AND-952: the backend answers a repeated id once, so a retry never redeems twice.
  @SerializedName("request_id") val requestId: String,
  // AND-961: both or neither, left out of the JSON (Gson skips nulls) when there is no token.
  @SerializedName("integrity_token") val integrityToken: String?,
  @SerializedName("integrity_package") val integrityPackage: String?,
) {

  // Never the token (AND-961), nor the user's e-mail.
  override fun toString(): String = "ExchangeUnitsRequestJson(email=<redacted>, " +
    "redeemType=$redeemType, requestId=$requestId, " +
    "integrityToken=${if (integrityToken == null) "null" else "<redacted>"}, " +
    "integrityPackage=$integrityPackage)"
}
