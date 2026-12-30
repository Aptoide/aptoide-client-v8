package com.aptoide.android.aptoidegames.ads.competitive

import com.aptoide.android.aptoidegames.ads.AdGeoProvider
import java.util.Locale

/**
 * What a rule is tested against, besides what the user did.
 *
 * @property available whether this build has the feature at all: not the Google Play one, nor
 *   one with no live-ops host.
 * @property maxShare the store's own ceiling on any rule's share, a percentage.
 * @property country the phone's country, or [AdGeoProvider.UNKNOWN_GEO].
 * @property installationId what splits the phones by share; null when there is none.
 * @property impressions when a promoted game was shown on this phone, by its package.
 */
internal data class CompetitiveConditions(
  val available: Boolean,
  val maxShare: Int,
  val country: String,
  val storeBuild: Int,
  val now: Long,
  val installationId: String?,
  val isInstalled: (String) -> Boolean,
  val impressions: (String) -> List<Long>,
)

/** Picks the rule a screen shows, if any. It reads nothing and asks nobody: all is given. */
internal object CompetitiveAdSelector {

  private const val BUCKETS = 100

  /** The rule to show: of those that can, the highest priority, then the lowest id. */
  fun select(
    ruleset: CompetitiveRuleset?,
    trigger: CompetitiveTrigger,
    conditions: CompetitiveConditions,
  ): CompetitiveDecision {
    if (!conditions.available) return none(CompetitiveSkipReason.UNAVAILABLE)
    if (ruleset == null || ruleset.rules.isEmpty()) return none(CompetitiveSkipReason.NO_RULES)
    val refusals = ruleset.rules.associateWith { it.refusal(ruleset.caps, trigger, conditions) }
    val shown = refusals.filterValues { it == null }.keys
      .minWithOrNull(compareByDescending(CompetitiveRule::priority).thenBy(CompetitiveRule::id))
    return if (shown != null) {
      CompetitiveDecision.Show(shown)
    } else {
      none(refusals.values.filterNotNull().max())
    }
  }

  /**
   * The rule that puts a screen in the A/B test, whatever arm the user is in. The caps are left
   * out. Only the arm with the card ever fills them, so asking them here would take users out of
   * that arm and not of the control, and the two would no longer compare.
   */
  fun selectForTest(
    ruleset: CompetitiveRuleset?,
    trigger: CompetitiveTrigger,
    conditions: CompetitiveConditions,
  ): CompetitiveDecision {
    val uncapped = ruleset?.copy(caps = CompetitiveCaps(Int.MAX_VALUE, Int.MAX_VALUE))
    return select(uncapped, trigger, conditions)
  }

  private fun none(reason: CompetitiveSkipReason) = CompetitiveDecision.None(reason)

  // The order is the specification's, and that of CompetitiveSkipReason
  private fun CompetitiveRule.refusal(
    caps: CompetitiveCaps,
    trigger: CompetitiveTrigger,
    conditions: CompetitiveConditions,
  ): CompetitiveSkipReason? = when {
    trigger.surface !in surfaces -> CompetitiveSkipReason.SURFACE
    headline == null -> CompetitiveSkipReason.UNKNOWN_HEADLINE
    conditions.storeBuild < minStoreBuild -> CompetitiveSkipReason.STORE_BUILD
    !runsAt(conditions.now) -> CompetitiveSkipReason.NOT_NOW
    !isFor(conditions.country) -> CompetitiveSkipReason.GEO
    !answersTo(trigger) -> CompetitiveSkipReason.NO_TRIGGER
    conditions.isInstalled(promotedPackage) -> CompetitiveSkipReason.INSTALLED
    trigger is CompetitiveTrigger.Page && trigger.packageName == promotedPackage ->
      CompetitiveSkipReason.OWN_PAGE

    !CompetitiveAdCapPolicy.allows(
      conditions.impressions(promotedPackage), caps, conditions.now,
    ) -> CompetitiveSkipReason.CAPPED

    !reaches(conditions.installationId, minOf(share, conditions.maxShare)) ->
      CompetitiveSkipReason.SHARE

    else -> null
  }

  private fun CompetitiveRule.runsAt(now: Long): Boolean =
    (startsAt == null || now >= startsAt) && (endsAt == null || now < endsAt)

  private fun CompetitiveRule.isFor(country: String): Boolean {
    if (includedGeos.isEmpty() && excludedGeos.isEmpty()) return true
    // A list was written for a reason, and an unknown country may be the one it is about
    if (country == AdGeoProvider.UNKNOWN_GEO) return false
    val code = country.uppercase(Locale.ROOT)
    return code !in excludedGeos && (includedGeos.isEmpty() || code in includedGeos)
  }

  private fun CompetitiveRule.answersTo(trigger: CompetitiveTrigger): Boolean = when (trigger) {
    is CompetitiveTrigger.Search -> terms.any { CompetitiveAdMatcher.matches(it, trigger.query) }
    is CompetitiveTrigger.Page -> CompetitiveAdMatcher.matchesPackage(this, trigger.packageName)
  }

  // Salted with the rule, so that the phones left out of one are not left out of all
  private fun CompetitiveRule.reaches(installationId: String?, share: Int): Boolean = when {
    share <= 0 -> false
    share >= BUCKETS -> true
    installationId.isNullOrBlank() -> false
    else -> ("$id:$installationId".hashCode() and Int.MAX_VALUE) % BUCKETS < share
  }
}
