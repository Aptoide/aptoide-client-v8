package cm.aptoide.pt.feature_apps.domain

/**
 * The category an app is listed under, as a list row names it: [name] is the slug it is
 * browsed by, [title] what is shown, and [parent] the half of the catalog it belongs to
 * (`games` or `applications`), null when the service does not say. The slug is the device
 * API's: it is not the name v7 knows the same category by.
 */
data class AppCatalogCategory(
  val name: String,
  val title: String,
  val parent: String?,
)
