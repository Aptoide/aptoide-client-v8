package com.aptoide.android.aptoidegames.search.presentation

import cm.aptoide.pt.feature_apps.data.App
import com.aptoide.android.aptoidegames.analytics.dto.AnalyticsUIContext
import com.aptoide.android.aptoidegames.analytics.dto.BundleMeta
import com.aptoide.android.aptoidegames.analytics.dto.SearchMeta
import com.aptoide.android.aptoidegames.analytics.presentation.withItemPosition
import com.aptoide.android.aptoidegames.analytics.presentation.withSearchMeta
import com.aptoide.android.aptoidegames.appview.buildAppViewRoute
import com.aptoide.android.aptoidegames.feature_apps.analytics.BundleAnalytics
import com.aptoide.android.aptoidegames.search.SearchType

/**
 * The arm of [searchTyping][com.aptoide.android.aptoidegames.experiments.searchTyping] with
 * apps.
 */
internal const val SEARCH_TYPING_APPS = "apps"

/** Where the screen shown while typing is, as its exposure is reported. */
internal const val SEARCH_TYPING_SURFACE = "search_typing"

/** The most apps shown for what is typed. */
internal const val TYPED_APPS_MAX = 3

/** How many characters, spaces around them aside, are typed before apps are looked for. */
internal const val TYPED_APPS_MIN_LENGTH = 3

/** How long the typing must pause, in milliseconds, before apps are looked for. */
internal const val TYPED_APPS_WAIT_MILLIS = 300L

/** The placement of the apps shown while typing, which is what an install from them is under. */
internal val TYPED_APPS_META = BundleMeta(tag = "search-typing", bundleSource = "app")

/** The UTM content of the apps shown while typing. */
internal const val TYPED_APPS_UTM_CONTENT = "search-typing"

/** Whether [arm] is the one with apps: any other, an unknown one too, is today's screen. */
internal fun showsTypedApps(arm: String): Boolean = arm == SEARCH_TYPING_APPS

/** Whether [typed] is long enough for apps to be looked for: spaces around it do not count. */
internal fun asksForApps(typed: String): Boolean =
  typed.trim().length >= TYPED_APPS_MIN_LENGTH

/** The apps to show of those found: the first [TYPED_APPS_MAX], in the order found. */
internal fun keptTypedApps(apps: List<App>): List<App> = apps.take(TYPED_APPS_MAX)

/**
 * Where [name] shows what is [typed]: the first place it holds it, whatever the case, or null
 * when it does not hold it or nothing is typed. Spaces around what is typed do not count.
 */
internal fun typedRange(name: String, typed: String): IntRange? {
  val text = typed.trim()
  if (text.isEmpty()) return null
  val start = name.indexOf(text, ignoreCase = true)
  return if (start < 0) null else start until start + text.length
}

/**
 * The search an app found for [typed] is reported under: what was typed, as typed and as
 * searched, with the type of a picked suggestion, which is what the user would have picked to
 * see it among the results.
 */
internal fun typedAppSearchMeta(typed: String): SearchMeta = SearchMeta(
  insertedKeyword = typed,
  searchKeyword = typed.trim(),
  searchType = SearchType.AUTO_COMPLETE.type,
)

/** What the app at [index] of those found for [typed] reports, installed or opened. */
internal fun AnalyticsUIContext.forTypedApp(index: Int, typed: String): AnalyticsUIContext =
  copy(searchMeta = typedAppSearchMeta(typed), itemPosition = index)

/** The page of the app at [index] of those found for [typed]: its place, and that search. */
internal fun typedAppRoute(app: App, index: Int, typed: String): String =
  buildAppViewRoute(app).withItemPosition(index).withSearchMeta(typedAppSearchMeta(typed))

/**
 * A tap on the app at [index] of those found for [typed]: reported as a tap on a promoted app,
 * at its place and with that search, and its page opened. No search event is sent: no search
 * was made.
 */
internal fun openTypedApp(
  app: App,
  index: Int,
  typed: String,
  analyticsContext: AnalyticsUIContext,
  bundleAnalytics: BundleAnalytics,
  navigate: (String) -> Unit,
) {
  bundleAnalytics.sendAppPromoClick(
    app = app,
    analyticsContext = analyticsContext.forTypedApp(index, typed),
  )
  navigate(typedAppRoute(app, index, typed))
}
