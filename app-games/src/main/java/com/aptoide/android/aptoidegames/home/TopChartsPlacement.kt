package com.aptoide.android.aptoidegames.home

import com.aptoide.android.aptoidegames.analytics.dto.BundleMeta

/**
 * The name downloads that start in the Top Charts tab are reported under: the BI's `tag` and
 * Firebase's `section_id`. Without it they counted as a placement with no name.
 *
 * Reports are read by these names. Changing one orphans the data gathered under it.
 */
internal val TOP_CHARTS_META = BundleMeta(tag = "top-charts", bundleSource = "app")

/**
 * The `utm_content` of a download that starts in the Top Charts tab. It says "tab" so that it
 * is never the name of a row of the home, which are "home-" followed by the row's own name.
 */
internal const val TOP_CHARTS_UTM_CONTENT = "home-tab-top-charts"
