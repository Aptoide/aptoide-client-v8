package com.aptoide.android.aptoidegames.feature_rtb.presentation

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CollectionInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.collectionInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import cm.aptoide.pt.extensions.PreviewDark
import cm.aptoide.pt.extensions.PreviewLight
import cm.aptoide.pt.feature_apps.data.App
import cm.aptoide.pt.feature_campaigns.toAptoideMMPCampaign
import cm.aptoide.pt.feature_home.domain.Bundle
import cm.aptoide.pt.feature_home.domain.randomBundle
import com.aptoide.android.aptoidegames.R
import com.aptoide.android.aptoidegames.analytics.presentation.AnalyticsContext
import com.aptoide.android.aptoidegames.analytics.presentation.SwipeListener
import com.aptoide.android.aptoidegames.analytics.presentation.withItemPosition
import com.aptoide.android.aptoidegames.appview.AppRatingAndDownloads
import com.aptoide.android.aptoidegames.appview.buildAppViewRoute
import com.aptoide.android.aptoidegames.appview.showsRating
import com.aptoide.android.aptoidegames.design_system.PrimarySmallButton
import com.aptoide.android.aptoidegames.drawables.icons.getBonusIcon
import com.aptoide.android.aptoidegames.drawables.icons.getBonusIconRight
import com.aptoide.android.aptoidegames.feature_apps.presentation.BONUS_PERCENT
import com.aptoide.android.aptoidegames.feature_apps.presentation.rememberBundleAnalytics
import com.aptoide.android.aptoidegames.feature_rtb.data.RTBApp
import com.aptoide.android.aptoidegames.feature_rtb.data.RTBAppsListUiState
import com.aptoide.android.aptoidegames.feature_rtb.data.randomRTBApp
import com.aptoide.android.aptoidegames.home.BundleHeader
import com.aptoide.android.aptoidegames.home.LoadingBundleView
import com.aptoide.android.aptoidegames.installer.presentation.AppIconWProgress
import com.aptoide.android.aptoidegames.mmp.UTMContext
import com.aptoide.android.aptoidegames.theme.AGTypography
import com.aptoide.android.aptoidegames.theme.AptoideTheme
import com.aptoide.android.aptoidegames.theme.FixedColors
import com.aptoide.android.aptoidegames.theme.Palette

/**
 * The sponsored block of the home in the columns arms of home_suggested: the same ads, states
 * and "See more" as today's row ([RTBSectionView]), drawn as columns of three rows.
 *
 * @param modifier goes on the block once its ads are there: the experiment's exposure.
 */
@Composable
internal fun RTBSuggestedSectionContent(
  bundle: Bundle,
  look: HomeSuggestedLook,
  navigate: (String) -> Unit,
  modifier: Modifier = Modifier,
  spaceBy: Int = 0,
  onShowLoading: (Boolean) -> Unit = {},
) {
  // The same view model as today's row: one request, whichever arm draws it
  val (uiState, _) = rememberRTBApps("home-bundle", bundle.timestamp)

  when (uiState) {
    is RTBAppsListUiState.Idle -> RTBSuggestedSection(
      bundle = bundle,
      look = look,
      apps = uiState.apps,
      navigate = navigate,
      spaceBy = spaceBy,
      onShowLoading = onShowLoading,
      modifier = modifier,
    )

    RTBAppsListUiState.Empty,
    RTBAppsListUiState.Error,
    RTBAppsListUiState.NoConnection,
      -> Unit

    RTBAppsListUiState.Loading -> {
      LoadingBundleView(height = SUGGESTED_LOADING_HEIGHT)
      Spacer(Modifier.size(spaceBy.dp))
    }
  }
}

@Composable
private fun RTBSuggestedSection(
  bundle: Bundle,
  look: HomeSuggestedLook,
  apps: List<RTBApp>,
  navigate: (String) -> Unit,
  spaceBy: Int,
  onShowLoading: (Boolean) -> Unit,
  modifier: Modifier = Modifier,
) {
  Column(modifier = modifier) {
    BundleHeader(
      title = if (look.suggestedTitle) {
        stringResource(R.string.home_suggested_title)
      } else {
        bundle.title
      },
      icon = bundle.bundleIcon,
      hasMoreAction = true,
      onClick = getRTBMoreRouteNavigation(bundle = bundle, navigate = navigate),
      tag = if (look.sponsoredLabel) {
        stringResource(R.string.post_install_sponsored_label)
      } else {
        null
      },
    )
    RTBSuggestedColumns(
      rtbApps = apps,
      navigate = navigate,
      onShowLoading = onShowLoading,
    )
    Spacer(Modifier.size(spaceBy.dp))
  }
}

/**
 * The ads in columns of three rows that scroll sideways. A row opens its ad as an item of
 * today's row does ([RTBAppsRowView] through AppsRowView), and reports its impression, once,
 * when at least half of its column is inside the list ([showsEnough]).
 */
@Composable
private fun RTBSuggestedColumns(
  rtbApps: List<RTBApp>,
  navigate: (String) -> Unit,
  onShowLoading: (Boolean) -> Unit,
) {
  val columns = remember(rtbApps) { suggestedColumns(rtbApps) }
  val handleRTBAdClick = rememberRTBAdClickHandler(
    rtbAppsList = rtbApps,
    navigate = navigate,
    onLoadingChange = onShowLoading
  )
  val analyticsContext = AnalyticsContext.current
  val utmContext = UTMContext.current
  val bundleAnalytics = rememberBundleAnalytics()

  val onColumnSeen by rememberUpdatedState { column: Int ->
    columns.adsIn(column).forEach { index ->
      val app = rtbApps[index].app
      app.campaigns?.toAptoideMMPCampaign()?.sendImpressionEvent(utmContext, app.packageName)
    }
  }
  // Each column once, kept as today's row keeps its items: across redraws and coming back
  val columnsSeen = rememberSaveable(
    saver = listSaver(save = { it.toList() }, restore = { it.toMutableSet() })
  ) { mutableSetOf<Int>() }
  val lazyListState = rememberLazyListState()
  LaunchedEffect(lazyListState) {
    snapshotFlow {
      val layout = lazyListState.layoutInfo
      layout.visibleItemsInfo
        .filter {
          showsEnough(
            start = it.offset,
            size = it.size,
            viewportStart = layout.viewportStartOffset,
            viewportEnd = layout.viewportEndOffset
          )
        }
        .map { it.index }
    }.collect { columnsOnScreen ->
      columnsOnScreen.forEach { column -> if (columnsSeen.add(column)) onColumnSeen(column) }
    }
  }

  // The same click as an item of today's row (AppsRowView)
  val onRowClick = { app: App, index: Int ->
    app.campaigns?.toAptoideMMPCampaign()?.sendClickEvent(utmContext)
    bundleAnalytics.sendAppPromoClick(
      app = app,
      analyticsContext = analyticsContext.copy(itemPosition = index)
    )
    if (analyticsContext.isRTB()) {
      handleRTBAdClick(app.packageName, index)
    } else {
      navigate(
        buildAppViewRoute(
          appSource = app,
          utmCampaign = app.campaigns?.campaignId
        )
          .withItemPosition(index)
      )
    }
  }

  SwipeListener(interactionSource = lazyListState.interactionSource)
  BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
    val columnWidth = suggestedColumnWidth(maxWidth)
    LazyRow(
      modifier = Modifier
        .semantics {
          collectionInfo = CollectionInfo(
            rowCount = columns.maxOfOrNull { it.size } ?: 0,
            columnCount = columns.size
          )
        }
        .fillMaxWidth(),
      state = lazyListState,
      contentPadding = PaddingValues(horizontal = SUGGESTED_SIDE_PADDING),
      horizontalArrangement = Arrangement.spacedBy(SUGGESTED_COLUMN_GAP),
    ) {
      items(items = columns, key = { column -> column.first().index }) { column ->
        Column(modifier = Modifier.width(columnWidth)) {
          column.forEach { (index, rtbApp) ->
            SuggestedAppRow(
              app = rtbApp.app,
              onClick = { onRowClick(rtbApp.app, index) },
            )
          }
        }
      }
    }
  }
}

/**
 * A row of the columns: icon, name on one line, rating and bonus, and an install label. The
 * whole row, label included, is one button that opens the ad: the label installs nothing.
 */
@Composable
private fun SuggestedAppRow(
  app: App,
  onClick: () -> Unit,
) {
  val install = stringResource(R.string.search_sponsored_install)
  Row(
    modifier = Modifier
      .semantics(mergeDescendants = true) { }
      .clickable(onClick = onClick)
      .fillMaxWidth()
      .heightIn(min = SUGGESTED_ROW_HEIGHT),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Box(contentAlignment = Alignment.TopEnd) {
      AppIconWProgress(
        app = app,
        contentDescription = null,
        modifier = Modifier.size(SUGGESTED_ICON_SIZE),
      )
      if (app.isAppCoins) {
        Image(
          imageVector = getBonusIconRight(
            iconColor = Palette.Primary,
            outlineColor = FixedColors.Dark,
            backgroundColor = Palette.Secondary
          ),
          contentDescription = null,
          modifier = Modifier.size(24.dp),
        )
      }
    }
    Column(
      modifier = Modifier
        .weight(1f)
        .padding(horizontal = 12.dp),
      verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      Text(
        text = app.name,
        style = AGTypography.DescriptionGames,
        color = Palette.White,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      SuggestedAppData(app = app)
    }
    // A label that looks as the install buttons of the sponsored lists: its tap is the row's
    PrimarySmallButton(
      onClick = onClick,
      title = install,
      modifier = Modifier.clearAndSetSemantics { contentDescription = install },
    )
  }
}

/** The rating, by the rule of today's row, and the bonus marker when the app has the bonus. */
@Composable
private fun SuggestedAppData(app: App) {
  if (!app.showsRating && !app.isAppCoins) return
  Row(verticalAlignment = Alignment.CenterVertically) {
    if (app.showsRating) {
      AppRatingAndDownloads(rating = app.pRating)
    }
    if (app.isAppCoins) {
      Image(
        imageVector = getBonusIcon(outlineColor = FixedColors.Dark, giftColor = Palette.Primary),
        contentDescription = null,
        modifier = Modifier
          .padding(end = 2.dp)
          .size(14.dp),
      )
      Text(
        text = stringResource(R.string.bonus_tag_percentage, BONUS_PERCENT),
        style = AGTypography.InputsXS,
        color = Palette.Primary,
        maxLines = 1,
      )
    }
  }
}

/** How tall a row is at least: the 56 dp icon with 8 dp above and below. */
private val SUGGESTED_ROW_HEIGHT = 72.dp
private val SUGGESTED_ICON_SIZE = 56.dp

/**
 * The loading block of the columns arms, as tall as the block it waits for: the header (a
 * title line 26 sp high and 16 dp below it) and three rows of 72 dp, so the home does not
 * jump.
 */
private val SUGGESTED_LOADING_HEIGHT = 258.dp

@PreviewDark
@Composable
private fun RTBSuggestedSectionDarkPreview() {
  AptoideTheme {
    RTBSuggestedSection(
      bundle = randomBundle,
      look = homeSuggestedLook("columns_sponsored"),
      apps = List(20) { randomRTBApp },
      navigate = {},
      spaceBy = 32,
      onShowLoading = {},
    )
  }
}

@PreviewLight
@Composable
private fun RTBSuggestedSectionLightPreview() {
  AptoideTheme(darkTheme = false) {
    RTBSuggestedSection(
      bundle = randomBundle,
      look = homeSuggestedLook("columns"),
      apps = List(7) { randomRTBApp },
      navigate = {},
      spaceBy = 32,
      onShowLoading = {},
    )
  }
}
