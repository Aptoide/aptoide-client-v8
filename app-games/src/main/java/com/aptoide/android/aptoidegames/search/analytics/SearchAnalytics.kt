package com.aptoide.android.aptoidegames.search.analytics

import cm.aptoide.pt.feature_apps.data.App
import com.aptoide.android.aptoidegames.analytics.BIAnalytics
import com.aptoide.android.aptoidegames.analytics.GenericAnalytics
import com.aptoide.android.aptoidegames.analytics.dto.SearchMeta
import com.aptoide.android.aptoidegames.analytics.toBIParameters
import com.aptoide.android.aptoidegames.analytics.toGenericParameters

class SearchAnalytics(
  private val biAnalytics: BIAnalytics,
  private val genericAnalytics: GenericAnalytics,
) {

  fun sendSearchEvent(
    searchMeta: SearchMeta,
    searchTermPosition: Int? = null,
  ) {
    genericAnalytics.logEvent(
      name = "search_made",
      params = searchMeta.toGenericParameters()
    )
    biAnalytics.logEvent(
      name = "Search",
      searchMeta.toBIParameters(searchTermPosition)
    )
  }

  fun sendSearchResultClickEvent(
    app: App,
    position: Int,
    searchMeta: SearchMeta?,
    dominantMatch: Boolean? = null,
    serverPosition: Int? = null,
  ) {
    biAnalytics.logEvent(
      name = "Search_Result_Click",
      params = app.toBIParameters(
        aabTypes = "no_info",
        P_POSITION to position,
      ) + searchMeta.toBIParameters(null) +
        resultPlaceParameters(dominantMatch, serverPosition),
    )
  }

  fun sendEmptySearchResultClickEvent(
    searchMeta: SearchMeta,
  ) {
    biAnalytics.logEvent(
      name = "Search_Result_Click",
      params = mapOf(P_POSITION to "empty") + searchMeta.toBIParameters(null)
    )
  }

  companion object {
    private const val P_POSITION = "position"
  }
}

/**
 * What a click on a result says beyond its place on screen: whether the search had a
 * dominant match, and the place the server gave the result. Nothing where neither was
 * looked for.
 */
internal fun resultPlaceParameters(
  dominantMatch: Boolean?,
  serverPosition: Int?,
): Map<String, Any> = listOfNotNull(
  dominantMatch?.let { P_DOMINANT_MATCH to it },
  serverPosition?.let { P_SERVER_POSITION to it },
).toMap()

private const val P_DOMINANT_MATCH = "dominant_match"
private const val P_SERVER_POSITION = "server_position"
