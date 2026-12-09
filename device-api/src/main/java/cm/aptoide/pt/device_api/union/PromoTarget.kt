package cm.aptoide.pt.device_api.union

import cm.aptoide.pt.device_api.generated.model.AppTargetResponse
import cm.aptoide.pt.device_api.generated.model.EditorialTargetResponse
import com.google.gson.JsonDeserializationContext
import com.google.gson.JsonDeserializer
import com.google.gson.JsonElement
import com.google.gson.annotations.JsonAdapter
import java.lang.reflect.Type

/**
 * Where a promo card of `GET cards` leads, told apart by its `type`. A type this build does
 * not know is [Unknown] and never a failure, as for [HomeSection].
 */
@JsonAdapter(PromoTargetReader::class)
sealed interface PromoTarget {
  data class App(val target: AppTargetResponse) : PromoTarget
  data class Editorial(val target: EditorialTargetResponse) : PromoTarget

  /** A target this build does not know. [type] is what the service sent. */
  data class Unknown(val type: String?) : PromoTarget
}

/** Reads a [PromoTarget] by its `type`. Gson finds it through the annotation on the type. */
internal class PromoTargetReader : JsonDeserializer<PromoTarget> {

  override fun deserialize(
    json: JsonElement,
    typeOfT: Type,
    context: JsonDeserializationContext,
  ): PromoTarget = when (val type = json.discriminator()) {
    "app" -> PromoTarget.App(context.read(json))
    "editorial" -> PromoTarget.Editorial(context.read(json))
    else -> PromoTarget.Unknown(type)
  }
}
