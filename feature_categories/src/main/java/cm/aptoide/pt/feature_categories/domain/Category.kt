package cm.aptoide.pt.feature_categories.domain

import cm.aptoide.pt.device_api.catalog.CatalogParent
import cm.aptoide.pt.extensions.getRandomString

data class Category(
  val id: Long,
  val name: String,
  val title: String,
  val icon: String? = null,
  val graphic: String? = null,
  val background: String? = null,
  /** The half of the catalog it belongs to (`games`, `applications`); null when not said. */
  val parent: String? = null,
  /** How many apps it lists; null when the backend does not say, never a made-up zero. */
  val appCount: Int? = null,
)

val randomCategory
  get() = Category(
    id = System.currentTimeMillis(),
    name = getRandomString(range = 1..1),
    title = getRandomString(range = 1..3, capitalize = true),
  )

/**
 * The name of the category of the new services listed as [slug] under [parent]: the two
 * joined, `games/sports`, which is also how the service is asked for its apps. One slug can
 * be listed under both halves of a catalog, and each is a category of its own: a bare slug
 * asks the service for one of them only. Under no half of the catalog, the slug alone.
 */
fun newServicesCategoryName(slug: String, parent: String?): String =
  if (parent in CATALOG_PARENTS) "$parent/$slug" else slug

/**
 * The slug of the category called [name]: the name without the half of the catalog a name of
 * the new services starts with, `sports` for `games/sports`. What reports and placements name
 * a category by. Any other name, the v7 ones too, is its own slug, and so is a half with
 * nothing after it.
 */
fun categorySlug(name: String): String =
  CATALOG_PARENTS.firstOrNull { name.startsWith("$it/") }
    ?.let { name.removePrefix("$it/") }
    ?.ifEmpty { name }
    ?: name

/**
 * [name] as a category of [parent], a half of the catalog, for a build that lists that half
 * alone: a name that says no half, such as a slug kept in a route, is one of [parent]'s. A
 * name that says its half, or is a half itself, is left as it is.
 */
fun categoryUnder(parent: String, name: String): String =
  if (categorySlug(name) != name || name in CATALOG_PARENTS) {
    name
  } else {
    newServicesCategoryName(slug = name, parent = parent)
  }

private val CATALOG_PARENTS = listOf(CatalogParent.GAMES, CatalogParent.APPS)
