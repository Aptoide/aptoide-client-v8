package com.aptoide.android.aptoidegames.home

import androidx.annotation.StringRes
import cm.aptoide.pt.feature_apps.data.App
import cm.aptoide.pt.feature_categories.domain.Category
import cm.aptoide.pt.feature_categories.domain.categorySlug
import com.aptoide.android.aptoidegames.R
import com.aptoide.android.aptoidegames.analytics.dto.BundleMeta

/** The arm of [topCharts] that hides installed apps, crowns the first three and has chips. */
internal const val PODIUM = "podium"

/** Where Top Charts is, as its exposure reports it. */
internal const val TOP_CHARTS_SURFACE = "top_charts"

/** The chip that shows the whole chart, as the tab does without chips. */
internal const val ALL_FILTER = "all"

/** How many apps the podium crowns. */
internal const val PODIUM_SIZE = 3

// Above this text size three cards side by side cut their names and buttons
private const val PODIUM_MAX_FONT_SCALE = 1.3f

/**
 * A chip of the podium arm: the whole chart when [category] is null, else the apps of that
 * category. It is named by [title] when the server names it, else by [titleRes].
 */
internal data class ChartFilter(
  val id: String,
  val category: String?,
  val title: String? = null,
  @StringRes val titleRes: Int? = null,
)

/** The chip for the whole chart. */
internal val allFilter = ChartFilter(
  id = ALL_FILTER,
  category = null,
  titleRes = R.string.top_charts_filter_all,
)

/** The chips of an app that filters by genre: the whole chart, then each of [genres]. */
internal fun genreFilters(genres: List<Category>): List<ChartFilter> =
  listOf(allFilter) + genres.map { ChartFilter(id = it.name, category = it.name, title = it.title) }

/**
 * The chip shown as picked: the one the user [picked], else the whole chart. An id that is no
 * longer among the chips, as after the genres are read again, counts as none.
 */
internal fun List<ChartFilter>.selected(picked: String?): ChartFilter =
  find { it.id == picked } ?: first()

/** What a chip asks the catalog for. */
internal sealed interface ChartRequest {
  /** The whole chart, in the order the tab is configured with. */
  data class Sorted(val sort: String) : ChartRequest

  /** The apps of a category, in the order a category lists them: by downloads. */
  data class Category(val name: String) : ChartRequest
}

internal fun ChartFilter.request(sort: String): ChartRequest =
  category?.let(ChartRequest::Category) ?: ChartRequest.Sorted(sort)

/**
 * The placement a download under this chip reports: Top Charts' own for the whole chart, and
 * that name followed by the chip's for the others, so that all of them read as Top Charts. A
 * genre is named by its slug there, as before the parent joined its name.
 */
internal fun ChartFilter.placement(): BundleMeta =
  category
    ?.let { TOP_CHARTS_META.copy(tag = "${TOP_CHARTS_META.tag}-${categorySlug(id)}") }
    ?: TOP_CHARTS_META

/** An app with the place it is shown at, from 1. Its position in reports is one less. */
internal data class RankedApp(val rank: Int, val app: App) {
  val position: Int get() = rank - 1
}

/**
 * A chart as the podium arm shows it.
 *
 * @param podium the first three apps shown, in rank order, or none when there is no podium.
 * @param rows the apps shown under it.
 * @param installedCount how many apps of the chart are on the phone, shown or not. An app the
 * chart lists twice is one app.
 * @param hiding whether those apps are left out of [podium] and [rows].
 */
internal data class VisibleChart(
  val podium: List<RankedApp>,
  val rows: List<RankedApp>,
  val installedCount: Int,
  val hiding: Boolean,
) {
  val size: Int get() = podium.size + rows.size
}

/**
 * This chart as the podium arm shows it to a user with the [installed] packages on the phone.
 * Installed apps are left out unless the user asked to see them ([showInstalled]), and the
 * ranks are counted over the apps shown. The first three are the podium when there are three
 * and the screen fits it ([podiumFits]); otherwise every app is a row.
 */
internal fun List<App>.visibleChart(
  installed: Set<String>,
  showInstalled: Boolean,
  podiumFits: Boolean = true,
): VisibleChart {
  val installedCount = mapTo(HashSet()) { it.packageName }.count { it in installed }
  val shown = if (showInstalled) this else filterNot { it.packageName in installed }
  val ranked = shown.mapIndexed { index, app -> RankedApp(rank = index + 1, app = app) }
  val crowned = if (podiumFits && ranked.size >= PODIUM_SIZE) PODIUM_SIZE else 0
  return VisibleChart(
    podium = ranked.take(crowned),
    rows = ranked.drop(crowned),
    installedCount = installedCount,
    hiding = !showInstalled && installedCount > 0,
  )
}

/** The podium as it is drawn: the first in the middle, the second before it, the third after. */
internal fun List<RankedApp>.inPodiumOrder(): List<RankedApp> =
  if (size == PODIUM_SIZE) listOf(this[1], this[0], this[2]) else this

/** Whether three cards side by side stay readable at this text size. */
internal fun podiumFits(fontScale: Float): Boolean = fontScale <= PODIUM_MAX_FONT_SCALE
