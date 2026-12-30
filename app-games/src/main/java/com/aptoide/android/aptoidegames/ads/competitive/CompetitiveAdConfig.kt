package com.aptoide.android.aptoidegames.ads.competitive

import cm.aptoide.pt.feature_flags.domain.FeatureFlags

/**
 * The arm of [competitiveAd][com.aptoide.android.aptoidegames.experiments.competitiveAd] with
 * the card. The other arm, the control, is the ad the screen has today.
 */
internal const val COMPETITIVE_CARD_ARM = "card"

internal fun showsCompetitiveCard(arm: String): Boolean = arm == COMPETITIVE_CARD_ARM

/**
 * What the store's remote config says of the card besides who is in the test, which is the
 * experiment's own key.
 */
internal object CompetitiveAdConfig {

  const val MAX_SHARE_KEY = "competitive_ad_max_share"
  private const val DEFAULT_MAX_SHARE = 100

  /** The ceiling the store puts on the share of any rule, a percentage. */
  suspend fun maxShare(featureFlags: FeatureFlags): Int =
    featureFlags.getInt(MAX_SHARE_KEY, DEFAULT_MAX_SHARE).coerceIn(0, DEFAULT_MAX_SHARE)
}
