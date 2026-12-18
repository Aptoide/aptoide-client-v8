package com.aptoide.android.aptoidegames.home

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CollectionInfo
import androidx.compose.ui.semantics.collectionInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import cm.aptoide.pt.extensions.PreviewAll
import cm.aptoide.pt.feature_apps.data.App
import cm.aptoide.pt.feature_apps.data.randomApp
import cm.aptoide.pt.feature_apps.presentation.AppsListUiState
import cm.aptoide.pt.feature_campaigns.toAptoideMMPCampaign
import cm.aptoide.pt.feature_home.domain.Bundle
import cm.aptoide.pt.feature_home.domain.Type
import com.aptoide.android.aptoidegames.R
import com.aptoide.android.aptoidegames.analytics.presentation.AnalyticsContext
import com.aptoide.android.aptoidegames.drawables.icons.getBonusIconRight
import com.aptoide.android.aptoidegames.experiments.ExperimentSlot
import com.aptoide.android.aptoidegames.experiments.homeCollections
import com.aptoide.android.aptoidegames.feature_apps.presentation.AppsRowView
import com.aptoide.android.aptoidegames.feature_apps.presentation.rememberBundleAnalytics
import com.aptoide.android.aptoidegames.feature_apps.presentation.rememberBundleApps
import com.aptoide.android.aptoidegames.installer.presentation.AppIconWProgress
import com.aptoide.android.aptoidegames.installer.presentation.InstallViewShort
import com.aptoide.android.aptoidegames.mmp.UTMContext
import com.aptoide.android.aptoidegames.theme.AGTypography
import com.aptoide.android.aptoidegames.theme.AptoideTheme
import com.aptoide.android.aptoidegames.theme.FixedColors
import com.aptoide.android.aptoidegames.theme.Palette

/**
 * A themed row of the home in the slot of [homeCollections]. [row] draws today's row when
 * `grid` is false: in control, for a user outside the test and while the arm is read, so
 * nothing disappears meanwhile.
 */
@Composable
internal fun CollectionSlot(
  navigate: (String) -> Unit,
  row: @Composable (grid: Boolean, navigate: (String) -> Unit, modifier: Modifier) -> Unit,
) = ExperimentSlot(
  experiment = homeCollections,
  surface = COLLECTIONS_SURFACE,
  navigate = navigate,
  placeholder = { row(false, navigate, Modifier) },
) { arm, navigateTo, seen ->
  row(arm == COLLECTIONS_GRID, navigateTo, seen)
}

/**
 * The grid arm of a themed row: today's header, "See All" and spacing, with the apps as lines
 * of four, each with its name and its install button; of three where the button's widest
 * label in this language does not fit in a cell of four. A row of too few apps for a line is
 * today's row.
 *
 * [modifier] goes where today's row takes it, and counts in the same states: while the row
 * reads its apps and once it shows them, and not when it draws nothing.
 */
@Composable
internal fun CollectionGridBundle(
  bundle: Bundle,
  navigate: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  val uiState = rememberBundleApps(bundle)
  CollectionGridContent(
    bundle = bundle,
    uiState = uiState,
    navigate = navigate,
    modifier = modifier,
  )
}

@Composable
private fun CollectionGridContent(
  bundle: Bundle,
  uiState: AppsListUiState,
  navigate: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  Column(modifier = if (uiState.countsAsSeen()) modifier else Modifier) {
    when (uiState) {
      is AppsListUiState.Idle -> {
        BundleHeader(
          title = bundle.title,
          icon = bundle.bundleIcon,
          hasMoreAction = bundle.hasAppsListMoreAction,
          onClick = getSeeMoreRouteNavigation(bundle = bundle, navigate = navigate)
        )
        val buttonWidth = rememberInstallButtonWidth()
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
          val columns = collectionColumns(maxWidth - COLLECTION_SIDE_PADDING * 2, buttonWidth)
          val lines = remember(uiState.apps, bundle.hasAppsListMoreAction, columns) {
            collectionGrid(uiState.apps, hasSeeAll = bundle.hasAppsListMoreAction, columns)
          }
          if (lines == null) {
            AppsRowView(appsList = uiState.apps, navigate = navigate)
          } else {
            CollectionLines(lines = lines, columns = columns, navigate = navigate)
          }
        }
        Spacer(Modifier.size(COLLECTION_SPACE_BY.dp))
      }

      AppsListUiState.Empty,
      AppsListUiState.Error,
      AppsListUiState.NoConnection,
        -> Unit

      AppsListUiState.Loading -> {
        LoadingBundleView(height = 184.dp)
        Spacer(Modifier.size(COLLECTION_SPACE_BY.dp))
      }
    }
  }
}

/**
 * What a tap on an app of the grid does, as a tap on an app of today's row: the campaign's
 * click, the promo click with the app's place in the row, and its page.
 */
@Composable
private fun rememberCollectionAppTap(navigate: (String) -> Unit): (App, Int) -> Unit {
  val analyticsContext = AnalyticsContext.current
  val utmContext = UTMContext.current
  val bundleAnalytics = rememberBundleAnalytics()
  return { app, index ->
    app.campaigns?.toAptoideMMPCampaign()?.sendClickEvent(utmContext)
    bundleAnalytics.sendAppPromoClick(
      app = app,
      analyticsContext = analyticsContext.copy(itemPosition = index)
    )
    navigate(collectionAppRoute(app, index))
  }
}

/**
 * The narrowest cell the install button fits in whole: its widest label in this language and
 * its padding. A label is one line in the button, so a wider one would be cut.
 */
@Composable
private fun rememberInstallButtonWidth(): Dp {
  val labels = listOf(
    stringResource(R.string.button_install_title),
    stringResource(R.string.button_update_title),
    stringResource(R.string.button_open_app_title),
    stringResource(R.string.appview_action_cancel_talkback),
    stringResource(R.string.retry_button),
    stringResource(R.string.resume_button),
    // Shown in place of Retry on an install the service refused
    stringResource(R.string.appview_details_tab_title),
  )
  val measurer = rememberTextMeasurer()
  val density = LocalDensity.current
  return remember(labels, density) {
    val widest = labels.maxOf { measurer.measure(it, AGTypography.InputsS).size.width }
    with(density) { widest.toDp() } + BUTTON_LABEL_PADDING * 2
  }
}

@Composable
private fun CollectionLines(
  lines: List<List<App>>,
  columns: Int,
  navigate: (String) -> Unit,
) {
  val open = rememberCollectionAppTap(navigate)
  val nameHeight = rememberNameHeight()
  Column(
    modifier = Modifier
      .semantics {
        collectionInfo = CollectionInfo(lines.size, columns)
      }
      .fillMaxWidth()
      .padding(horizontal = COLLECTION_SIDE_PADDING),
    verticalArrangement = Arrangement.spacedBy(16.dp),
  ) {
    lines.forEachIndexed { line, apps ->
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(COLLECTION_CELL_GAP),
      ) {
        apps.forEachIndexed { column, app ->
          val index = collectionPosition(line, column, columns)
          val onClick = { open(app, index) }
          CollectionCell(
            app = app,
            nameHeight = nameHeight,
            onClick = onClick,
            modifier = Modifier.weight(1f),
          )
        }
        // A short last line keeps its apps as wide as the others, from the start
        repeat(columns - apps.size) {
          Spacer(modifier = Modifier.weight(1f))
        }
      }
    }
  }
}

/**
 * The height of two lines of a name in the grid's type. A name with a character the type
 * lacks (a "・", say) is drawn in another font and comes out a little taller: the cell gives
 * every name this height, so that the buttons of a line stand level whatever the names say.
 */
@Composable
private fun rememberNameHeight(): Dp {
  val measurer = rememberTextMeasurer()
  val density = LocalDensity.current
  return remember(density) {
    val twoLines = measurer.measure("A\nA", AGTypography.DescriptionGames).size.height
    with(density) { twoLines.toDp() }
  }
}

/**
 * An app of the grid: its icon and name, one tap target, and its install button under them.
 * The name has the height of two lines whatever it says ([nameHeight]).
 */
@Composable
private fun CollectionCell(
  app: App,
  nameHeight: Dp,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier = modifier,
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    Column(
      modifier = Modifier
        .semantics(mergeDescendants = true) { }
        .clickable(onClick = onClick)
        .fillMaxWidth(),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Box(
        modifier = Modifier
          .widthIn(max = COLLECTION_ICON_SIZE.dp)
          .fillMaxWidth()
          .aspectRatio(1f),
        contentAlignment = Alignment.TopEnd,
      ) {
        AppIconWProgress(
          app = app,
          contentDescription = null,
          modifier = Modifier.fillMaxSize(),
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
      Box(
        modifier = Modifier
          .padding(top = 8.dp)
          .fillMaxWidth()
          .height(nameHeight),
        contentAlignment = Alignment.TopCenter,
      ) {
        // A taller name runs a few pixels into the space above the button, and moves nothing
        Text(
          text = app.name,
          color = Palette.White,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
          textAlign = TextAlign.Center,
          modifier = Modifier
            .fillMaxWidth()
            .wrapContentHeight(align = Alignment.Top, unbounded = true),
          style = AGTypography.DescriptionGames
        )
      }
    }
    // The button's own height while the app installs and it draws none: the line keeps still
    Box(
      modifier = Modifier
        .padding(top = 8.dp)
        .defaultMinSize(minHeight = 32.dp),
      contentAlignment = Alignment.Center,
    ) {
      // Handed over to the app's page, the install opens it as a tap on the app does
      InstallViewShort(app = app, onNavigateToAppView = onClick)
    }
  }
}

// As today's row: the space under it, and the largest icon a cell of four can hold
private const val COLLECTION_SPACE_BY = 32
private const val COLLECTION_ICON_SIZE = 72
private val COLLECTION_SIDE_PADDING = 16.dp

// An install button's padding on each side of its label (AGButton)
private val BUTTON_LABEL_PADDING = 16.dp

private val previewBundle = Bundle(
  title = "Holiday events",
  actions = emptyList(),
  type = Type.APP_GRID,
  tag = "apps-group-holiday-events",
)

@PreviewAll
@Composable
private fun CollectionGridPreview() {
  AptoideTheme {
    Column {
      CollectionGridContent(
        bundle = previewBundle,
        uiState = AppsListUiState.Idle(
          List(8) { randomApp.copy(isAppCoins = it % 3 == 0) }
        ),
        navigate = {},
      )
    }
  }
}

@PreviewAll
@Composable
private fun CollectionGridLoadingPreview() {
  AptoideTheme {
    Column {
      CollectionGridContent(
        bundle = previewBundle,
        uiState = AppsListUiState.Loading,
        navigate = {},
      )
    }
  }
}
