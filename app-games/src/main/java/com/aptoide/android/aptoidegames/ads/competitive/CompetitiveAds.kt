package com.aptoide.android.aptoidegames.ads.competitive

import cm.aptoide.pt.feature_apps.data.App
import cm.aptoide.pt.feature_apps.domain.AppOrigin
import com.aptoide.android.aptoidegames.ads.AdGeoProvider
import com.aptoide.android.aptoidegames.ads.competitive.data.CompetitiveAdsRepository
import com.aptoide.android.aptoidegames.ads.competitive.data.CompetitiveEventType
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import timber.log.Timber

/**
 * A card to show.
 *
 * @property app the promoted game as the store's catalogue has it: its name, its art and what
 *   is installed never come from the live-ops document.
 */
internal data class CompetitiveAd(
  val rule: CompetitiveRule,
  val trigger: CompetitiveTrigger,
  val app: App,
)

/**
 * The promoted game as the new services have it: only there does it bring its campaign, and
 * only there does every store of ours hold it.
 *
 * @param page reads it as its page will. A page still on the old service may not have the
 *   game, and touching the card would open an error: this then fails, and there is no card.
 * @param detail reads it from the new services.
 */
internal suspend fun promotedApp(
  page: suspend () -> App,
  detail: suspend () -> App,
): App {
  val opened = page()
  return if (opened.origin == AppOrigin.DEVICE_API) opened else detail()
}

/**
 * Decides what a screen shows and counts what comes of it. All it decides with is on the phone,
 * except the promoted game, which only the arm with the card looks for.
 *
 * @param maxShare the store's ceiling on the share of a rule.
 * @param awaitInstall returns once the install of a package ended: whether it is installed.
 * @param scope outlives the screens: an install ends long after the one it began on.
 */
internal class CompetitiveAds(
  private val repository: CompetitiveAdsRepository,
  private val analytics: CompetitiveAdAnalytics,
  private val mmp: CompetitiveAdMmp,
  private val maxShare: suspend () -> Int,
  private val geoProvider: AdGeoProvider,
  private val storeBuild: Int,
  private val clock: () -> Long,
  private val installationId: suspend () -> String?,
  private val isInstalled: (String) -> Boolean,
  private val awaitInstall: suspend (String) -> Boolean,
  private val findApp: suspend (String) -> App,
  private val scope: CoroutineScope,
) {

  // The install of each promoted game that is waited for, by its package
  private val installs = ConcurrentHashMap<String, Job>()

  /** Whether the screen counts for the A/B test: see [CompetitiveAdSelector.selectForTest]. */
  suspend fun isInTest(trigger: CompetitiveTrigger): Boolean = orElse(false) {
    val ruleset = repository.ruleset() ?: return@orElse false
    CompetitiveAdSelector.selectForTest(ruleset, trigger, conditions(ruleset))
      .logged() is CompetitiveDecision.Show
  }

  /** The card for [trigger], or null when there is none and the screen shows today's ad. */
  suspend fun cardFor(trigger: CompetitiveTrigger): CompetitiveAd? = orElse(null) {
    val ruleset = repository.ruleset() ?: return@orElse null
    val decision = CompetitiveAdSelector.select(ruleset, trigger, conditions(ruleset)).logged()
    val rule = (decision as? CompetitiveDecision.Show)?.rule ?: return@orElse null
    appOf(rule)?.let { CompetitiveAd(rule, trigger, it) }
  }

  // The reason alone: what was searched for or seen is not written anywhere
  private fun CompetitiveDecision.logged(): CompetitiveDecision = also {
    if (it is CompetitiveDecision.None) Timber.d("No competitive card: %s", it.reason)
  }

  /** The card of [ad] was seen. */
  fun shown(ad: CompetitiveAd) {
    mmp.shown(ad)
    analytics.sendImpression(ad.rule, ad.trigger, mmpLinks = mmp.hasLinks(ad))
    count(ad, CompetitiveEventType.IMPRESSION)
  }

  /** The card was touched, to open the page of the game. */
  fun touched(ad: CompetitiveAd) {
    mmp.touched(ad)
    analytics.sendClick(ad.rule, ad.trigger, CompetitiveTarget.CARD)
    count(ad, CompetitiveEventType.CLICK)
  }

  /** The install button of the card was touched: a click too, and the start of an install. */
  fun installStarted(ad: CompetitiveAd) {
    mmp.installStarted(ad)
    analytics.sendClick(ad.rule, ad.trigger, CompetitiveTarget.INSTALL)
    analytics.sendInstall(ad.rule, ad.trigger)
    count(ad, CompetitiveEventType.CLICK, CompetitiveEventType.INSTALL_STARTED)
    // A second touch takes the place of the first: it is one install that comes of both
    installs.put(ad.rule.promotedPackage, countInstall(ad))?.cancel()
  }

  private fun countInstall(ad: CompetitiveAd): Job = scope.launch {
    val installed = orElse(false) {
      withTimeoutOrNull(INSTALL_TIMEOUT) { awaitInstall(ad.rule.promotedPackage) }
    }
    if (installed == true) count(ad, CompetitiveEventType.INSTALL_COMPLETED)
  }

  // Not in the screen's own scope: it may send the counters, and the screen may be left by then
  private fun count(ad: CompetitiveAd, vararg types: CompetitiveEventType) {
    scope.launch {
      orElse(Unit) { types.forEach { repository.count(ad.rule, ad.trigger.surface, it) } }
    }
  }

  private suspend fun appOf(rule: CompetitiveRule): App? = withTimeoutOrNull(APP_TIMEOUT) {
    orElse(null) { findApp(rule.promotedPackage) }
  }

  /** What [block] gives, or [other]: an ad that fails must not take the screen with it. */
  private suspend fun <T> orElse(other: T, block: suspend () -> T): T = try {
    block()
  } catch (e: CancellationException) {
    throw e
  } catch (e: Exception) {
    Timber.w(e, "The competitive placement failed.")
    other
  }

  private suspend fun conditions(ruleset: CompetitiveRuleset): CompetitiveConditions {
    val impressions = repository.impressions()
    val ceiling = maxShare()
    return CompetitiveConditions(
      available = repository.isAvailable,
      maxShare = ceiling,
      country = geoProvider.geo(),
      storeBuild = storeBuild,
      now = clock(),
      // On a first launch the id can take a while: it is not waited for when no rule needs it
      installationId = if (ruleset.rules.any { minOf(it.share, ceiling) in 1..99 }) {
        installationId()
      } else {
        null
      },
      isInstalled = isInstalled,
      impressions = { impressions[it].orEmpty() },
    )
  }

  private companion object {
    const val APP_TIMEOUT = 2_000L
    val INSTALL_TIMEOUT = TimeUnit.HOURS.toMillis(1)
  }
}
