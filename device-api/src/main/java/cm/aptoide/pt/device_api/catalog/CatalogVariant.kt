package cm.aptoide.pt.device_api.catalog

/**
 * The catalog a build reads, sent as `?variant=` on every read that takes one. Which one is a
 * product decision made per build; the service alone decides what each holds.
 *
 * The catalogs are the ones listed here and no other can be made, so that none is named by a
 * typo or by anything read at run time. A null [slug] is the whole catalog, for which no
 * variant is sent at all.
 *
 * [browsesCategories] is whether the service lists the apps of a category within the
 * catalog. It refuses to inside one that is curated app by app (422), so a build reading
 * such a catalog has no category screens to read from it.
 */
class CatalogVariant private constructor(
  val slug: String?,
  val browsesCategories: Boolean,
) {

  override fun toString(): String = "CatalogVariant(${slug ?: "whole"})"

  companion object {
    /** Everything the service serves. */
    val Whole = CatalogVariant(slug = null, browsesCategories = true)

    /** The catalog curated for Aptoide Games. */
    val AptoideGames = CatalogVariant(slug = "aptoide-games", browsesCategories = false)

    /** The apps Google certifies, which is what a build on Google Play may show. */
    val GoogleCertified = CatalogVariant(slug = "google-certified", browsesCategories = true)
  }
}
