package cm.aptoide.pt.device_api.catalog

/**
 * The catalog a build reads, sent as `?variant=` on every read that takes one. Which one is a
 * product decision made per build; the service alone decides what each holds.
 *
 * The catalogs are the ones listed here and no other can be made, so that none is named by a
 * typo or by anything read at run time. A null [slug] is the whole catalog, for which no
 * variant is sent at all.
 */
class CatalogVariant private constructor(val slug: String?) {

  override fun toString(): String = "CatalogVariant(${slug ?: "whole"})"

  companion object {
    /** Everything the service serves. */
    val Whole = CatalogVariant(null)

    /** The catalog curated for Aptoide Games. */
    val AptoideGames = CatalogVariant("aptoide-games")

    /** The apps Google certifies, which is what a build on Google Play may show. */
    val GoogleCertified = CatalogVariant("google-certified")
  }
}
