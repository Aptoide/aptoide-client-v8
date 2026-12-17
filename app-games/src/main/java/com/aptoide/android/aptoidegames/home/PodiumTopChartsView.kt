package com.aptoide.android.aptoidegames.home

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CollectionInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.collectionInfo
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import cm.aptoide.pt.extensions.PreviewDark
import cm.aptoide.pt.extensions.runPreviewable
import cm.aptoide.pt.feature_apps.data.randomApp
import cm.aptoide.pt.feature_apps.presentation.AppsListUiState
import cm.aptoide.pt.feature_apps.presentation.appsBySortType
import cm.aptoide.pt.feature_apps.presentation.categoryApps
import cm.aptoide.pt.feature_campaigns.toAptoideMMPCampaign
import com.aptoide.android.aptoidegames.R
import com.aptoide.android.aptoidegames.ads.native_ads.NativeAdListCard
import com.aptoide.android.aptoidegames.ads.native_ads.NativeAdListPlan
import com.aptoide.android.aptoidegames.ads.native_ads.NativeAdListSlotEffect
import com.aptoide.android.aptoidegames.ads.native_ads.NativeAdPlacement
import com.aptoide.android.aptoidegames.ads.native_ads.NativeAdUiState
import com.aptoide.android.aptoidegames.ads.native_ads.TopChartsNativeAdViewModel
import com.aptoide.android.aptoidegames.ads.native_ads.itemsWithNativeAd
import com.aptoide.android.aptoidegames.ads.native_ads.rememberTopChartsNativeAd
import com.aptoide.android.aptoidegames.analytics.presentation.AnalyticsContext
import com.aptoide.android.aptoidegames.analytics.presentation.OverrideAnalyticsBundleMeta
import com.aptoide.android.aptoidegames.analytics.presentation.withItemPosition
import com.aptoide.android.aptoidegames.appview.buildAppViewRoute
import com.aptoide.android.aptoidegames.drawables.icons.getBonusIconRight
import com.aptoide.android.aptoidegames.error_views.EmptyView
import com.aptoide.android.aptoidegames.error_views.GenericErrorView
import com.aptoide.android.aptoidegames.error_views.NoConnectionView
import com.aptoide.android.aptoidegames.feature_apps.presentation.rememberBundleAnalytics
import com.aptoide.android.aptoidegames.installer.presentation.AppIconWProgress
import com.aptoide.android.aptoidegames.installer.presentation.InstallViewShort
import com.aptoide.android.aptoidegames.installer.presentation.ProgressText
import com.aptoide.android.aptoidegames.mmp.UTMContext
import com.aptoide.android.aptoidegames.theme.AGTypography
import com.aptoide.android.aptoidegames.theme.AptoideTheme
import com.aptoide.android.aptoidegames.theme.CardShape
import com.aptoide.android.aptoidegames.theme.ChipShape
import com.aptoide.android.aptoidegames.theme.FixedColors
import com.aptoide.android.aptoidegames.theme.Palette
import java.text.NumberFormat
import java.util.UUID

// Keeps a category's list under a chip apart from the same category's list on its own screen
private const val TOP_CHARTS_SALT = "topCharts"

private val CHIP_TOUCH_HEIGHT = 48.dp
private val PODIUM_BUTTON_HEIGHT = 32.dp
private val PODIUM_ICON_SIZE = 64.dp
private val PODIUM_FIRST_ICON_SIZE = 72.dp
private val CHIP_HEIGHT = 32.dp
// The line is a button: it takes the height a finger needs
private val INSTALLED_LINE_HEIGHT = 48.dp
private val CHIP_MIN_WIDTH = 48.dp
// Two lines of the name and one of the rating, in the type they are set in
private val PODIUM_TEXT_LINES = 42.sp

/**
 * Top Charts with a podium: chips to filter the chart, the apps already on the phone left out
 * with a line that says so and brings them back, the first three shown as cards and the rest
 * as today's rows.
 *
 * @param sort the order the tab is configured with, which the whole chart is read in.
 */
@Composable
internal fun PodiumTopChartsView(
  sort: String,
  navigate: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  val analyticsContext = AnalyticsContext.current
  val homeAnalytics = rememberHomeAnalytics()
  val filters = rememberTopChartsFilters()
  // What the user picked, kept through rotation and a trip to an app's page
  var picked by rememberSaveable { mutableStateOf<String?>(null) }
  var showInstalled by rememberSaveable { mutableStateOf(false) }
  val selected = filters.selected(picked = picked)
  val installed = rememberInstalledPackages()
  // One ad for the tab, whichever chip is picked, as the list without chips has one
  val nativeAd = rememberTopChartsNativeAd()

  Column(modifier = modifier.fillMaxSize()) {
    // The whole chart alone is no choice: the chips wait for something to choose from
    if (filters.size > 1) {
      FilterChips(
        filters = filters,
        selected = selected,
        onSelect = { index, filter ->
          if (filter.id != selected.id) {
            homeAnalytics.sendTopChartsFilterClick(
              filter = filter.id,
              position = index,
              analyticsContext = analyticsContext,
            )
            picked = filter.id
          }
        }
      )
    }
    // A chip's chart starts at its top each time it is picked; its apps are kept by a
    // ViewModel of its own, keyed by the chip's request, for as long as the screen lives
    key(selected.id) {
      OverrideAnalyticsBundleMeta(
        bundleMeta = selected.placement(),
        navigate = navigate,
      ) { navigateTo ->
        val (uiState, reload) = when (val request = selected.request(sort = sort)) {
          is ChartRequest.Sorted -> appsBySortType(sort = request.sort)
          is ChartRequest.Category -> categoryApps(
            categoryName = request.name,
            salt = TOP_CHARTS_SALT,
          )
        }
        FilteredChart(
          uiState = uiState,
          reload = reload,
          installed = installed,
          showInstalled = showInstalled,
          onToggleInstalled = { count ->
            showInstalled = !showInstalled
            homeAnalytics.sendTopChartsInstalledToggle(
              shown = showInstalled,
              count = count,
              analyticsContext = analyticsContext,
            )
          },
          nativeAd = nativeAd,
          navigate = navigateTo,
        )
      }
    }
  }
}

/**
 * The packages on the phone as they were when this visit to the tab began, or null while they
 * are read. Rotation, a trip to an app's page and a trip along the bottom bar are the same
 * visit, since the home keeps its place through them; picking another tab of the home ends it.
 */
@Composable
private fun rememberInstalledPackages(): Set<String>? = runPreviewable(
  preview = { emptySet() },
  real = {
    val visit = rememberSaveable { UUID.randomUUID().toString() }
    val provider = hiltViewModel<InstalledSnapshotProvider>()
    val installed by produceState(initialValue = provider.snapshot.known(visit), visit) {
      value = provider.snapshot.of(visit)
    }
    installed
  }
)

@Composable
private fun FilteredChart(
  uiState: AppsListUiState,
  reload: () -> Unit,
  installed: Set<String>?,
  showInstalled: Boolean,
  onToggleInstalled: (count: Int) -> Unit,
  nativeAd: TopChartsNativeAdViewModel?,
  navigate: (String) -> Unit,
) {
  when (uiState) {
    AppsListUiState.Loading -> LoadingView()
    AppsListUiState.NoConnection -> NoConnectionView(onRetryClick = reload)
    AppsListUiState.Error -> GenericErrorView(reload)
    AppsListUiState.Empty -> EmptyView(text = stringResource(R.string.empty_category_body))
    // Until the phone is read the chart is not shown, so that no app is drawn and then taken away
    is AppsListUiState.Idle -> if (installed == null) {
      LoadingView()
    } else {
      val fontScale = LocalDensity.current.fontScale
      val chart = remember(uiState.apps, installed, showInstalled, fontScale) {
        uiState.apps.visibleChart(
          installed = installed,
          showInstalled = showInstalled,
          podiumFits = podiumFits(fontScale = fontScale),
        )
      }
      PodiumChart(
        chart = chart,
        onToggleInstalled = { onToggleInstalled(chart.installedCount) },
        nativeAd = nativeAd,
        navigate = navigate,
      )
    }
  }
}

@Composable
private fun PodiumChart(
  chart: VisibleChart,
  onToggleInstalled: () -> Unit,
  nativeAd: TopChartsNativeAdViewModel?,
  navigate: (String) -> Unit,
) {
  val analyticsContext = AnalyticsContext.current
  val utmContext = UTMContext.current
  val bundleAnalytics = rememberBundleAnalytics()
  val nativeAdState = nativeAd?.uiState?.collectAsState()?.value ?: NativeAdUiState.Hidden
  val listState = rememberLazyListState()
  val showsLine = chart.installedCount > 0
  val showsPodium = chart.podium.isNotEmpty()
  val showsHead = showsLine || showsPodium
  if (nativeAd != null) {
    NativeAdListSlotEffect(
      viewModel = nativeAd,
      itemCount = chart.size,
      listState = listState,
      organicBefore = chart.podium.size,
      itemsBefore = if (showsHead) 1 else 0,
    )
  }
  val rowKeys = remember(chart.rows) {
    NativeAdListPlan.uniqueKeys(chart.rows.map { it.app.packageName })
  }
  val open: (RankedApp) -> Unit = { ranked ->
    ranked.app.campaigns?.toAptoideMMPCampaign()?.sendClickEvent(utmContext)
    bundleAnalytics.sendAppPromoClick(
      app = ranked.app,
      analyticsContext = analyticsContext.copy(itemPosition = ranked.position)
    )
    navigate(buildAppViewRoute(ranked.app).withItemPosition(ranked.position))
  }

  LazyColumn(
    state = listState,
    modifier = Modifier
      .fillMaxSize()
      // What a screen reader counts is what the list holds: the podium is one of its items
      .semantics {
        collectionInfo = CollectionInfo(chart.rows.size + if (showsHead) 1 else 0, 1)
      },
    verticalArrangement = Arrangement.spacedBy(32.dp),
    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp)
  ) {
    if (showsHead) {
      // One item, so that the line sits close to the podium it speaks of
      item(key = "chart_head", contentType = "chart_head") {
        Column {
          if (showsLine) {
            InstalledLine(
              count = chart.installedCount,
              hiding = chart.hiding,
              onToggle = onToggleInstalled,
            )
          }
          if (showsPodium) {
            Podium(apps = chart.podium, onOpen = open)
          }
        }
      }
    }
    if (chart.size == 0) {
      item(key = "all_installed", contentType = "all_installed") {
        Text(
          text = stringResource(R.string.top_charts_all_installed_body),
          modifier = Modifier
            .fillMaxWidth()
            .padding(top = 16.dp),
          style = AGTypography.DescriptionGames,
          color = Palette.GreyLight,
          textAlign = TextAlign.Center,
        )
      }
    }
    itemsWithNativeAd(
      items = chart.rows,
      nativeAd = nativeAdState,
      placement = NativeAdPlacement.TOP_CHARTS,
      key = { index: Int, _: RankedApp -> rowKeys[index] },
      organicBefore = chart.podium.size,
      adContent = { loaded ->
        if (nativeAd != null) {
          NativeAdListCard(
            ad = loaded.ad,
            template = nativeAd.placement.template,
            onRender = nativeAd::render,
          )
        }
      },
    ) { _, ranked ->
      ChartsAppItem(
        app = ranked.app,
        rank = ranked.rank,
        onClick = { open(ranked) },
      ) {
        InstallViewShort(ranked.app, onNavigateToAppView = { open(ranked) })
      }
    }
  }
}

@Composable
private fun FilterChips(
  filters: List<ChartFilter>,
  selected: ChartFilter,
  onSelect: (Int, ChartFilter) -> Unit,
) {
  LazyRow(
    modifier = Modifier
      .fillMaxWidth()
      .semantics { collectionInfo = CollectionInfo(1, filters.size) },
    horizontalArrangement = Arrangement.spacedBy(8.dp),
    contentPadding = PaddingValues(horizontal = 16.dp),
  ) {
    itemsIndexed(filters, key = { _, filter -> filter.id }) { index, filter ->
      FilterChip(
        title = filter.title ?: filter.titleRes?.let { stringResource(it) } ?: filter.id,
        selected = filter.id == selected.id,
        onClick = { onSelect(index, filter) },
      )
    }
  }
}

@Composable
private fun FilterChip(
  title: String,
  selected: Boolean,
  onClick: () -> Unit,
) {
  // The whole height is the touch target; the chip is drawn inside it
  Box(
    modifier = Modifier
      .heightIn(min = CHIP_TOUCH_HEIGHT)
      .selectable(selected = selected, role = Role.Tab, onClick = onClick),
    contentAlignment = Alignment.Center,
  ) {
    Box(
      modifier = Modifier
        .heightIn(min = CHIP_HEIGHT)
        .widthIn(min = CHIP_MIN_WIDTH)
        .clip(ChipShape)
        .then(
          if (selected) {
            Modifier.background(Palette.Primary)
          } else {
            Modifier.border(width = 1.dp, color = Palette.Grey, shape = ChipShape)
          }
        )
        .padding(horizontal = 16.dp),
      contentAlignment = Alignment.Center,
    ) {
      Text(
        text = title,
        style = AGTypography.InputsS,
        // On the brand colour the text is the buttons' own; elsewhere it follows the theme
        color = if (selected) FixedColors.Dark else Palette.White,
        maxLines = 1,
      )
    }
  }
}

@Composable
private fun InstalledLine(
  count: Int,
  hiding: Boolean,
  onToggle: () -> Unit,
) {
  val locale = LocalConfiguration.current.locales[0]
  val formatted = remember(count, locale) { NumberFormat.getIntegerInstance(locale).format(count) }
  // The sentence and its action are one button: the word alone is too small to aim at
  Box(modifier = Modifier.fillMaxWidth()) {
    Box(
      modifier = Modifier
        .heightIn(min = INSTALLED_LINE_HEIGHT)
        .clickable(role = Role.Button, onClick = onToggle),
      contentAlignment = Alignment.CenterStart,
    ) {
      // The two sizes of type share a baseline; the pair is centred in the button's height
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
          text = pluralStringResource(
            if (hiding) R.plurals.top_charts_installed_hidden
            else R.plurals.top_charts_installed_shown,
            count,
            formatted,
          ),
          modifier = Modifier
            .weight(1f, fill = false)
            .alignByBaseline(),
          style = AGTypography.InputsXSRegular,
          color = Palette.GreyLight,
        )
        Text(
          text = stringResource(
            if (hiding) R.string.top_charts_installed_show
            else R.string.top_charts_installed_hide
          ),
          modifier = Modifier.alignByBaseline(),
          style = AGTypography.InputsXS,
          color = Palette.Primary,
          maxLines = 1,
        )
      }
    }
  }
}

/** The first three of the chart, the first in the middle and a little taller than the other two. */
@Composable
private fun Podium(
  apps: List<RankedApp>,
  onOpen: (RankedApp) -> Unit,
) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .semantics { isTraversalGroup = true },
    horizontalArrangement = Arrangement.spacedBy(8.dp),
    verticalAlignment = Alignment.Bottom,
  ) {
    apps.inPodiumOrder().forEach { ranked ->
      PodiumCard(
        ranked = ranked,
        onClick = { onOpen(ranked) },
        // Read in rank order, whatever the order they are drawn in
        modifier = Modifier
          .weight(1f)
          .semantics { traversalIndex = ranked.rank.toFloat() },
      )
    }
  }
}

@Composable
private fun PodiumCard(
  ranked: RankedApp,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val app = ranked.app
  val first = ranked.rank == 1
  // The first has the larger icon, so its card is the taller one; the three stand on one line
  Box(
    modifier = modifier
      .clip(CardShape)
      .background(Palette.GreyDark)
      .then(
        if (first) Modifier.border(width = 2.dp, color = Palette.Primary, shape = CardShape)
        else Modifier
      )
      .clickable(onClick = onClick),
  ) {
    Text(
      text = ranked.rank.toString(),
      modifier = Modifier.padding(start = 6.dp, top = 8.dp),
      style = AGTypography.InputsL,
      color = Palette.Primary,
      maxLines = 1,
    )
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 8.dp, vertical = 12.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Box(contentAlignment = Alignment.TopEnd) {
        AppIconWProgress(
          app = app,
          contentDescription = null,
          modifier = Modifier.size(if (first) PODIUM_FIRST_ICON_SIZE else PODIUM_ICON_SIZE),
        )
        if (app.isAppCoins) {
          Image(
            imageVector = getBonusIconRight(
              iconColor = Palette.Primary,
              outlineColor = FixedColors.Dark,
              backgroundColor = Palette.Secondary
            ),
            contentDescription = null,
            modifier = Modifier.size(32.dp),
          )
        }
      }
      // A fixed height, so that the buttons of the three cards stand on one line whether a
      // name takes one line or two; what is left over falls above the button
      Column(
        modifier = Modifier.height(with(LocalDensity.current) { PODIUM_TEXT_LINES.toDp() } + 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        Text(
          text = app.name,
          style = AGTypography.InputsS,
          color = Palette.White,
          textAlign = TextAlign.Center,
          overflow = TextOverflow.Ellipsis,
          maxLines = 2,
        )
        ProgressText(app = app)
      }
      // The button gives its place to the progress while an app installs: the place is kept
      Box(
        modifier = Modifier.height(PODIUM_BUTTON_HEIGHT),
        contentAlignment = Alignment.Center,
      ) {
        InstallViewShort(app, onNavigateToAppView = onClick)
      }
    }
  }
}

@PreviewDark
@Composable
private fun PodiumChartPreview() {
  AptoideTheme {
    PodiumChart(
      chart = List(6) { randomApp }.visibleChart(installed = emptySet(), showInstalled = false)
        .copy(installedCount = 9, hiding = true),
      onToggleInstalled = {},
      nativeAd = null,
      navigate = {},
    )
  }
}
