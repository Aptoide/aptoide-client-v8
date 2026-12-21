package com.aptoide.android.aptoidegames.editorial

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CollectionInfo
import androidx.compose.ui.semantics.collectionInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.unit.dp
import cm.aptoide.pt.extensions.PreviewDark
import cm.aptoide.pt.feature_editorial.domain.ArticleMeta
import cm.aptoide.pt.feature_editorial.domain.ArticleType
import cm.aptoide.pt.feature_editorial.presentation.ArticleListUiState
import cm.aptoide.pt.feature_editorial.presentation.ArticleListUiStateProvider
import cm.aptoide.pt.feature_home.domain.Bundle
import cm.aptoide.pt.feature_home.domain.BundleContent
import cm.aptoide.pt.feature_home.domain.randomBundle
import com.aptoide.android.aptoidegames.AptoideFeatureGraphicImage
import com.aptoide.android.aptoidegames.BuildConfig
import com.aptoide.android.aptoidegames.R
import com.aptoide.android.aptoidegames.analytics.presentation.SwipeListener
import com.aptoide.android.aptoidegames.analytics.presentation.withBundleMeta
import com.aptoide.android.aptoidegames.analytics.presentation.withItemPosition
import com.aptoide.android.aptoidegames.home.BundleHeader
import com.aptoide.android.aptoidegames.home.LoadingBundleView
import com.aptoide.android.aptoidegames.home.analytics.meta
import com.aptoide.android.aptoidegames.mmp.WithUTM
import com.aptoide.android.aptoidegames.theme.AGTypography
import com.aptoide.android.aptoidegames.theme.AptoideTheme
import com.aptoide.android.aptoidegames.theme.FixedColors
import com.aptoide.android.aptoidegames.theme.Palette

/**
 * A row of articles. One the v7 home places, or shown under an article of v7, [readsV7]
 * whatever the build reads its other articles from.
 */
@Composable
fun EditorialBundle(
  bundle: Bundle,
  modifier: Modifier = Modifier,
  listenForPosition: Boolean = true,
  filterId: String? = null,
  subtype: String? = null,
  navigate: (String) -> Unit,
  spaceBy: Int = 0,
  readsV7: Boolean = false,
) {
  val uiState = rememberEditorialRow(bundle = bundle, subtype = subtype, readsV7 = readsV7)

  WithEditorialUTM(navigate = navigate) { navigate ->
    EditorialBundleContent(
      uiState = uiState,
      bundle = bundle,
      modifier = modifier,
      listenForPosition = listenForPosition,
      filterId = filterId,
      subtype = subtype,
      navigate = navigate,
      spaceBy = spaceBy
    )
  }
}

/**
 * The articles the home already said of this row, when it was answered whole: the one of a
 * card, or the several of a row. Null for a row that says none and reads its own, as every
 * row of v7 does.
 */
internal fun Bundle.saidArticles(): List<ArticleMeta>? = when (val held = content) {
  is BundleContent.Article -> listOf(held.article)
  is BundleContent.Articles -> held.articles
  else -> null
}

/**
 * The articles of a row of [bundle]: those its home said, when it was answered whole, else
 * the list the row reads.
 */
@Composable
internal fun rememberEditorialRow(
  bundle: Bundle,
  subtype: String?,
  readsV7: Boolean,
): ArticleListUiState {
  val said = bundle.saidArticles()
  return if (said != null) {
    remember(said) { ArticleListUiState.Idle(articles = said) }
  } else {
    rememberEditorialListState(
      tag = bundle.tag,
      subtype = subtype,
      salt = bundle.timestamp,
      readsV7 = readsV7,
    ).uiState
  }
}

/** The UTM a row of articles reports what is installed from it with. */
@Composable
internal fun WithEditorialUTM(
  navigate: (String) -> Unit,
  content: @Composable (navigate: (String) -> Unit) -> Unit,
) = WithUTM(
  medium = "editorial",
  campaign = "editorial",
  content = "home-editorial",
  navigate = navigate,
  block = content,
)

@Composable
private fun EditorialBundleContent(
  uiState: ArticleListUiState,
  bundle: Bundle,
  modifier: Modifier = Modifier,
  listenForPosition: Boolean = true,
  filterId: String? = null,
  subtype: String? = null,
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
      val items = uiState.articles.filter { it.id != filterId }
      // A row whose only article is the one it is shown under has nothing to show
      if (items.isEmpty()) return
      val lazyListState = rememberLazyListState()
      RealEditorialBundle(
        modifier = modifier,
        bundle = bundle,
        items = items,
        listenForPosition = listenForPosition,
        lazyListState = lazyListState,
        navigate = navigate,
        subtype = subtype,
      )
      Spacer(Modifier.size(spaceBy.dp))
    }
  }
}

@Composable
private fun RealEditorialBundle(
  modifier: Modifier = Modifier,
  bundle: Bundle,
  items: List<ArticleMeta>,
  listenForPosition: Boolean,
  lazyListState: LazyListState,
  navigate: (String) -> Unit,
  subtype: String?
) {
  Column(modifier = modifier) {
    EditorialBundleHeader(bundle = bundle, subtype = subtype, navigate = navigate)
    SwipeListener(interactionSource = lazyListState.interactionSource)
    LazyRow(
      modifier = Modifier
        .fillMaxWidth()
        .semantics {
          collectionInfo = CollectionInfo(1, items.size)
        },
      state = lazyListState,
      contentPadding = PaddingValues(horizontal = 16.dp),
      horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      itemsIndexed(items) { index, editorialMeta ->
        val fillRow = items.size == 1 && BuildConfig.FLAVOR_brand == "vanilla"
        EditorialsViewCard(
          modifier = if (fillRow) Modifier.fillParentMaxWidth() else Modifier.width(280.dp),
          articleMeta = editorialMeta,
          onClick = {
            navigate(
              buildEditorialRoute(editorialMeta)
                .withItemPosition(if (listenForPosition) index else null)
            )
          },
        )
      }
    }
  }
}

/** The header of a row of articles, with its See All when it has one: none without a title. */
@Composable
internal fun EditorialBundleHeader(
  bundle: Bundle,
  subtype: String?,
  navigate: (String) -> Unit,
) {
  if (bundle.title.isNotBlank()) {
    BundleHeader(
      title = bundle.title,
      icon = bundle.bundleIcon,
      hasMoreAction = bundle.hasMoreAction,
      onClick = {
        navigate(
          buildSeeMoreEditorialsRoute(
            title = bundle.title,
            bundleTag = bundle.actions.first().tag,
            subtype = subtype
          )
            .withBundleMeta(
              bundle.meta.copy(tag = bundle.actions.first().tag)
            )
        )
      },
    )
  }
}

@Composable
fun EditorialsViewCard(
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
        .aspectRatio(280f / 136f),
      data = articleMeta.image,
      contentDescription = null
    )
    ArticleBadge(articleMeta)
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
    maxLines = 3,
    overflow = TextOverflow.Ellipsis,
    style = AGTypography.SmallGames,
    color = Palette.White
  )
}

/**
 * The label over the picture of an article's card: what the article says of itself, and
 * where it says nothing, as those of the new services do, the kind of article it is.
 */
@Composable
internal fun ArticleBadge(articleMeta: ArticleMeta) {
  val label = articleMeta.caption.ifBlank { null } ?: articleMeta.subtype.label() ?: return
  val isVanilla = BuildConfig.FLAVOR_brand == "vanilla"
  Text(
    text = label,
    style = AGTypography.BodyBold,
    color = if (isVanilla) FixedColors.White else Palette.Primary,
    maxLines = 1,
    overflow = TextOverflow.Ellipsis,
    modifier = Modifier
      .padding(start = 8.dp, top = 8.dp)
      .let { if (isVanilla) it.clip(RoundedCornerShape(16.dp)) else it }
      .background(color = if (isVanilla) FixedColors.Dark else Palette.Black)
      .padding(horizontal = 8.dp, vertical = 4.dp)
  )
}

/** The kind of an article in the app's words, null for one of no kind the app tells apart. */
@Composable
private fun ArticleType.label(): String? = when (this) {
  ArticleType.APP_OF_THE_WEEK -> R.string.editorial_kind_app_of_the_week
  ArticleType.GAME_OF_THE_WEEK -> R.string.editorial_kind_game_of_the_week
  ArticleType.COLLECTION -> R.string.editorial_kind_collection
  ArticleType.NEWS -> R.string.editorial_kind_news
  ArticleType.NEW_APP -> R.string.editorial_kind_new_app
  ArticleType.OTHER -> null
}?.let { stringResource(it) }

@PreviewDark
@Composable
private fun EditorialsBundlePreview(
  @PreviewParameter(ArticleListUiStateProvider::class) uiState: ArticleListUiState
) {
  AptoideTheme {
    EditorialBundleContent(
      uiState = uiState,
      bundle = randomBundle,
      navigate = { }
    )
  }
}
