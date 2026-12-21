package com.aptoide.android.aptoidegames.editorial

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.CollectionInfo
import androidx.compose.ui.semantics.collectionInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavType
import androidx.navigation.navArgument
import androidx.navigation.navDeepLink
import cm.aptoide.pt.extensions.PreviewDark
import cm.aptoide.pt.extensions.ScreenData
import cm.aptoide.pt.feature_editorial.domain.ArticleMeta
import cm.aptoide.pt.feature_editorial.presentation.ArticleListUiState
import cm.aptoide.pt.feature_editorial.presentation.previewArticlesListIdleState
import com.aptoide.android.aptoidegames.AptoideFeatureGraphicImage
import com.aptoide.android.aptoidegames.BuildConfig
import com.aptoide.android.aptoidegames.analytics.dto.BundleMeta
import com.aptoide.android.aptoidegames.analytics.presentation.AnalyticsContext
import com.aptoide.android.aptoidegames.analytics.presentation.OverrideAnalyticsBundleMeta
import com.aptoide.android.aptoidegames.analytics.presentation.withAnalytics
import com.aptoide.android.aptoidegames.analytics.presentation.withItemPosition
import com.aptoide.android.aptoidegames.error_views.GenericErrorView
import com.aptoide.android.aptoidegames.error_views.NoConnectionView
import com.aptoide.android.aptoidegames.home.LoadingView
import com.aptoide.android.aptoidegames.mmp.WithUTM
import com.aptoide.android.aptoidegames.paging.asksForMore
import com.aptoide.android.aptoidegames.paging.moreRow
import com.aptoide.android.aptoidegames.paging.moreRowItem
import com.aptoide.android.aptoidegames.paging.rememberNearsItsEnd
import com.aptoide.android.aptoidegames.percentEncoded
import com.aptoide.android.aptoidegames.theme.AGTypography
import com.aptoide.android.aptoidegames.theme.Palette
import com.aptoide.android.aptoidegames.toolbar.AppGamesTopBar

private const val seeMoreEditorialsRoute = "seeMoreEditorials/{title}/{tag}?subtype={subtype}"

fun seeMoreEditorialScreen() = ScreenData.withAnalytics(
  route = seeMoreEditorialsRoute,
  screenAnalyticsName = "SeeAll",
  arguments = listOf(
    navArgument("subtype") {
      type = NavType.StringType
      nullable = true
    },
  ),
  deepLinks = listOf(navDeepLink {
    uriPattern = BuildConfig.DEEP_LINK_SCHEMA + seeMoreEditorialsRoute
  }),

  ) { arguments, navigate, navigateBack ->
  val title = arguments?.getString("title")!!
  val tag = arguments.getString("tag")!!

  val (uiState, reload, loadMore) = rememberEditorialListState(
    tag = tag,
    subtype = arguments.getString("subtype")
  )

  SeeMoreEditorialsScreen(
    title = title,
    tag = tag,
    uiState = uiState,
    onError = reload,
    navigateBack = navigateBack,
    navigate = navigate,
    onLoadMore = loadMore,
  )
}

// The title is written by a person, in the backoffice: it travels encoded, so that a "/" or
// a "?" in it stays part of the title
fun buildSeeMoreEditorialsRoute(
  title: String,
  bundleTag: String,
  subtype: String?
) = "seeMoreEditorials/${title.percentEncoded()}/${bundleTag.percentEncoded()}?subtype=$subtype"

@Composable
fun SeeMoreEditorialsScreen(
  title: String?,
  tag: String,
  uiState: ArticleListUiState,
  onError: () -> Unit,
  navigateBack: () -> Unit,
  navigate: (String) -> Unit,
  onLoadMore: () -> Unit = {},
) {
  Column(
    modifier = Modifier
      .fillMaxWidth()
      .fillMaxHeight(),
    horizontalAlignment = Alignment.CenterHorizontally
  ) {
    AppGamesTopBar(navigateBack = navigateBack, title = title)
    SeeMoreEditorialsContent(
      tag = tag,
      uiState = uiState,
      navigate = navigate,
      onError = onError,
      onLoadMore = onLoadMore,
    )
  }
}

@Composable
fun SeeMoreEditorialsContent(
  tag: String,
  uiState: ArticleListUiState,
  navigate: (String) -> Unit,
  onError: () -> Unit,
  onLoadMore: () -> Unit = {},
) {
  val analyticsContext = AnalyticsContext.current
  val bundleMeta = analyticsContext.bundleMeta ?: BundleMeta(tag = tag, bundleSource = "manual")

  WithUTM(
    medium = "editorial",
    campaign = "editorial",
    content = "editorial-seeall",
    navigate = navigate
  ) { navigate ->
    OverrideAnalyticsBundleMeta(
      bundleMeta = bundleMeta,
      navigate = navigate
    ) { navigateTo ->
      when (uiState) {
        is ArticleListUiState.Loading -> LoadingView()
        is ArticleListUiState.Error -> GenericErrorView(onRetryClick = onError)
        is ArticleListUiState.NoConnection -> NoConnectionView(onRetryClick = onError)
        is ArticleListUiState.Empty -> ArticlesList(
          articleList = emptyList(),
          navigate = navigateTo,
        )

        is ArticleListUiState.Idle ->
          ArticlesList(
            articleList = uiState.articles,
            navigate = navigateTo,
            paging = uiState,
            onLoadMore = onLoadMore,
          )
      }
    }
  }
}

/**
 * The articles of a list, one under the other. One that pages says so in [paging], and asks
 * for [more][onLoadMore] as its end comes near.
 */
@Composable
fun ArticlesList(
  articleList: List<ArticleMeta>,
  navigate: (String) -> Unit,
  paging: ArticleListUiState.Idle? = null,
  onLoadMore: () -> Unit = {},
) {
  val listState = rememberLazyListState()
  // Run again whenever the list changes, so that a page that landed with the end still near
  // is followed by the next
  val nearsItsEnd by rememberNearsItsEnd(listState)
  LaunchedEffect(nearsItsEnd, paging) {
    if (paging?.asksForMore(nearsItsEnd) == true) onLoadMore()
  }
  Spacer(modifier = Modifier.fillMaxWidth())
  LazyColumn(
    state = listState,
    verticalArrangement = Arrangement.spacedBy(20.dp),
    contentPadding = PaddingValues(vertical = 16.dp),
    modifier = Modifier
      .semantics { collectionInfo = CollectionInfo(articleList.size, 1) }
      .padding(start = 16.dp, end = 16.dp)
      .wrapContentSize(Alignment.TopCenter)
  ) {
    itemsIndexed(articleList) { index, editorialMeta ->
      EditorialsViewCardLarge(
        modifier = Modifier.fillMaxWidth(),
        articleMeta = editorialMeta,
        onClick = {
          navigate(
            buildEditorialRoute(editorialMeta)
              .withItemPosition(index)
          )
        },
      )
    }
    if (paging != null) {
      moreRowItem(
        row = moreRow(paging.loadingMore, paging.loadMoreFailed),
        onRetry = onLoadMore,
      )
    }
  }
}

@Composable
fun EditorialsViewCardLarge(
  modifier: Modifier = Modifier,
  articleMeta: ArticleMeta,
  onClick: () -> Unit,
) = Column(
  modifier = modifier.clickable(onClick = onClick)
) {
  Box(
    modifier = Modifier
      .padding(bottom = 8.dp)
      .fillMaxWidth()
  ) {
    AptoideFeatureGraphicImage(
      modifier = Modifier
        .fillMaxWidth()
        .aspectRatio(328 / 160f),
      data = articleMeta.image,
      contentDescription = null
    )
    ArticleBadge(articleMeta)
  }
  Text(
    modifier = modifier.padding(bottom = 8.dp),
    text = articleMeta.title,
    maxLines = 1,
    overflow = TextOverflow.Ellipsis,
    style = AGTypography.InputsL,
    color = Palette.White,
  )
  Text(
    modifier = modifier,
    text = articleMeta.summary,
    maxLines = 3,
    overflow = TextOverflow.Ellipsis,
    style = AGTypography.SmallGames,
    color = Palette.White
  )
}

@PreviewDark
@Composable
private fun EditorialMoreViewPreview() {
  SeeMoreEditorialsContent(
    tag = "editorial-preview",
    uiState = previewArticlesListIdleState,
    navigate = { },
    onError = { }
  )
}
