package cm.aptoide.pt.device_api.catalog

/**
 * The catalog a build reads, sent as `?variant=` on every read that takes one. Which one is a
 * product decision made per build; the service alone decides what each holds.
 *
 * A null [slug] is the whole catalog, for which no variant is sent at all.
 */
data class CatalogVariant(val slug: String?) {

  init {
    require(slug == null || slug.isNotBlank()) { "A catalog is named by a slug, or by none" }
  }

  companion object {
    /** Everything the service serves. */
    val Whole = CatalogVariant(null)

    /** The catalog curated for Aptoide Games. */
    val AptoideGames = CatalogVariant("aptoide-games")

    /** The apps Google certifies, which is what a build on Google Play may show. */
    val GoogleCertified = CatalogVariant("google-certified")
  }
}
