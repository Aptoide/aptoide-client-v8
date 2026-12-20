package cm.aptoide.pt.device_api.union

import cm.aptoide.pt.device_api.generated.model.AppCollectionSectionResponse
import cm.aptoide.pt.device_api.generated.model.CategoryGridSectionResponse
import cm.aptoide.pt.device_api.generated.model.ClientSlotSectionResponse
import cm.aptoide.pt.device_api.generated.model.EditorialCardSectionResponse
import cm.aptoide.pt.device_api.generated.model.EditorialListSectionResponse
import cm.aptoide.pt.device_api.generated.model.FeaturedBannerSectionResponse
import cm.aptoide.pt.device_api.generated.model.TopChartSectionResponse
import com.google.gson.JsonDeserializationContext
import com.google.gson.JsonDeserializer
import com.google.gson.JsonElement
import com.google.gson.annotations.JsonAdapter
import java.lang.reflect.Type

/**
 * One section of `GET home`, told apart by its `type`.
 *
 * The contract adds section types without notice and asks clients to ignore the ones they do
 * not know, so an unknown type is [Unknown] and never a failure. The generator's own union
 * wrapper throws on one, which is why this type is written by hand; the sections themselves
 * are generated.
 */
// Not null-safe, so that the reader is also given a null found in the list of sections: it
// becomes an [Unknown] and the list holds no null, as its type says
@JsonAdapter(HomeSectionReader::class, nullSafe = false)
sealed interface HomeSection {
  data class FeaturedBanner(val section: FeaturedBannerSectionResponse) : HomeSection
  data class AppCollection(val section: AppCollectionSectionResponse) : HomeSection
  data class TopChart(val section: TopChartSectionResponse) : HomeSection
  data class CategoryGrid(val section: CategoryGridSectionResponse) : HomeSection
  data class EditorialCard(val section: EditorialCardSectionResponse) : HomeSection
  data class EditorialList(val section: EditorialListSectionResponse) : HomeSection

  /**
   * The place of a row the app draws and fills itself. The section says which row and holds
   * nothing of it. The contract adds rows without notice, as it adds section types: one this
   * build does not draw is for its reader to skip.
   */
  data class ClientSlot(val section: ClientSlotSectionResponse) : HomeSection

  /** A section this build does not know: to be skipped. [type] is what the service sent. */
  data class Unknown(val type: String?) : HomeSection
}

/** Reads a [HomeSection] by its `type`. Gson finds it through the annotation on the type. */
internal class HomeSectionReader : JsonDeserializer<HomeSection> {

  override fun deserialize(
    json: JsonElement,
    typeOfT: Type,
    context: JsonDeserializationContext,
  ): HomeSection = when (val type = json.discriminator()) {
    "featured_banner" -> HomeSection.FeaturedBanner(context.read(json))
    "app_collection" -> HomeSection.AppCollection(context.read(json))
    "top_chart" -> HomeSection.TopChart(context.read(json))
    "category_grid" -> HomeSection.CategoryGrid(context.read(json))
    "editorial_card" -> HomeSection.EditorialCard(context.read(json))
    "editorial_list" -> HomeSection.EditorialList(context.read(json))
    "client_slot" -> HomeSection.ClientSlot(context.read(json))
    else -> HomeSection.Unknown(type)
  }
}
