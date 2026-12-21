package com.aptoide.android.aptoidegames.home.analytics

import cm.aptoide.pt.feature_categories.domain.categorySlug
import com.aptoide.android.aptoidegames.analytics.GenericAnalytics
import com.aptoide.android.aptoidegames.analytics.GenericAnalytics.Companion.P_CATEGORY
import com.aptoide.android.aptoidegames.analytics.GenericAnalytics.Companion.P_NAME
import com.aptoide.android.aptoidegames.analytics.dto.AnalyticsUIContext
import com.aptoide.android.aptoidegames.analytics.dto.BundleMeta
import com.aptoide.android.aptoidegames.analytics.toGenericParameters

class HomeAnalytics(
  private val genericAnalytics: GenericAnalytics,
) {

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

  /** A chip of Top Charts was picked: which one ([filter]) and where it stands in the row. */
  fun sendTopChartsFilterClick(
    filter: String,
    position: Int,
    analyticsContext: AnalyticsUIContext,
  ) = genericAnalytics.logEvent(
    name = "top_charts_filter_clicked",
    params = analyticsContext.copy(itemPosition = position)
      .toGenericParameters(P_CATEGORY to categorySlug(filter))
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

  /**
   * A chip of the genre module was chosen by the user: its [genre], the genre row it stands
   * for ([row], told as the section, as a tap on that row is) and its place among the chips.
   */
  fun sendGenreChipClick(
    genre: String,
    row: BundleMeta,
    position: Int,
    analyticsContext: AnalyticsUIContext,
  ) = genericAnalytics.logEvent(
    name = "genre_chip_clicked",
    params = analyticsContext.copy(bundleMeta = row, itemPosition = position)
      .toGenericParameters(P_GENRE to genre)
  )

  companion object {
    internal const val P_ACTION = "action"
    internal const val P_COUNT = "count"
    internal const val P_GENRE = "genre"
  }
}
