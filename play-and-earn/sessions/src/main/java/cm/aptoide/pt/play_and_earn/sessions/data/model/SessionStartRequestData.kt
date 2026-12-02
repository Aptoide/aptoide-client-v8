package cm.aptoide.pt.play_and_earn.sessions.data.model

import androidx.annotation.Keep
import com.google.gson.annotations.SerializedName

@Keep
internal data class SessionStartRequestData(
  @SerializedName("package") val packageName: String,
  @SerializedName("device_id") val deviceId: String,
  // AND-961: both or neither, left out of the JSON (Gson skips nulls) when there is no token.
  @SerializedName("integrity_token") val integrityToken: String?,
  @SerializedName("integrity_package") val integrityPackage: String?,
) {

  // Never the token (AND-961), nor the device id (a Firebase token): only what they are.
  override fun toString(): String = "SessionStartRequestData(packageName=$packageName, " +
    "deviceId=<redacted>, " +
    "integrityToken=${if (integrityToken == null) "null" else "<redacted>"}, " +
    "integrityPackage=$integrityPackage)"
}
