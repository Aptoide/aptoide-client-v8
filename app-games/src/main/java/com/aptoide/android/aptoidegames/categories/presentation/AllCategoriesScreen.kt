package com.aptoide.android.aptoidegames.categories.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.semantics.CollectionInfo
import androidx.compose.ui.semantics.collectionInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.unit.dp
import androidx.navigation.NavType
import androidx.navigation.navArgument
import cm.aptoide.pt.extensions.PreviewDark
import cm.aptoide.pt.extensions.ScreenData
import cm.aptoide.pt.feature_categories.presentation.AllCategoriesUiState
import cm.aptoide.pt.feature_categories.presentation.AllCategoriesUiStateProvider
import cm.aptoide.pt.feature_categories.presentation.rememberAllCategories
import com.aptoide.android.aptoidegames.AptoideAsyncImage
import com.aptoide.android.aptoidegames.BuildConfig
import com.aptoide.android.aptoidegames.R
import com.aptoide.android.aptoidegames.analytics.presentation.AnalyticsContext
import com.aptoide.android.aptoidegames.analytics.presentation.rememberGeneralAnalytics
import com.aptoide.android.aptoidegames.analytics.presentation.withAnalytics
import com.aptoide.android.aptoidegames.analytics.presentation.withItemPosition
import com.aptoide.android.aptoidegames.categories.presentation.CategoriesGridConstants.GRID_COLUMNS
import com.aptoide.android.aptoidegames.error_views.GenericErrorView
import com.aptoide.android.aptoidegames.error_views.NoConnectionView
import com.aptoide.android.aptoidegames.experiments.ExperimentSlot
import com.aptoide.android.aptoidegames.experiments.browseCategories
import com.aptoide.android.aptoidegames.home.LoadingView
import com.aptoide.android.aptoidegames.home.rememberBottomBarMenuScrollState
import com.aptoide.android.aptoidegames.percentEncoded
import com.aptoide.android.aptoidegames.theme.AGTypography
import com.aptoide.android.aptoidegames.theme.AptoideTheme
import com.aptoide.android.aptoidegames.theme.Palette
import com.aptoide.android.aptoidegames.toolbar.AppGamesTopBar

private const val titleArg = "title"
private const val genreArg = "genre"
private const val allCategoriesRoute = "allCategories"
private val allCategoriesArguments = listOf(
  navArgument(titleArg) {
    type = NavType.StringType
    nullable = true
  },
  navArgument(genreArg) {
    type = NavType.StringType
    nullable = true
  },
)

fun allCategoriesScreen() = ScreenData.withAnalytics(
  route = "$allCategoriesRoute?$titleArg={$titleArg}&$genreArg={$genreArg}",
  screenAnalyticsName = "SeeAll",
  arguments = allCategoriesArguments
) { arguments, navigate, navigateBack ->
  val categoriesBundleTitle = arguments?.getString(titleArg)
  // The genre a "See all" or a genre of the home opened this screen on: two columns only
  val genre = arguments?.getString(genreArg)
  val (uiState, reload) = rememberAllCategories()

  ExperimentSlot(
    experiment = browseCategories,
    surface = CATEGORIES_SURFACE,
    navigate = navigate,
    placeholder = { LoadingView() },
  ) { arm, navigateTo, seen ->
    when (arm) {
      TWO_COLUMNS -> TwoColumnsCategoriesScreen(
        title = categoriesBundleTitle,
        openedWith = genre,
        uiState = uiState,
        onError = reload,
        navigateBack = navigateBack,
        navigate = navigateTo,
        modifier = seen,
      )

      else -> AllCategoriesScreen(
        title = categoriesBundleTitle,
        uiState = uiState,
        onError = reload,
        navigateBack = navigateBack,
        navigate = navigateTo,
        modifier = seen,
      )
    }
  }
}

/**
 * The route of the categories screen: under [categoriesBundleTitle] when the row that opens it
 * has one, and on [genre] (a category's slug) when it is opened on one. Both travel
 * percent-encoded, so that a title with a "&" cannot end the argument it is in.
 */
fun buildAllCategoriesRoute(
  categoriesBundleTitle: String? = null,
  genre: String? = null,
): String {
  val arguments = listOfNotNull(
    categoriesBundleTitle?.takeIf { it.isNotEmpty() }
      ?.let { "$titleArg=${it.percentEncoded()}" },
    genre?.takeIf { it.isNotEmpty() }
      ?.let { "$genreArg=${it.percentEncoded()}" },
  )
  return when {
    arguments.isEmpty() -> allCategoriesRoute
    else -> "$allCategoriesRoute?${arguments.joinToString("&")}"
  }
}

@Composable
fun AllCategoriesScreen(
  title: String?,
  uiState: AllCategoriesUiState,
  onError: () -> Unit,
  navigateBack: () -> Unit,
  navigate: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  val analyticsContext = AnalyticsContext.current
  val generalAnalytics = rememberGeneralAnalytics()

  AllCategoriesViewContent(modifier = modifier) {
    AppGamesTopBar(
      navigateBack = {
        generalAnalytics.sendBackButtonClick(analyticsContext)
        navigateBack()
      },
      title = title
    )
    AllCategoriesView(
      uiState = uiState,
      navigate = navigate,
      onError = onError
    )
  }
}

@Composable
fun AllCategoriesView(
  uiState: AllCategoriesUiState,
  navigate: (String) -> Unit,
  onError: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val analyticsContext = AnalyticsContext.current
  val categoriesAnalytics = rememberCategoriesAnalytics()

  when (uiState) {
    is AllCategoriesUiState.Loading -> LoadingView(modifier = modifier)
    is AllCategoriesUiState.NoConnection -> NoConnectionView(
      onRetryClick = onError,
      modifier = modifier
    )

    is AllCategoriesUiState.Error -> GenericErrorView(onError, modifier = modifier)
    is AllCategoriesUiState.Idle -> CategoryList(
      size = uiState.categories.size,
      modifier = modifier,
    ) {
      itemsIndexed(
        uiState.categories,
        key = { _, category -> category.name }
      ) { index, category ->
        CategoryLargeItem(
          title = category.title,
          icon = category.icon,
          onClick = {
            categoriesAnalytics.sendCategoryClick(category.name, analyticsContext)
            navigate(
              buildCategoryDetailRoute(category.title, category.name)
                .withItemPosition(index)
            )
          }
        )
      }
    }
  }
}

@Composable
fun AllCategoriesViewContent(
  modifier: Modifier = Modifier,
  content: @Composable ColumnScope.() -> Unit,
) {
  Column(
    modifier = modifier
      .fillMaxWidth()
      .fillMaxHeight(),
    horizontalAlignment = Alignment.CenterHorizontally
  ) {
    content()
  }
}

@Composable
fun CategoryList(
  size: Int,
  modifier: Modifier = Modifier,
  content: LazyGridScope.() -> Unit,
) {
  LazyVerticalGrid(
    state = rememberBottomBarMenuScrollState(
      state = rememberLazyGridState(),
      route = allCategoriesRoute
    ),
    modifier = modifier
      .semantics { collectionInfo = CollectionInfo(size, GRID_COLUMNS) }
      .wrapContentSize(Alignment.TopCenter),
    columns = GridCells.Fixed(2),
    contentPadding = PaddingValues(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 72.dp),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    content()
  }
}

@Composable
fun CategoryLargeItem(
  title: String,
  icon: String?,
  onClick: () -> Unit = {},
) {
  val isVanilla = BuildConfig.FLAVOR_brand == "vanilla"
  val tileShape: Shape = if (isVanilla) RoundedCornerShape(24.dp) else RectangleShape
  val labelColor = if (isVanilla) Palette.White else Palette.Primary
  Column(
    horizontalAlignment = Alignment.CenterHorizontally,
    modifier = Modifier
      .semantics(mergeDescendants = true) { }
      .clip(tileShape)
      .clickable(onClick = onClick)
      .aspectRatio(160f / 184f)
      .background(color = Palette.Primary.copy(alpha = 0.1f))
  ) {
    Spacer(modifier = Modifier.weight(1f))
    AptoideAsyncImage(
      modifier = Modifier
        .size(72.dp),
      data = icon ?: R.drawable.category_default_icon,
      placeholder = false,
      contentDescription = null,
      colorFilter = ColorFilter.tint(Palette.Primary)
    )
    Text(
      modifier = Modifier
        .defaultMinSize(minHeight = 24.dp)
        .weight(1f)
        .padding(top = 16.dp),
      text = title,
      textAlign = TextAlign.Center,
      maxLines = 2,
      overflow = TextOverflow.Ellipsis,
      color = labelColor,
      style = AGTypography.InputsL
    )
  }
}

@PreviewDark
@Composable
fun PreviewAllCategoriesView(
  @PreviewParameter(AllCategoriesUiStateProvider::class) uiState: AllCategoriesUiState,
) {
  AptoideTheme {
    AllCategoriesScreen(
      title = "Categories",
      uiState = uiState,
      onError = {},
      navigateBack = { },
      navigate = {}
    )
  }
}

private object CategoriesGridConstants {
  const val GRID_COLUMNS = 2
}
