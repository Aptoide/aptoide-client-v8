package com.aptoide.android.aptoidegames.ads.competitive

import com.aptoide.android.aptoidegames.analytics.GenericAnalytics

/**
 * What the card did, for the store's own analytics. The search is never in these events: the
 * search reports it already, and the live-ops server is not told of it at all.
 */
internal class CompetitiveAdAnalytics(
  private val genericAnalytics: GenericAnalytics,
  private val versionCode: Int,
) {

  /** @param mmpLinks whether the game brought a campaign, which hears of the card too. */
  fun sendImpression(rule: CompetitiveRule, trigger: CompetitiveTrigger, mmpLinks: Boolean) =
    send("impression", rule, trigger, "mmp_links" to mmpLinks)

  /** @param target what of the card was touched. */
  fun sendClick(rule: CompetitiveRule, trigger: CompetitiveTrigger, target: CompetitiveTarget) =
    send("click", rule, trigger, "target" to target.key)

  fun sendInstall(rule: CompetitiveRule, trigger: CompetitiveTrigger) =
    send("install", rule, trigger)

  /** The live-ops server was asked for the rules; [rules] and [version] are of those in use. */
  fun sendRuleset(result: String, rules: Int, version: Long?) = genericAnalytics.logEvent(
    name = "comp_ad_ruleset",
    params = buildMap {
      put("result", result)
      put("rules", rules)
      version?.let { put("version", it) }
    },
  )

  private fun send(
    event: String,
    rule: CompetitiveRule,
    trigger: CompetitiveTrigger,
    vararg extra: Pair<String, Any>,
  ) = genericAnalytics.logEvent(
    name = "comp_ad_${trigger.surface.tag}_$event",
    params = buildMap {
      put("rule_id", rule.id)
      put("campaign", rule.campaign)
      put("promoted_package", rule.promotedPackage)
      rule.headline?.let { put("headline", it.key) }
      // Each card is one ad of this kind that was not shown: what the card costs
      put("displaced", if (trigger.surface == CompetitiveSurface.SEARCH) "rtb" else "max")
      put("version_code", versionCode)
      if (trigger is CompetitiveTrigger.Page) put("trigger_package", trigger.packageName)
      putAll(extra)
    },
  )
}

/** What of the card was touched. */
internal enum class CompetitiveTarget(val key: String) {
  CARD("card"),
  INSTALL("install"),
}
