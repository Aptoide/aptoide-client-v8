package cm.aptoide.pt.feature_apps.data.deviceapi

import cm.aptoide.pt.device_api.catalog.CatalogVariant
import cm.aptoide.pt.device_api.error.DeviceApiException
import cm.aptoide.pt.device_api.error.deviceApiCall
import cm.aptoide.pt.device_api.generated.api.CollectionsApi
import cm.aptoide.pt.feature_apps.data.App
import cm.aptoide.pt.feature_campaigns.CampaignRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

/**
 * Reads the collections of apps a curator keeps for the catalog [variant], each known by its
 * slug, named in the language of [locale] (null for the default of the service). A
 * collection is the same for every device, so no device profile is asked with it.
 *
 * Failures of the service reach the caller as a
 * [cm.aptoide.pt.device_api.error.DeviceApiException], connectivity ones as they are.
 *
 * Every app read carries the attribution calls the service asks for it, made through
 * [campaignRepository]; a build that makes none passes null.
 */
class DeviceApiCollectionsDataSource(
  private val api: CollectionsApi,
  private val variant: CatalogVariant,
  private val storeName: String,
  private val campaignRepository: CampaignRepository?,
  private val locale: () -> String?,
  private val dispatcher: CoroutineDispatcher,
) {

  /**
   * The first apps of the collection [slug], in the curator's order. A collection exists
   * once a curator saves it, so one the catalog does not hold yet reads as empty, like one
   * saved with nothing in it.
   *
   * [refresh] is for what the person asked to see again: it makes the service answer past
   * what it keeps ready.
   */
  suspend fun apps(
    slug: String,
    limit: Int? = null,
    refresh: Boolean = false,
  ): List<App> = withContext(dispatcher) {
    try {
      deviceApiCall {
        api.getCollection(
          slug = slug,
          limit = limit?.coerceIn(1, MAX_PAGE),
          locale = locale(),
          variant = variant.slug,
          refresh = if (refresh) REFRESH else null,
        )
      }.items.orEmpty().mapNotNull { it.toApp(storeName, campaignRepository) }
    } catch (_: DeviceApiException.NotInVariant) {
      emptyList()
    }
  }

  private companion object {
    // The largest page of a collection the service accepts
    const val MAX_PAGE = 100

    const val REFRESH = 1
  }
}
