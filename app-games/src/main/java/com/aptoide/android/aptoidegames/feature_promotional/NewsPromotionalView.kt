package com.aptoide.android.aptoidegames.feature_promotional

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.unit.dp
import cm.aptoide.pt.extensions.PreviewDark
import cm.aptoide.pt.feature_editorial.domain.ArticleMeta
import cm.aptoide.pt.feature_editorial.presentation.ArticleListUiState
import cm.aptoide.pt.feature_editorial.presentation.ArticleListUiStateProvider
import cm.aptoide.pt.feature_home.domain.Bundle
import cm.aptoide.pt.feature_home.domain.randomBundle
import com.aptoide.android.aptoidegames.editorial.buildEditorialRoute
import com.aptoide.android.aptoidegames.editorial.rememberEditorialListState
import com.aptoide.android.aptoidegames.home.LoadingBundleView
import com.aptoide.android.aptoidegames.theme.AGTypography
import com.aptoide.android.aptoidegames.theme.AptoideTheme
import com.aptoide.android.aptoidegames.theme.Palette

@Composable
fun NewsPromotionalView(
  bundle: Bundle,
  modifier: Modifier = Modifier,
  navigate: (String) -> Unit,
  spaceBy: Int = 0,
) {
  // A card the v7 home places: its article is v7's, as the home is
  val (uiState) = rememberEditorialListState(
    tag = bundle.tag,
    salt = bundle.timestamp,
    readsV7 = true,
  )
  NewsBundleContent(
    uiState = uiState,
    bundle = bundle,
    modifier = modifier,
    navigate = navigate,
    spaceBy = spaceBy,
  )
}

@Composable
private fun NewsBundleContent(
  uiState: ArticleListUiState,
  bundle: Bundle,
  modifier: Modifier = Modifier,
  navigate: (String) -> Unit,
  spaceBy: Int = 0,
) {
  when (uiState) {
    ArticleListUiState.Empty,
    ArticleListUiState.Error,
    ArticleListUiState.NoConnection -> Unit

    ArticleListUiState.Loading -> {
      LoadingBundleView(height = 240.dp)
      Spacer(Modifier.size(spaceBy.dp))
    }

    is ArticleListUiState.Idle -> {
      if (uiState.articles.isEmpty()) return
      val editorialMeta = uiState.articles[0]
      NewsCard(
        bundle = bundle,
        modifier = modifier,
        articleMeta = editorialMeta,
        onClick = {
          navigate(
            buildEditorialRoute(editorialMeta)
          )
        },
      )
      Spacer(Modifier.size(spaceBy.dp))
    }
  }
}

@Composable fun NewsCard(
  bundle: Bundle,
  modifier: Modifier,
  articleMeta: ArticleMeta,
  onClick: () -> Unit
) = Column(
  modifier = modifier
    .padding(horizontal = 16.dp)
    .clickable(onClick = onClick)
) {
  Box(
    modifier = Modifier
      .padding(bottom = 8.dp)
      .fillMaxWidth()
  ) {
    AptoidePromotionalFeatureGraphicImage(
      featureGraphic = articleMeta.image,
      label = bundle.title,
    )
  }
  Text(
    modifier = modifier,
    text = articleMeta.title,
    maxLines = 1,
    overflow = TextOverflow.Ellipsis,
    style = AGTypography.InputsL,
    color = Palette.White
  )
  Text(
    modifier = modifier,
    text = articleMeta.summary,
    maxLines = 1,
    overflow = TextOverflow.Ellipsis,
    style = AGTypography.SmallGames,
    color = Palette.White
  )
}

@PreviewDark
@Composable
private fun NewsPreview(
  @PreviewParameter(ArticleListUiStateProvider::class) uiState: ArticleListUiState
) {
  AptoideTheme {
    NewsBundleContent(
      bundle = randomBundle,
      uiState = uiState,
      modifier = Modifier,
      navigate = { }
    )
  }
}
