package cm.aptoide.pt.feature_categories.data.deviceapi

import cm.aptoide.pt.device_api.catalog.CatalogVariant
import cm.aptoide.pt.device_api.error.deviceApiCall
import cm.aptoide.pt.device_api.generated.api.CategoriesApi
import cm.aptoide.pt.device_api.generated.model.CategoryResponse
import cm.aptoide.pt.feature_categories.domain.Category
import cm.aptoide.pt.feature_categories.domain.newServicesCategoryName
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

/**
 * Reads the categories of the catalog [variant] from the device API, titled in the language
 * of [locale] (null for the default of the service). Failures of the service reach the caller
 * as a [cm.aptoide.pt.device_api.error.DeviceApiException], connectivity ones as they are.
 */
class DeviceApiCategoriesDataSource(
  private val api: CategoriesApi,
  private val variant: CatalogVariant,
  private val locale: () -> String?,
  private val dispatcher: CoroutineDispatcher,
) {

  /**
   * The categories under [parent], one of [cm.aptoide.pt.device_api.catalog.CatalogParent], in
   * the order the service sent them. Each is named by its parent and its slug, which is what
   * its apps are browsed by. Those known to have no apps are left out.
   */
  suspend fun categories(parent: String): List<Category> =
    listed { it.parent == parent && it.appCount != 0 }

  /**
   * Every category of the catalog, whatever its parent and however many apps it counts, in
   * the order the service sent them: what a build shows when it offers all the service lists.
   */
  suspend fun allCategories(): List<Category> = listed { true }

  private suspend fun listed(wanted: (CategoryResponse) -> Boolean): List<Category> =
    withContext(dispatcher) {
      deviceApiCall { api.listCategories(locale = locale(), variant = variant.slug) }
        .categories.orEmpty()
        .filter(wanted)
        .mapNotNull { it.toCategory() }
        .distinctBy { it.name }
    }
}

/**
 * A category as the device API lists it, named by its parent and its slug (`games/sports`),
 * which is what its apps are browsed by: one slug can be listed under both halves of the
 * catalog, and the slug alone asks for one of them only. Without a parent of the catalog it is
 * named by its slug. Null when the slug is not a plain identifier: it becomes part of urls
 * and tags.
 */
fun CategoryResponse.toCategory(): Category? {
  val slug = slug?.takeIf { SLUG.matches(it) } ?: return null
  val parent = parent?.takeIf { SLUG.matches(it) }
  val name = newServicesCategoryName(slug = slug, parent = parent)
  return Category(
    // The device API has no numeric ids and lists only need them to be distinct
    id = name.hashCode().toLong(),
    name = name,
    title = title?.takeIf { it.isNotBlank() } ?: slug,
    // A one-colour shape the tile tints. Without one the tile draws its default
    icon = iconUrl?.trim()?.takeIf { WEB_IMAGE.matches(it) },
    parent = parent,
    appCount = appCount,
  )
}

private val SLUG = Regex("[a-z0-9_-]+")

// Only an address of the web is handed to the image loader, which would read a file or
// another app's content as readily: a host, and then nothing or a path
private val WEB_IMAGE = Regex(
  "https?://[^\\s/\\\\@?#\\p{Cntrl}]+([/?#][^\\s\\p{Cntrl}]*)?",
  RegexOption.IGNORE_CASE,
)
