package cm.aptoide.pt.device_api.union

import com.google.gson.JsonDeserializationContext
import com.google.gson.JsonElement

/**
 * What a union member is told apart by, or null when there is none to read: its `type`,
 * unless the contract calls the property by another [name].
 */
internal fun JsonElement.discriminator(name: String = "type"): String? =
  takeIf { it.isJsonObject }?.asJsonObject?.get(name)
    ?.takeIf { it.isJsonPrimitive }?.asString

internal inline fun <reified T> JsonDeserializationContext.read(json: JsonElement): T =
  deserialize(json, T::class.java)
