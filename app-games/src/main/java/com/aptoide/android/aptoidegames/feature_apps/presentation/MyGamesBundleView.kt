package com.aptoide.android.aptoidegames.feature_apps.presentation

import android.graphics.drawable.Drawable
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CollectionInfo
import androidx.compose.ui.semantics.collectionInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.tooling.preview.PreviewParameterProvider
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import cm.aptoide.pt.extensions.PreviewDark
import cm.aptoide.pt.feature_apps.data.MyGamesApp
import com.aptoide.android.aptoidegames.AptoideAsyncImage
import com.aptoide.android.aptoidegames.R
import com.aptoide.android.aptoidegames.analytics.presentation.AnalyticsContext
import com.aptoide.android.aptoidegames.analytics.presentation.SwipeListener
import com.aptoide.android.aptoidegames.design_system.IndeterminateCircularLoading
import com.aptoide.android.aptoidegames.design_system.PrimarySmallButton
import com.aptoide.android.aptoidegames.drawables.icons.getSingleGamepad
import com.aptoide.android.aptoidegames.gamegenie.analytics.GameGenieEntryPoint
import com.aptoide.android.aptoidegames.gamegenie.presentation.composables.GameGenieMyGamesEntry
import com.aptoide.android.aptoidegames.gamegenie.presentation.rememberAskGameGenie
import com.aptoide.android.aptoidegames.home.BundleHeader
import com.aptoide.android.aptoidegames.installer.analytics.rememberInstallAnalytics
import com.aptoide.android.aptoidegames.theme.AGTypography
import com.aptoide.android.aptoidegames.theme.AptoideTheme
import com.aptoide.android.aptoidegames.theme.Palette

@Composable
fun MyGamesBundleView(
  title: String,
  icon: String?,
  navigate: (String) -> Unit,
  modifier: Modifier = Modifier,
  spaceBy: Int = 0,
) {
  val analyticsContext = AnalyticsContext.current
  val bundleAnalytics = rememberBundleAnalytics()
  val installAnalytics = rememberInstallAnalytics()
  val (uiState, retry, openApp) = rememberMyGamesBundleUIState()
  val askGameGenie = rememberAskGameGenie(navigate)

  // One node with a size in every state, for [modifier]. A column places the block and its
  // spacing as the list did, one under the other at the start, so nothing moves.
  Column(modifier = modifier) {
    MyGamesBundleViewContent(
      title = title,
      icon = icon,
      uiState = uiState,
      onSeeMoreClick = {
        bundleAnalytics.sendSeeAllClick(analyticsContext)
        navigate(buildSeeAllMyGamesRoute(title))
      },
      onAppClick = { packageName ->
        installAnalytics.sendOpenClick(packageName, null, analyticsContext)
        openApp(packageName)
      },
      onRetryClick = retry,
      gameGenieEntry = askGameGenie?.let { ask ->
        { GameGenieMyGamesEntry(onClick = { ask(GameGenieEntryPoint.MY_GAMES, "") }) }
      },
    )
    Spacer(Modifier.size(spaceBy.dp))
  }
}

@Composable
fun MyGamesBundleViewContent(
  title: String,
  icon: String?,
  uiState: MyGamesBundleUiState,
  onSeeMoreClick: () -> Unit,
  onAppClick: (String) -> Unit,
  onRetryClick: () -> Unit,
  gameGenieEntry: (@Composable () -> Unit)? = null,
) {
  val localContext = LocalContext.current
  when (uiState) {
    MyGamesBundleUiState.Empty -> MyGamesEmptyView {
      Spacer(modifier = Modifier.height(16.dp))
      BundleHeader(
        title = title,
        icon = icon,
        hasMoreAction = true,
        titleColor = Palette.White,
        iconColor = Palette.White
      )
      MyGamesEmptyListView(onRetryClick = onRetryClick)
    }

    MyGamesBundleUiState.Loading -> MyGamesLoadingView {
      MyGamesLoadingListView()
    }

    is MyGamesBundleUiState.AppsList -> MyGamesAppsListView {
      Spacer(modifier = Modifier.height(16.dp))
      BundleHeader(
        title = title,
        icon = icon,
        hasMoreAction = true,
        onClick = onSeeMoreClick,
        titleColor = Palette.White,
        iconColor = Palette.Primary,
      )
      MyGamesListView(
        size = uiState.installedAppsList.size,
        // The GameGenie line, when shown, closes the bundle instead of the row's own spacing.
        bottomPadding = if (gameGenieEntry != null) 12.dp else 36.dp,
      ) {
        itemsIndexed(
          items = uiState.installedAppsList,
          key = { _, it -> it.packageName }
        ) { _, it ->
          val appIcon = rememberAppIconDrawable(packageName = it.packageName, localContext)
          MyGameView(
            icon = appIcon,
            name = it.name,
            onClick = { onAppClick(it.packageName) }
          )
        }
      }
      gameGenieEntry?.let { entry ->
        entry()
        Spacer(modifier = Modifier.height(12.dp))
      }
    }
  }
}

@Composable
fun MyGamesAppsListView(content: @Composable ColumnScope.() -> Unit) {
  MyGamesWrapper {
    Column {
      content()
    }
  }
}

@Composable
fun MyGamesLoadingView(content: @Composable BoxScope.() -> Unit) {
  MyGamesWrapper {
    content()
  }
}

@Composable
fun MyGamesWrapper(content: @Composable BoxScope.() -> Unit) {
  Box(
    modifier = Modifier
      .padding(start = 16.dp)
      .fillMaxWidth()
      .defaultMinSize(minHeight = 208.dp)
      .background(Palette.GreyDark),
    contentAlignment = Alignment.Center
  ) {
    content()
  }
}

@Composable
fun MyGamesEmptyView(content: @Composable ColumnScope.() -> Unit) {
  MyGamesWrapper {
    Column {
      content()
    }
  }
}

@Composable
fun MyGameView(
  icon: Drawable?,
  name: String,
  onClick: () -> Unit = {},
) {
  Column(
    modifier = Modifier
      .semantics(mergeDescendants = true) { }
      .clickable(onClick = onClick)
      .width(88.dp)
      .wrapContentSize(Alignment.TopCenter)
  ) {
    AptoideAsyncImage(
      modifier = Modifier
        .padding(bottom = 8.dp)
        .size(88.dp),
      data = icon,
      contentDescription = null,
    )
    Text(
      text = name,
      maxLines = 2,
      overflow = TextOverflow.Ellipsis,
      modifier = Modifier.defaultMinSize(minHeight = 36.dp),
      style = AGTypography.DescriptionGames
    )
  }
}

@Composable
fun MyGamesListView(
  size: Int,
  bottomPadding: Dp = 36.dp,
  content: LazyListScope.() -> Unit,
) {
  val lazyListState = rememberLazyListState()

  SwipeListener(interactionSource = lazyListState.interactionSource)
  LazyRow(
    modifier = Modifier
      .semantics { collectionInfo = CollectionInfo(1, size) }
      .padding(bottom = bottomPadding)
      .fillMaxWidth()
      .wrapContentHeight(),
    state = lazyListState,
    contentPadding = PaddingValues(horizontal = 16.dp),
    horizontalArrangement = Arrangement.spacedBy(16.dp)
  ) {
    content()
  }
}

@Composable
fun MyGamesLoadingListView() {
  Column(
    modifier = Modifier
      .fillMaxWidth()
      .wrapContentHeight(),
    horizontalAlignment = Alignment.CenterHorizontally
  ) {
    IndeterminateCircularLoading(color = Palette.Primary)
    Text(
      modifier = Modifier.padding(top = 12.dp),
      text = stringResource(R.string.my_games_progress_message),
      style = AGTypography.SubHeadingM,
      color = Palette.White,
      textAlign = TextAlign.Center
    )
  }
}

@Composable
fun MyGamesEmptyListView(onRetryClick: () -> Unit) {
  Column(
    modifier = Modifier
      .fillMaxWidth()
      .wrapContentHeight(),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.SpaceBetween
  ) {
    Image(
      imageVector = getSingleGamepad(Palette.White),
      contentDescription = null,
    )
    Text(
      text = stringResource(R.string.my_games_empty),
      style = AGTypography.SubHeadingS,
      color = Palette.White,
      textAlign = TextAlign.Center,
      modifier = Modifier.padding(horizontal = 40.dp)
    )
    PrimarySmallButton(
      onClick = onRetryClick,
      modifier = Modifier.padding(top = 8.dp, bottom = 24.dp),
      title = stringResource(R.string.retry_button),
    )
  }
}

@PreviewDark
@Composable
fun GMInstallationPreview(
  @PreviewParameter(GamesMatchInstallationUiStateProvider::class)
  state: MyGamesBundleUiState,
) {
  AptoideTheme(darkTheme = isSystemInDarkTheme()) {
    Box(contentAlignment = Alignment.Center) {
      MyGamesBundleViewContent(
        title = "My Games",
        icon = "random",
        uiState = state,
        onSeeMoreClick = {},
        onAppClick = {},
        onRetryClick = {},
      )
    }
  }
}

class GamesMatchInstallationUiStateProvider
  : PreviewParameterProvider<MyGamesBundleUiState> {
  override val values: Sequence<MyGamesBundleUiState> = sequenceOf(
    MyGamesBundleUiState.Empty,
    MyGamesBundleUiState.Loading,
    MyGamesBundleUiState.AppsList(
      listOf(
        MyGamesApp("App1 game", "1", "version1"),
        MyGamesApp("App2 game", "2", "version2"),
        MyGamesApp("App2 game", "3", "version3"),
        MyGamesApp("App4 game", "4", "version4")
      )
    ),
  )
}
