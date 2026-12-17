package com.aptoide.android.aptoidegames.home.analytics

import com.aptoide.android.aptoidegames.analytics.BIAnalytics
import com.aptoide.android.aptoidegames.analytics.GenericAnalytics
import com.aptoide.android.aptoidegames.analytics.GenericAnalytics.Companion.P_NAME
import com.aptoide.android.aptoidegames.analytics.UserProperty
import com.aptoide.android.aptoidegames.analytics.dto.AnalyticsUIContext
import com.aptoide.android.aptoidegames.analytics.toGenericParameters

class HomeAnalytics(
  private val genericAnalytics: GenericAnalytics,
  private val biAnalytics: BIAnalytics,
) {

  fun setECVideoFlagProperty(variant: String) =
    biAnalytics.setUserProperties(UserProperty("ab_test_ec_videos_jan_29", variant))

  fun sendECVideosFlagReady() =
    genericAnalytics.logEvent("ec_videos_flag_ready", params = emptyMap())

  fun sendHomeTabClick(tab: String) =
    genericAnalytics.logEvent("home_tab_clicked", params = mapOf(P_NAME to tab))

  /**
   * An icon of the Editor's Choice strip was tapped and made its pick the highlight: the pick
   * at [position] of the row, first = 0.
   */
  fun sendEditorsChoiceStripClick(
    position: Int,
    analyticsContext: AnalyticsUIContext,
  ) = genericAnalytics.logEvent(
    name = "editors_choice_strip_clicked",
    params = analyticsContext.copy(itemPosition = position).toGenericParameters()
  )
}
