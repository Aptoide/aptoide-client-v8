package com.aptoide.android.aptoidegames.play_and_earn.domain.mmp

import java.net.URLEncoder

/** What a Play & Earn install tells Aptoide-MMP (AND-985). */
data class PaEMmpClickParams(
  val packageName: String,
  val oemId: String,
  val guestUid: String?,
  val campaignId: String,
  val campaignName: String?,
  val clickId: String,
  val advertisingId: String?,
  /** Where the game was in the list the install started on; null when there was none. */
  val position: Int?,
)

/**
 * Builds the call to Aptoide-MMP's `download` for a Play & Earn install (AND-985). Aptoide-MMP
 * answers with a redirect to the developer's MMP link (AppsFlyer, Adjust), which it fills from
 * these values; the HTTP client follows it.
 *
 * The click id (`aclid`) is what the MMP echoes back in its postbacks, and how the backend finds
 * the user (AND-972): the wallet is not in the link. A value that is not known is left out.
 */
object PaEMmpClickUrlBuilder {

  private const val SOURCE = "aptoide"
  private const val MEDIUM = "play-earn"

  // The placement: one name for every Play & Earn surface, as agreed with Aptoide-MMP.
  private const val PLACEMENT = "home-rewards"

  /** Returns the click URL, or null when [baseUrl] can't be called safely. */
  fun build(baseUrl: String, params: PaEMmpClickParams): String? {
    // The call carries the click id and the advertising id: never over plain http.
    if (!baseUrl.startsWith("https://")) return null

    val query = listOf(
      "package_name" to params.packageName,
      "oemid" to params.oemId,
      "guest_uid" to params.guestUid,
      "utm_source" to SOURCE,
      "utm_medium" to MEDIUM,
      "utm_content" to PLACEMENT,
      "utm_campaign" to params.campaignName,
      "utm_term" to params.position?.toString(),
      "aclid" to params.clickId,
      "af_c_id" to params.campaignId,
      "advertising_id" to params.advertisingId?.takeUnless { it.isMissingAdvertisingId() },
    ).mapNotNull { (name, value) ->
      value?.takeUnless { it.isBlank() }?.let { "$name=${it.encoded()}" }
    }

    return "${baseUrl.trimEnd('/')}/download?${query.joinToString("&")}"
  }

  private fun String.encoded(): String = URLEncoder.encode(this, "UTF-8")

  // Users who reset or delete the advertising id get all zeros.
  private fun String.isMissingAdvertisingId() = isBlank() || all { it == '0' || it == '-' }
}
