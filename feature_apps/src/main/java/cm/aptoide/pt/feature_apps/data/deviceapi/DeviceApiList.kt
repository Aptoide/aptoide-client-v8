package cm.aptoide.pt.feature_apps.data.deviceapi

import cm.aptoide.pt.device_api.generated.model.ListingSort
import java.net.URLDecoder

/**
 * A list of apps the new services serve by name: what a row of their home shows the head
 * of, and so where the rest of the row is read.
 */
sealed interface DeviceApiList {

  /** The collection a curator keeps under [slug], in the curator's order. */
  data class Collection(val slug: String) : DeviceApiList

  /** The apps of the catalog as [sort] orders them, of [category] alone when one is named. */
  data class Listing(val sort: String, val category: String? = null) : DeviceApiList
}

/** A [DeviceApiList] and how many of its apps were asked for, when a number was. */
data class AddressedList(val list: DeviceApiList, val limit: Int? = null)

/**
 * A [DeviceApiList] written as an url, which is how shared code keeps and passes around what
 * a row lists:
 *
 * `newservices/listApps/collection=top-royale`
 * `newservices/listApps/sort=trending/category=action`
 *
 * It is written as path segments because shared code adds to the url it holds the same way,
 * appending a `limit` to see all of a row. The last of a repeated segment wins. It holds
 * `listApps/` because rows only offer to see all of an url that does.
 */
object DeviceApiListUrl {

  private const val PREFIX = "newservices/listApps"
  private const val COLLECTION = "collection"
  private const val SORT = "sort"
  private const val CATEGORY = "category"
  private const val LIMIT = "limit"

  // What the service names a collection or a category by, no longer than it lets a name be:
  // it becomes part of an url here and of a path there, so nothing else is let through
  private val SLUG = Regex("[a-z0-9_-]{1,64}")

  /** The url [list] is kept as, or null when a name in it is not a plain identifier. */
  fun build(list: DeviceApiList): String? = when (list) {
    is DeviceApiList.Collection ->
      list.slug.takeIf { it.matches(SLUG) }?.let { "$PREFIX/$COLLECTION=$it" }

    is DeviceApiList.Listing -> when {
      !list.sort.isASort() -> null
      list.category == null -> "$PREFIX/$SORT=${list.sort}"
      list.category.matches(SLUG) -> "$PREFIX/$SORT=${list.sort}/$CATEGORY=${list.category}"
      else -> null
    }
  }

  /** The list [url] stands for, or null when it is not one of the new services. */
  fun parse(url: String): AddressedList? {
    if (!url.startsWith("$PREFIX/")) return null
    val values = url.removePrefix("$PREFIX/")
      .split("/")
      // Shared code may append a segment encoded, turning its = into %3D. One that cannot be
      // decoded is dropped rather than failing the whole read
      .mapNotNull { segment ->
        runCatching { URLDecoder.decode(segment, Charsets.UTF_8.name()) }.getOrNull()
      }
      .filter { "=" in it }
      .associate { it.substringBefore("=") to it.substringAfter("=") }
    val collection = values[COLLECTION]?.takeIf { it.matches(SLUG) }
    val sort = values[SORT]?.takeIf { it.isASort() }
    val category = values[CATEGORY]
    val list = when {
      collection != null -> DeviceApiList.Collection(collection)
      sort == null -> return null
      category == null -> DeviceApiList.Listing(sort)
      category.matches(SLUG) -> DeviceApiList.Listing(sort, category)
      else -> return null
    }
    return AddressedList(list, limit = values[LIMIT]?.toIntOrNull()?.takeIf { it > 0 })
  }

  private fun String.isASort() = ListingSort.entries.any { it.value == this }
}
