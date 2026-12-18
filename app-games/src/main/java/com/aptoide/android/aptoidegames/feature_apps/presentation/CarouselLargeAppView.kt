package com.aptoide.android.aptoidegames.feature_apps.presentation

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.CollectionInfo
import androidx.compose.ui.semantics.collectionInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import cm.aptoide.pt.extensions.PreviewDark
import cm.aptoide.pt.feature_apps.data.App
import cm.aptoide.pt.feature_apps.presentation.AppsListUiState
import cm.aptoide.pt.feature_apps.presentation.previewAppsListIdleState
import cm.aptoide.pt.feature_apps.presentation.rememberAppsByTag
import cm.aptoide.pt.feature_home.domain.Bundle
import cm.aptoide.pt.feature_home.domain.randomBundle
import com.aptoide.android.aptoidegames.AptoideAsyncImage
import com.aptoide.android.aptoidegames.AptoideFeatureGraphicImage
import com.aptoide.android.aptoidegames.analytics.presentation.AnalyticsContext
import com.aptoide.android.aptoidegames.analytics.presentation.SwipeListener
import com.aptoide.android.aptoidegames.analytics.presentation.withItemPosition
import com.aptoide.android.aptoidegames.appview.buildAppViewRoute
import com.aptoide.android.aptoidegames.drawables.icons.getBonusIconRight
import com.aptoide.android.aptoidegames.home.BundleHeader
import com.aptoide.android.aptoidegames.home.LoadingBundleView
import com.aptoide.android.aptoidegames.home.getSeeMoreRouteNavigation
import com.aptoide.android.aptoidegames.installer.presentation.AppIconWProgress
import com.aptoide.android.aptoidegames.installer.presentation.InstallViewShort
import com.aptoide.android.aptoidegames.installer.presentation.reportingCampaignClick
import com.aptoide.android.aptoidegames.installer.presentation.ProgressText
import com.aptoide.android.aptoidegames.theme.AGTypography
import com.aptoide.android.aptoidegames.theme.AptoideTheme
import com.aptoide.android.aptoidegames.theme.FixedColors
import com.aptoide.android.aptoidegames.theme.Palette

/**
 * A row of apps by their art, sideways.
 *
 * @param artLabel drawn over each app's art, after it: nothing by default.
 * @param idleLine what each app tells under its name while it is not downloading: the rating
 *   by default.
 */
@Composable
fun CarouselLargeBundle(
  bundle: Bundle,
  navigate: (String) -> Unit,
  modifier: Modifier = Modifier,
  spaceBy: Int = 0,
  artLabel: @Composable BoxScope.(App) -> Unit = {},
  idleLine: (@Composable (App) -> Unit)? = null,
) {
  val (uiState, _) = rememberAppsByTag(bundle.tag, bundle.timestamp)

  RealCarouselLargeBundle(
    bundle = bundle,
    uiState = uiState,
    navigate = navigate,
    spaceBy = spaceBy,
    modifier = modifier,
    artLabel = artLabel,
    idleLine = idleLine,
  )
}

@Composable
private fun RealCarouselLargeBundle(
  bundle: Bundle,
  uiState: AppsListUiState,
  navigate: (String) -> Unit,
  modifier: Modifier = Modifier,
  spaceBy: Int = 0,
  artLabel: @Composable BoxScope.(App) -> Unit = {},
  idleLine: (@Composable (App) -> Unit)? = null,
) {
  Box(
    modifier = modifier.fillMaxWidth()
  ) {
    if (!bundle.background.isNullOrEmpty()) {
      AptoideAsyncImage(
        modifier = Modifier.matchParentSize(),
        data = bundle.background,
        contentDescription = "background image",
      )
    }
    Column(
      modifier = Modifier.fillMaxWidth()
    ) {
      when (uiState) {
        is AppsListUiState.Idle -> {
          BundleHeader(
            title = bundle.title,
            icon = bundle.bundleIcon,
            hasMoreAction = bundle.hasAppsListMoreAction,
            onClick = getSeeMoreRouteNavigation(bundle = bundle, navigate = navigate),
            titleColor = Palette.White,
          )
          CarouselLargeListView(
            appsList = uiState.apps,
            navigate = navigate,
            artLabel = artLabel,
            idleLine = idleLine,
          )
          Spacer(Modifier.size(spaceBy.dp))
        }

        AppsListUiState.Empty,
        AppsListUiState.Error,
        AppsListUiState.NoConnection,
          -> Unit

        AppsListUiState.Loading -> {
          LoadingBundleView(height = 184.dp)
          Spacer(Modifier.size(spaceBy.dp))
        }
      }
    }
  }
}

@Composable
private fun CarouselLargeListView(
  appsList: List<App>,
  navigate: (String) -> Unit,
  artLabel: @Composable BoxScope.(App) -> Unit,
  idleLine: (@Composable (App) -> Unit)?,
) {
  val analyticsContext = AnalyticsContext.current
  val bundleAnalytics = rememberBundleAnalytics()
  val lazyListState = rememberLazyListState()

  SwipeListener(interactionSource = lazyListState.interactionSource)
  LazyRow(
    modifier = Modifier
      .semantics {
        collectionInfo = CollectionInfo(1, appsList.size)
      }
      .fillMaxWidth(),
    state = lazyListState,
    horizontalArrangement = Arrangement.spacedBy(16.dp),
    contentPadding = PaddingValues(horizontal = 16.dp)
  ) {
    itemsIndexed(appsList) { index, item ->
      CarouselLargeAppView(
        app = item,
        onClick = {
          bundleAnalytics.sendAppPromoClick(
            app = item,
            analyticsContext = analyticsContext.copy(itemPosition = index)
          )
          navigate(
            buildAppViewRoute(item)
              .withItemPosition(index)
          )
        },
        artLabel = artLabel,
        idleLine = idleLine,
      )
    }
  }
}

@Composable
private fun CarouselLargeAppView(
  app: App,
  onClick: () -> Unit,
  artLabel: @Composable BoxScope.(App) -> Unit = {},
  idleLine: (@Composable (App) -> Unit)? = null,
) {

  Column(
    modifier = Modifier
      .semantics(mergeDescendants = true) { }
      .clickable(onClick = onClick)
      .requiredWidth(280.dp)
      .height(184.dp)
  ) {
    Box(
      contentAlignment = Alignment.TopEnd
    ) {
      AptoideFeatureGraphicImage(
        modifier = Modifier
          .padding(bottom = 8.dp)
          .width(280.dp)
          .height(136.dp),
        data = app.featureGraphic,
        contentDescription = null,
      )
      artLabel(app)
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
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically
    ) {
      AppIconWProgress(
        app = app,
        contentDescription = null,
        modifier = Modifier.size(40.dp),
      )
      Column(
        modifier = Modifier
          .padding(start = 8.dp, end = 8.dp)
          .weight(1f),
        verticalArrangement = Arrangement.Center
      ) {
        Text(
          modifier = Modifier.wrapContentHeight(unbounded = true),
          text = app.name,
          color = Palette.White,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          style = AGTypography.DescriptionGames
        )
        ProgressText(
          modifier = Modifier.wrapContentHeight(unbounded = true, align = Alignment.Top),
          app = app,
          showVersionName = false,
          idleContent = idleLine?.let { line -> { line(app) } },
        )
      }
      InstallViewShort(app = app, onNavigateToAppView = onClick.reportingCampaignClick(app))
    }
  }
}

@PreviewDark
@Composable
fun RealCarouselLargeBundlePreview() {
  AptoideTheme {
    RealCarouselLargeBundle(
      bundle = randomBundle,
      uiState = previewAppsListIdleState,
      navigate = {},
    )
  }
}
