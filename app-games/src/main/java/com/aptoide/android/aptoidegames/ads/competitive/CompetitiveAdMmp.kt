package com.aptoide.android.aptoidegames.ads.competitive

import cm.aptoide.pt.feature_campaigns.AptoideMMPCampaign
import cm.aptoide.pt.feature_campaigns.Campaign
import cm.aptoide.pt.feature_campaigns.UTMInfo
import cm.aptoide.pt.feature_campaigns.toAptoideMMPCampaign

/**
 * What the installs and the clicks of the card say of where they came from. All five are told
 * here: a page opened by a link from outside has values of its own, and the card must not
 * take them as its own.
 */
internal val CompetitiveAd.utmInfo: UTMInfo
  get() = UTMInfo(
    utmSource = "aptoide",
    utmMedium = "competitive",
    utmCampaign = rule.campaign,
    utmContent = trigger.surface.tag,
    utmTerm = when (trigger) {
      is CompetitiveTrigger.Search -> trigger.query
      is CompetitiveTrigger.Page -> trigger.packageName
    },
    shouldSendClickEvents = true,
  )

/**
 * Tells the campaign of the promoted game what the card did. One action of the user is one
 * click: where the install flow tells it, the card does not. The download is always the
 * install flow's to tell.
 *
 * @param campaignOf the campaign that came with the game, null when it came with none: then
 *   there is nobody to tell.
 */
internal class CompetitiveAdMmp(
  private val campaignOf: (CompetitiveAd) -> Campaign? = { it.app.campaigns },
) {

  fun hasLinks(ad: CompetitiveAd): Boolean = campaignOf(ad) != null

  fun shown(ad: CompetitiveAd) {
    mmp(ad)?.sendImpressionEvent(ad.utmInfo, ad.app.packageName)
  }

  fun touched(ad: CompetitiveAd) {
    mmp(ad)?.sendClickEvent(ad.utmInfo)
  }

  /**
   * The install flow takes whatever starts on the page of an app as already clicked, by the
   * touch that opened the page. This page is the competitor's, so the card tells the click.
   */
  fun installStarted(ad: CompetitiveAd) {
    if (ad.trigger is CompetitiveTrigger.Page) touched(ad)
  }

  private fun mmp(ad: CompetitiveAd): AptoideMMPCampaign? =
    campaignOf(ad)?.toAptoideMMPCampaign()
}
