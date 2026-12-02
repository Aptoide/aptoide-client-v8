package cm.aptoide.pt.play_and_earn.events.data.model

import androidx.annotation.Keep
import cm.aptoide.pt.play_and_earn.events.domain.EventType
import com.google.gson.annotations.SerializedName

@Keep
internal data class SubmitEventRequestJson(
  @SerializedName("event_type") val eventType: EventType,
  // AND-961: both or neither, left out of the JSON (Gson skips nulls) when there is no token.
  @SerializedName("integrity_token") val integrityToken: String?,
  @SerializedName("integrity_package") val integrityPackage: String?,
) {

  // Never the token (AND-961).
  override fun toString(): String = "SubmitEventRequestJson(eventType=$eventType, " +
    "integrityToken=${if (integrityToken == null) "null" else "<redacted>"}, " +
    "integrityPackage=$integrityPackage)"
}
