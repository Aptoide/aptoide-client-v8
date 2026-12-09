package cm.aptoide.pt.feature_search.data.deviceapi

import cm.aptoide.pt.device_api.catalog.CatalogVariant
import cm.aptoide.pt.device_api.error.deviceApiCall
import cm.aptoide.pt.device_api.generated.api.SearchApi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

/**
 * Reads search suggestions from the device API, within the catalog [variant]. The route takes
 * no language.
 */
class DeviceApiSuggestDataSource(
  private val api: SearchApi,
  private val variant: CatalogVariant,
  private val dispatcher: CoroutineDispatcher,
) {

  /**
   * The terms suggested for [query]. Suggestions are a convenience, so failing to read them
   * reads as having none instead of getting in the way of the search.
   */
  suspend fun suggest(query: String): List<String> = withContext(dispatcher) {
    try {
      deviceApiCall { api.suggest(q = query, variant = variant.slug) }
        .suggestions.orEmpty()
        .mapNotNull { suggestion -> suggestion.term?.takeIf { it.isNotBlank() } }
    } catch (e: CancellationException) {
      throw e
    } catch (_: Exception) {
      emptyList()
    }
  }
}
