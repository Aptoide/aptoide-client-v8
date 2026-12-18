package com.aptoide.android.aptoidegames.home

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.material.Divider
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import cm.aptoide.pt.extensions.PreviewAll
import cm.aptoide.pt.extensions.runPreviewable
import cm.aptoide.pt.feature_apps.data.App
import cm.aptoide.pt.feature_apps.data.randomApp
import cm.aptoide.pt.feature_campaigns.toAptoideMMPCampaign
import cm.aptoide.pt.feature_editorial.domain.ArticleMeta
import cm.aptoide.pt.feature_editorial.domain.randomArticleMeta
import cm.aptoide.pt.feature_editorial.presentation.ArticleListUiState
import cm.aptoide.pt.feature_home.domain.Bundle
import cm.aptoide.pt.feature_home.domain.randomBundle
import com.aptoide.android.aptoidegames.AptoideFeatureGraphicImage
import com.aptoide.android.aptoidegames.analytics.presentation.AnalyticsContext
import com.aptoide.android.aptoidegames.analytics.presentation.withItemPosition
import com.aptoide.android.aptoidegames.drawables.icons.getBonusIconRight
import com.aptoide.android.aptoidegames.editorial.AGInjectionsProvider
import com.aptoide.android.aptoidegames.editorial.ArticleBadge
import com.aptoide.android.aptoidegames.editorial.EditorialBundleHeader
import com.aptoide.android.aptoidegames.editorial.WithEditorialUTM
import com.aptoide.android.aptoidegames.editorial.buildEditorialRoute
import com.aptoide.android.aptoidegames.editorial.rememberEditorialRow
import com.aptoide.android.aptoidegames.experiments.ExperimentSlot
import com.aptoide.android.aptoidegames.experiments.homeEditorial
import com.aptoide.android.aptoidegames.feature_apps.presentation.rememberBundleAnalytics
import com.aptoide.android.aptoidegames.installer.presentation.AppIconWProgress
import com.aptoide.android.aptoidegames.installer.presentation.InstallViewShort
import com.aptoide.android.aptoidegames.installer.presentation.ProgressText
import com.aptoide.android.aptoidegames.installer.presentation.reportingCampaignClick
import com.aptoide.android.aptoidegames.mmp.UTMContext
import com.aptoide.android.aptoidegames.theme.AGTypography
import com.aptoide.android.aptoidegames.theme.AptoideTheme
import com.aptoide.android.aptoidegames.theme.CardShape
import com.aptoide.android.aptoidegames.theme.FixedColors
import com.aptoide.android.aptoidegames.theme.Palette

/**
 * The Editorial row in the slot of [homeEditorial]. [row] draws today's row when `appCard`
 * is false: in control, for a user outside the test and while the arm is read, so nothing
 * disappears meanwhile.
 */
@Composable
internal fun HomeEditorialSlot(
  navigate: (String) -> Unit,
  row: @Composable (appCard: Boolean, navigate: (String) -> Unit, modifier: Modifier) -> Unit,
) = ExperimentSlot(
  experiment = homeEditorial,
  surface = HOME_EDITORIAL_SURFACE,
  navigate = navigate,
  placeholder = { row(false, navigate, Modifier) },
) { arm, navigateTo, seen ->
  row(arm == HOME_EDITORIAL_APP_CARD, navigateTo, seen)
}

/**
 * The `app_card` arm of the Editorial row: the row's header, then its first article as one
 * card as wide as the screen, with the app the article is about and its Install button.
 *
 * It reads the same articles as today's row, under the same UTM, and [modifier] goes where
 * today's row takes it: on what is drawn once there is an article, so the row counts as seen
 * in the same states in both arms.
 */
@Composable
internal fun EditorialAppCardBundle(
  bundle: Bundle,
  navigate: (String) -> Unit,
  modifier: Modifier = Modifier,
  spaceBy: Int = 0,
  readsV7: Boolean = false,
) {
  val uiState = rememberEditorialRow(bundle = bundle, subtype = null, readsV7 = readsV7)
  WithEditorialUTM(navigate = navigate) { navigate ->
    EditorialAppCardContent(
      uiState = uiState,
      bundle = bundle,
      navigate = navigate,
      modifier = modifier,
      spaceBy = spaceBy,
      app = { article -> rememberEditorialApp(article) },
    )
  }
}

@Composable
private fun EditorialAppCardContent(
  uiState: ArticleListUiState,
  bundle: Bundle,
  navigate: (String) -> Unit,
  modifier: Modifier = Modifier,
  spaceBy: Int = 0,
  app: @Composable (ArticleMeta) -> EditorialAppUiState,
) {
  when (uiState) {
    ArticleListUiState.Empty,
    ArticleListUiState.Error,
    ArticleListUiState.NoConnection,
      -> Unit

    ArticleListUiState.Loading -> {
      LoadingBundleView(height = 240.dp)
      Spacer(Modifier.size(spaceBy.dp))
    }

    is ArticleListUiState.Idle -> {
      val article = uiState.articles.firstOrNull() ?: return
      Column(modifier = modifier) {
        EditorialBundleHeader(bundle = bundle, subtype = null, navigate = navigate)
        EditorialAppCard(
          article = article,
          app = app(article),
          onArticleClick = { navigate(buildEditorialRoute(article).withItemPosition(0)) },
          navigate = navigate,
        )
      }
      Spacer(Modifier.size(spaceBy.dp))
    }
  }
}

@Composable
private fun EditorialAppCard(
  article: ArticleMeta,
  app: EditorialAppUiState,
  onArticleClick: () -> Unit,
  navigate: (String) -> Unit,
) {
  Column(
    modifier = Modifier
      .padding(horizontal = 16.dp)
      .fillMaxWidth()
      .clip(CardShape)
      .background(Palette.GreyDark)
  ) {
    Column(
      modifier = Modifier
        .semantics(mergeDescendants = true) { }
        .clickable(onClick = onArticleClick)
        .fillMaxWidth()
    ) {
      Box(modifier = Modifier.fillMaxWidth()) {
        AptoideFeatureGraphicImage(
          modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(280f / 136f),
          data = article.image,
          contentDescription = null,
        )
        ArticleBadge(article)
      }
      Text(
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp),
        text = article.title,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        style = AGTypography.InputsL,
        color = Palette.White,
      )
      Text(
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 16.dp),
        text = article.summary,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        style = AGTypography.SmallGames,
        color = Palette.GreyLight,
      )
    }
    when (app) {
      // The line's place is kept while the article is read, so the card does not grow later
      EditorialAppUiState.Loading -> Spacer(Modifier.height(APP_LINE_HEIGHT + HAIRLINE))

      is EditorialAppUiState.Found -> {
        // Grey is the same in both themes: the background's colour would not show on the
        // card in Aptoide's light theme
        Divider(color = Palette.Grey, thickness = HAIRLINE)
        EditorialAppLine(app = app.app, navigate = navigate)
      }

      EditorialAppUiState.None -> Unit
    }
  }
}

/**
 * The app of the article, in a line of its own: a tap opens its page as a home row's item
 * does, and its button installs it or hands over to that page.
 */
@Composable
private fun EditorialAppLine(
  app: App,
  navigate: (String) -> Unit,
) {
  val analyticsContext = AnalyticsContext.current
  val utmContext = UTMContext.current
  val bundleAnalytics = rememberBundleAnalytics()
  val openApp = {
    bundleAnalytics.sendAppPromoClick(
      app = app,
      analyticsContext = analyticsContext.copy(itemPosition = 0)
    )
    navigate(editorialAppRoute(app))
  }
  Row(
    modifier = Modifier
      .semantics(mergeDescendants = true) { }
      .clickable {
        app.campaigns?.toAptoideMMPCampaign()?.sendClickEvent(utmContext)
        openApp()
      }
      .fillMaxWidth()
      .height(APP_LINE_HEIGHT)
      .padding(horizontal = 16.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Box(contentAlignment = Alignment.TopEnd) {
      AppIconWProgress(
        app = app,
        contentDescription = null,
        modifier = Modifier.size(APP_ICON_SIZE),
      )
      if (app.isAppCoins) {
        Image(
          imageVector = getBonusIconRight(
            iconColor = Palette.Primary,
            outlineColor = FixedColors.Dark,
            backgroundColor = Palette.Secondary
          ),
          contentDescription = null,
          // Half the icon, as the 32 dp gift is on the 64 dp icons of the lists
          modifier = Modifier.size(APP_ICON_SIZE / 2),
        )
      }
    }
    Column(
      modifier = Modifier
        .padding(horizontal = 12.dp)
        .weight(1f),
    ) {
      Text(
        modifier = Modifier.wrapContentHeight(unbounded = true),
        text = app.name,
        color = Palette.White,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        style = AGTypography.DescriptionGames,
      )
      ProgressText(
        modifier = Modifier.wrapContentHeight(unbounded = true, align = Alignment.Top),
        app = app,
        showVersionName = false,
        idle = { JustArrivedFactsLine(facts = app.editorialAppFacts()) },
      )
    }
    InstallViewShort(app = app, onNavigateToAppView = openApp.reportingCampaignClick(app))
  }
}

/**
 * The app the article of [article] is about, read once for the card, as the article's
 * screen reads it.
 */
@Composable
private fun rememberEditorialApp(article: ArticleMeta): EditorialAppUiState = runPreviewable(
  preview = { EditorialAppUiState.Found(randomApp) },
  real = {
    val injectionsProvider = hiltViewModel<AGInjectionsProvider>()
    val source = article.articleSource()
    val vm: EditorialAppViewModel = viewModel(
      // One per article: two rows with articles of their own do not share one
      key = "editorialApp/$source",
      factory = object : ViewModelProvider.Factory {
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
          @Suppress("UNCHECKED_CAST")
          return EditorialAppViewModel(
            source = source,
            getDetails = injectionsProvider.articleUseCase::getDetails,
          ) as T
        }
      }
    )
    val uiState by vm.uiState.collectAsState()
    uiState
  }
)

private val APP_ICON_SIZE = 40.dp
private val APP_LINE_HEIGHT = 72.dp
private val HAIRLINE = 1.dp

@PreviewAll
@Composable
private fun EditorialAppCardPreview() {
  AptoideTheme {
    Column {
      listOf(
        EditorialAppUiState.Found(randomApp.copy(isAppCoins = true)),
        EditorialAppUiState.Loading,
        EditorialAppUiState.None,
      ).forEach { state ->
        EditorialAppCardContent(
          uiState = ArticleListUiState.Idle(listOf(randomArticleMeta)),
          bundle = randomBundle,
          navigate = {},
          spaceBy = 16,
          app = { state },
        )
      }
    }
  }
}
