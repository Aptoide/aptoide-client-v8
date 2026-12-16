package com.aptoide.android.aptoidegames.categories.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.semantics.CollectionInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.collectionInfo
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import cm.aptoide.pt.extensions.PreviewDark
import cm.aptoide.pt.extensions.PreviewLight
import cm.aptoide.pt.extensions.runPreviewable
import cm.aptoide.pt.feature_apps.presentation.pagedCategoryApps
import cm.aptoide.pt.feature_categories.domain.Category
import cm.aptoide.pt.feature_categories.presentation.AllCategoriesUiState
import cm.aptoide.pt.feature_categories.presentation.AllCategoriesUiStateProvider
import com.aptoide.android.aptoidegames.R
import com.aptoide.android.aptoidegames.analytics.dto.AnalyticsUIContext
import com.aptoide.android.aptoidegames.analytics.presentation.AnalyticsContext
import com.aptoide.android.aptoidegames.analytics.presentation.OverrideAnalyticsContext
import com.aptoide.android.aptoidegames.analytics.presentation.rememberGeneralAnalytics
import com.aptoide.android.aptoidegames.error_views.GenericErrorView
import com.aptoide.android.aptoidegames.error_views.NoConnectionView
import com.aptoide.android.aptoidegames.experiments.ExperimentsProvider
import com.aptoide.android.aptoidegames.experiments.browseCategories
import com.aptoide.android.aptoidegames.home.LoadingView
import com.aptoide.android.aptoidegames.theme.AGTypography
import com.aptoide.android.aptoidegames.theme.AptoideTheme
import com.aptoide.android.aptoidegames.theme.Palette
import com.aptoide.android.aptoidegames.toolbar.AppGamesTopBar
import kotlinx.coroutines.flow.first

private val RAIL_WIDTH = 92.dp
private val RAIL_ITEM_MIN_HEIGHT = 48.dp

/**
 * The arm of [browseCategories] this user sees, for an entry point outside the categories
 * screen: it only decides where the entry leads, and counts no exposure (the screen it opens
 * does). Null until the arm is decided, which entries treat as control.
 */
@Composable
internal fun rememberBrowseCategoriesArm(): String? = runPreviewable(
  preview = { browseCategories.control },
  real = {
    val provider = hiltViewModel<ExperimentsProvider>()
    val assignment by produceState(provider.assignments.decided(browseCategories)) {
      value = provider.assignments.of(browseCategories)
    }
    assignment?.arm
  }
)

/** The categories screen in two columns, under the title of the row that opened it, if any. */
@Composable
internal fun TwoColumnsCategoriesScreen(
  title: String?,
  openedWith: String?,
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
    TwoColumnsCategoriesView(
      uiState = uiState,
      openedWith = openedWith,
      onError = onError,
      navigate = navigate,
    )
  }
}

/**
 * Every genre in a rail on the left, and on the right the games of the one picked: the genre
 * [openedWith] names, else the first. Without the genres, the screen's own states.
 */
@Composable
internal fun TwoColumnsCategoriesView(
  uiState: AllCategoriesUiState,
  openedWith: String?,
  onError: () -> Unit,
  navigate: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  when (uiState) {
    is AllCategoriesUiState.Loading -> LoadingView(modifier = modifier)
    is AllCategoriesUiState.NoConnection -> NoConnectionView(
      onRetryClick = onError,
      modifier = modifier
    )

    is AllCategoriesUiState.Error -> GenericErrorView(onError, modifier = modifier)
    // No genre at all leaves nothing to browse: as a failure to read them, it can be retried
    is AllCategoriesUiState.Idle -> if (uiState.categories.isEmpty()) {
      GenericErrorView(onError, modifier = modifier)
    } else {
      GenresAndGames(
        genres = uiState.categories,
        openedWith = openedWith,
        navigate = navigate,
        modifier = modifier,
      )
    }
  }
}

@Composable
private fun GenresAndGames(
  genres: List<Category>,
  openedWith: String?,
  navigate: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  val analyticsContext = AnalyticsContext.current
  val categoriesAnalytics = rememberCategoriesAnalytics()
  // The name the user picked, kept through rotation and a trip to an app's page
  var picked by rememberSaveable { mutableStateOf<String?>(null) }
  val selected = genres.selectedGenre(saved = picked, openedWith = openedWith) ?: return
  val selectedIndex = genres.indexOf(selected)

  Row(modifier = modifier.fillMaxSize()) {
    GenreRail(
      genres = genres,
      selectedIndex = selectedIndex,
      onSelect = { index, genre ->
        if (genre.name != selected.name) {
          categoriesAnalytics.sendCategoryClick(
            categoryName = genre.name,
            analyticsContext = analyticsContext.copy(itemPosition = index)
          )
          picked = genre.name
        }
      }
    )
    Box(
      modifier = Modifier
        .width(1.dp)
        .fillMaxHeight()
        .background(Palette.GreyDark)
    )
    // A genre's list starts at its top each time it is picked; its pages are kept by its own
    // ViewModel, keyed by the genre, for as long as the screen lives
    key(selected.name) {
      GenreGames(
        genre = selected,
        listContext = analyticsContext.forGenreList(
          selectedIndex = selectedIndex,
          openedWith = selected.name == openedWith
        ),
        navigate = navigate,
        modifier = Modifier.weight(1f),
      )
    }
  }
}

@Composable
private fun GenreRail(
  genres: List<Category>,
  selectedIndex: Int,
  onSelect: (Int, Category) -> Unit,
) {
  val state = rememberLazyListState()
  LaunchedEffect(selectedIndex) { state.bringFullyIntoView(selectedIndex) }

  LazyColumn(
    state = state,
    modifier = Modifier
      .width(RAIL_WIDTH)
      .fillMaxHeight()
      .semantics { collectionInfo = CollectionInfo(genres.size, 1) },
  ) {
    itemsIndexed(genres, key = { _, genre -> genre.name }) { index, genre ->
      GenreRailItem(
        title = genre.title,
        selected = index == selectedIndex,
        onClick = { onSelect(index, genre) },
      )
    }
  }
}

// Scrolls the rail only when the genre is not wholly on screen, once the rail is laid out
private suspend fun LazyListState.bringFullyIntoView(index: Int) {
  val layout = snapshotFlow { layoutInfo }.first { it.visibleItemsInfo.isNotEmpty() }
  val shown = layout.visibleItemsInfo.find { it.index == index }
  val whole = shown != null && shown.offset >= layout.viewportStartOffset &&
    shown.offset + shown.size <= layout.viewportEndOffset
  if (!whole) animateScrollToItem(index)
}

@Composable
private fun GenreRailItem(
  title: String,
  selected: Boolean,
  onClick: () -> Unit,
) {
  val background = if (selected) {
    Modifier.background(Palette.Primary.copy(alpha = 0.1f))
  } else {
    Modifier
  }
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .heightIn(min = RAIL_ITEM_MIN_HEIGHT)
      .height(IntrinsicSize.Min)
      .selectable(selected = selected, role = Role.Tab, onClick = onClick)
      .then(background),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Box(
      modifier = Modifier
        .width(3.dp)
        .fillMaxHeight()
        .then(if (selected) Modifier.background(Palette.Primary) else Modifier)
    )
    Text(
      text = title,
      modifier = Modifier.padding(start = 8.dp, end = 8.dp, top = 12.dp, bottom = 12.dp),
      // A long name goes on to a second line, hyphenated rather than cut where it must break
      style = AGTypography.InputsS.copy(
        hyphens = Hyphens.Auto,
        lineBreak = LineBreak.Paragraph
      ),
      color = if (selected) Palette.Primary else Palette.White,
    )
  }
}

/**
 * The picked genre's header and its games, as its category screen lists them and reporting
 * as that screen ([listContext]), so that a download from here reads as one from there.
 */
@Composable
private fun GenreGames(
  genre: Category,
  listContext: AnalyticsUIContext,
  navigate: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  OverrideAnalyticsContext(context = listContext, navigate = navigate) { navigateTo ->
    Column(modifier = modifier.fillMaxHeight()) {
      GenreHeader(title = genre.title, appCount = genre.appCount)
      // The list, its paging and its native ad need Hilt: a preview shows it loading
      runPreviewable(
        preview = { LoadingView() },
        real = {
          val apps = pagedCategoryApps(genre.name)
          CategoryAppsView(
            categoryName = genre.name,
            uiState = apps.uiState,
            onError = apps.reload,
            onLoadMore = apps.loadMore,
            navigate = navigateTo,
          )
        }
      )
    }
  }
}

@Composable
private fun GenreHeader(
  title: String,
  appCount: Int?,
) {
  val locale = LocalConfiguration.current.locales[0]
  val count = gamesCount(appCount = appCount, locale = locale)
  Column(
    modifier = Modifier
      .fillMaxWidth()
      .padding(start = 16.dp, end = 16.dp, top = 16.dp)
      .semantics(mergeDescendants = true) { heading() }
  ) {
    Text(
      text = title,
      style = AGTypography.Title,
      color = Palette.White,
      maxLines = 2,
      overflow = TextOverflow.Ellipsis,
    )
    count?.let {
      Text(
        text = pluralStringResource(R.plurals.categories_games_count, it.quantity, it.formatted),
        modifier = Modifier.padding(top = 4.dp),
        style = AGTypography.SmallGames,
        color = Palette.GreyLight,
      )
    }
  }
}

@PreviewDark
@Composable
private fun TwoColumnsCategoriesDarkPreview(
  @PreviewParameter(AllCategoriesUiStateProvider::class) uiState: AllCategoriesUiState,
) {
  AptoideTheme {
    TwoColumnsCategoriesScreen(
      title = "Categories",
      openedWith = null,
      uiState = uiState,
      onError = {},
      navigateBack = {},
      navigate = {},
    )
  }
}

@PreviewLight
@Composable
private fun TwoColumnsCategoriesLightPreview(
  @PreviewParameter(AllCategoriesUiStateProvider::class) uiState: AllCategoriesUiState,
) {
  AptoideTheme(darkTheme = false) {
    TwoColumnsCategoriesScreen(
      title = "Categories",
      openedWith = null,
      uiState = uiState,
      onError = {},
      navigateBack = {},
      navigate = {},
    )
  }
}
