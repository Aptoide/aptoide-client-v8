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

/**
 * The apps shown while typing, and the text they were found for, spaces around it aside: not
 * always the text on screen, since they stay while the apps of a newer text are on their way.
 */
internal data class TypedApps(val foundFor: String, val apps: List<App>)

/** No app to show: none found, none looked for. */
internal val NoTypedApps = TypedApps(foundFor = "", apps = emptyList())

/**
 * What is shown of these apps while [typed] is on screen. Those [carriedOver] from before the
 * screen was shown again with another text are not, until they are the ones of the text on
 * screen: they belong to a search the user has left.
 */
internal fun TypedApps.shownFor(typed: String, carriedOver: TypedApps?): TypedApps =
  if (this === carriedOver && foundFor != typed.trim()) NoTypedApps else this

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
 * The search an app found while typing is reported under: what is [typed] on screen, as typed,
 * and the text the app was [foundFor], which is the search that found it, with the type of a
 * picked suggestion, which is what the user would have picked to see it among the results.
 * The two differ while the apps of a newer text are on their way.
 */
internal fun typedAppSearchMeta(typed: String, foundFor: String): SearchMeta = SearchMeta(
  insertedKeyword = typed,
  searchKeyword = foundFor,
  searchType = SearchType.AUTO_COMPLETE.type,
)

/** What the app at [index] of those [foundFor] a text reports, installed or opened. */
internal fun AnalyticsUIContext.forTypedApp(
  index: Int,
  typed: String,
  foundFor: String,
): AnalyticsUIContext =
  copy(searchMeta = typedAppSearchMeta(typed, foundFor), itemPosition = index)

/** The page of the app at [index] of those [foundFor] a text: its place, and that search. */
internal fun typedAppRoute(app: App, index: Int, typed: String, foundFor: String): String =
  buildAppViewRoute(app)
    .withItemPosition(index)
    .withSearchMeta(typedAppSearchMeta(typed, foundFor))

/**
 * A tap on the app at [index] of those [foundFor] a text: reported as a tap on a promoted app,
 * at its place and with that search, and its page opened. No search event is sent: no search
 * was made.
 */
internal fun openTypedApp(
  app: App,
  index: Int,
  typed: String,
  foundFor: String,
  analyticsContext: AnalyticsUIContext,
  bundleAnalytics: BundleAnalytics,
  navigate: (String) -> Unit,
) {
  bundleAnalytics.sendAppPromoClick(
    app = app,
    analyticsContext = analyticsContext.forTypedApp(index, typed, foundFor),
  )
  navigate(typedAppRoute(app, index, typed, foundFor))
}
