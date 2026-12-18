package com.aptoide.android.aptoidegames.home.analytics

import com.aptoide.android.aptoidegames.analytics.BIAnalytics
import com.aptoide.android.aptoidegames.analytics.GenericAnalytics
import com.aptoide.android.aptoidegames.analytics.GenericAnalytics.Companion.P_CATEGORY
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

  /** A chip of Top Charts was picked: which one ([filter]) and where it stands in the row. */
  fun sendTopChartsFilterClick(
    filter: String,
    position: Int,
    analyticsContext: AnalyticsUIContext,
  ) = genericAnalytics.logEvent(
    name = "top_charts_filter_clicked",
    params = analyticsContext.copy(itemPosition = position)
      .toGenericParameters(P_CATEGORY to filter)
  )

  /**
   * The apps already on the phone were brought back to Top Charts ([shown]) or left out
   * again: [count] of them.
   */
  fun sendTopChartsInstalledToggle(
    shown: Boolean,
    count: Int,
    analyticsContext: AnalyticsUIContext,
  ) = genericAnalytics.logEvent(
    name = "top_charts_installed_toggled",
    params = analyticsContext.toGenericParameters(
      P_ACTION to if (shown) "show" else "hide",
      P_COUNT to count,
    )
  )

  companion object {
    internal const val P_ACTION = "action"
    internal const val P_COUNT = "count"
  }
}
