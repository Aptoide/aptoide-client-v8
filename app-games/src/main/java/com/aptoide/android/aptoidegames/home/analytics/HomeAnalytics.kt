package com.aptoide.android.aptoidegames.home.analytics

import com.aptoide.android.aptoidegames.analytics.GenericAnalytics
import com.aptoide.android.aptoidegames.analytics.GenericAnalytics.Companion.P_NAME

class HomeAnalytics(
  private val genericAnalytics: GenericAnalytics,
) {

  fun sendHomeTabClick(tab: String) =
    genericAnalytics.logEvent("home_tab_clicked", params = mapOf(P_NAME to tab))
}
