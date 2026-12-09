package cm.aptoide.pt.device_api.union

import com.google.gson.JsonDeserializationContext
import com.google.gson.JsonElement

/** The `type` a union member is told apart by, or null when there is none to read. */
internal fun JsonElement.discriminator(): String? =
  takeIf { it.isJsonObject }?.asJsonObject?.get("type")
    ?.takeIf { it.isJsonPrimitive }?.asString

internal inline fun <reified T> JsonDeserializationContext.read(json: JsonElement): T =
  deserialize(json, T::class.java)
