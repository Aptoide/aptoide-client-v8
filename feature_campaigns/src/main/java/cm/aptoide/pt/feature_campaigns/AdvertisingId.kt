package cm.aptoide.pt.feature_campaigns

/**
 * The advertising id as it may be sent to Aptoide-MMP, or null when there is none to send: users
 * who reset or delete it get all zeros.
 */
fun String?.usableAdvertisingId(): String? =
  this?.takeUnless { it.isBlank() || it.all { char -> char == '0' || char == '-' } }
