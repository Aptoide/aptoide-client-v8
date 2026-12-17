package com.aptoide.android.aptoidegames.support.analytics

import com.aptoide.android.aptoidegames.analytics.GenericAnalytics
import com.aptoide.android.aptoidegames.support.SupportCategory

class SupportAnalytics(
  private val genericAnalytics: GenericAnalytics,
) {

  /** @param restricted the message comes from an account Play & Earn has restricted. */
  fun sendFeedbackSent(category: SupportCategory, restricted: Boolean) =
    genericAnalytics.logEvent(
      name = "feedback_sent",
      params = mapOf(
        "feedback_type" to category.analyticsValue,
        "pae_restricted" to restricted.toString(),
      )
    )
}
