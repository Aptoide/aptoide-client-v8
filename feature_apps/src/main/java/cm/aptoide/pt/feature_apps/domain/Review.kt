package cm.aptoide.pt.feature_apps.domain

/** What someone wrote about an app, with the stars they gave it. */
data class Review(
  val id: String,
  /** The name the writer signed with, null for one who gave none. */
  val author: String?,
  /** From one star to five. */
  val rating: Int,
  /** Older reviews carry a title; the ones written now do not. */
  val title: String?,
  /** Empty for a review that is a title alone. */
  val body: String,
  /** When it was written, in the format of the dates of an app; empty when not known. */
  val date: String,
)
