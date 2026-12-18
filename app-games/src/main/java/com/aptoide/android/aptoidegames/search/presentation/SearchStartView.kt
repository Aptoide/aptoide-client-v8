package com.aptoide.android.aptoidegames.search.presentation

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CollectionInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.collectionInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import cm.aptoide.pt.extensions.PreviewAll
import cm.aptoide.pt.extensions.runPreviewable
import cm.aptoide.pt.feature_apps.data.App
import cm.aptoide.pt.feature_apps.data.randomApp
import cm.aptoide.pt.feature_campaigns.toAptoideMMPCampaign
import cm.aptoide.pt.feature_categories.domain.Category
import cm.aptoide.pt.feature_categories.presentation.AllCategoriesUiState
import cm.aptoide.pt.feature_categories.presentation.rememberAllCategories
import com.aptoide.android.aptoidegames.R
import com.aptoide.android.aptoidegames.ads.search.SearchAdOpportunity
import com.aptoide.android.aptoidegames.ads.search.SearchAdSlotViewModel
import com.aptoide.android.aptoidegames.analytics.presentation.AnalyticsContext
import com.aptoide.android.aptoidegames.analytics.presentation.OverrideAnalyticsBundleMeta
import com.aptoide.android.aptoidegames.analytics.presentation.OverrideAnalyticsContext
import com.aptoide.android.aptoidegames.categories.presentation.rememberCategoriesAnalytics
import com.aptoide.android.aptoidegames.design_system.Chip
import com.aptoide.android.aptoidegames.drawables.icons.getBonusIconRight
import com.aptoide.android.aptoidegames.drawables.icons.getClose
import com.aptoide.android.aptoidegames.feature_apps.presentation.rememberBundleAnalytics
import com.aptoide.android.aptoidegames.gamegenie.presentation.composables.AskGameGenieEntry
import com.aptoide.android.aptoidegames.home.LoadingBundleView
import com.aptoide.android.aptoidegames.installer.presentation.AppIconWProgress
import com.aptoide.android.aptoidegames.installer.presentation.InstallViewShort
import com.aptoide.android.aptoidegames.mmp.LocalUTMInfo
import com.aptoide.android.aptoidegames.mmp.UTMContext
import com.aptoide.android.aptoidegames.mmp.WithUTM
import com.aptoide.android.aptoidegames.search.SearchType
import com.aptoide.android.aptoidegames.theme.AGTypography
import com.aptoide.android.aptoidegames.theme.AptoideTheme
import com.aptoide.android.aptoidegames.theme.FixedColors
import com.aptoide.android.aptoidegames.theme.Palette

private val POPULAR_ICON_MAX_SIZE = 72.dp
private val POPULAR_BUTTON_HEIGHT = 32.dp
private val POPULAR_ROW_GAP = 16.dp
private val POPULAR_CELL_SPACING = 8.dp

// An install button's padding on each side of its label (AGButton)
private val BUTTON_LABEL_PADDING = 16.dp

// The touch target of the mark that removes a recent search, drawn over the end of its chip:
// as wide as the mark with the space on both its sides (4 + 12 + 16), so that it covers none
// of the term, which a tap searches, and a finger tall
private val REMOVE_TOUCH_WIDTH = 32.dp
private val REMOVE_TOUCH_HEIGHT = 48.dp
private val REMOVE_MARK_SIZE = 12.dp

/**
 * The search start screen of the arm with apps: the recent searches as chips, the popular apps
 * to install from where they are, the genres to browse, GameGenie and the ad. One list, as
 * today's screen is.
 *
 * @param navigate the navigation of the slot it is drawn in: everything opened from here goes
 *   through it.
 */
@Composable
internal fun SearchStartView(
  searchHistory: List<String>,
  onSelectSearchSuggestion: (String, SearchType, Int) -> Unit,
  onRemoveSuggestion: (String) -> Unit,
  navigate: (String) -> Unit,
  modifier: Modifier = Modifier,
  onAskGameGenie: (() -> Unit)? = null,
  searchAdSlot: SearchAdSlotViewModel? = null,
) {
  val popularApps = rememberPopularApps()
  val (categoriesState, _) = rememberAllCategories()
  val categories = remember(categoriesState) {
    browseCategories((categoriesState as? AllCategoriesUiState.Idle)?.categories.orEmpty())
  }
  // As today's screen does: the ad is composed once the slot has a decision
  val decision = searchAdSlot?.decision?.collectAsState()?.value

  LazyColumn(modifier = modifier.fillMaxSize()) {
    if (searchHistory.isNotEmpty()) {
      item(key = "recent_searches") {
        RecentSearchChips(
          searches = searchHistory,
          onSelect = { index, term -> onSelectSearchSuggestion(term, SearchType.RECENT, index) },
          onRemove = onRemoveSuggestion,
        )
      }
    }
    when {
      // Until they arrive the block keeps the height of a row, so that nothing below it jumps
      popularApps == null -> item(key = "popular_apps_loading") {
        Column {
          SearchSuggestionHeader(
            title = stringResource(R.string.search_popular_now_title),
            modifier = Modifier.padding(top = 8.dp),
          )
          LoadingBundleView(height = popularRowHeight(POPULAR_ICON_MAX_SIZE))
        }
      }

      popularApps.isNotEmpty() -> item(key = "popular_apps") {
        PopularApps(apps = popularApps, navigate = navigate)
      }
    }
    if (categories.isNotEmpty()) {
      item(key = "browse_categories") {
        BrowseCategories(categories = categories, navigate = navigate)
      }
    }
    onAskGameGenie?.let {
      item(key = "ask_game_genie") {
        AskGameGenieEntry(
          onClick = it,
          modifier = Modifier.padding(top = 8.dp, bottom = 8.dp),
        )
      }
    }
    if (decision != null && searchAdSlot != null) {
      item(key = "search_ad_opportunity") {
        SearchAdOpportunity(decision = decision, slot = searchAdSlot)
      }
    }
  }
}

@Composable
private fun rememberPopularApps(): List<App>? = runPreviewable(
  preview = { List(8) { randomApp } },
  real = {
    val viewModel = hiltViewModel<PopularAppsViewModel>()
    val apps by viewModel.apps.collectAsState()
    apps
  }
)

/** The recent searches, one row of chips that scrolls sideways. */
@Composable
private fun RecentSearchChips(
  searches: List<String>,
  onSelect: (Int, String) -> Unit,
  onRemove: (String) -> Unit,
) {
  val rowState = rememberLazyListState()
  // A search made again becomes the first of the row. The row follows the chip it was showing
  // and would leave the newest search off screen: it goes back to its start instead
  LaunchedEffect(searches.firstOrNull()) { rowState.scrollToItem(0) }
  LazyRow(
    modifier = Modifier
      .fillMaxWidth()
      .semantics { collectionInfo = CollectionInfo(1, searches.size) },
    state = rowState,
    horizontalArrangement = Arrangement.spacedBy(8.dp),
    contentPadding = PaddingValues(horizontal = 16.dp),
  ) {
    itemsIndexed(searches, key = { _, term -> term }) { index, term ->
      RecentSearchChip(
        term = term,
        onSelect = { onSelect(index, term) },
        onRemove = { onRemove(term) },
      )
    }
  }
}

/**
 * A recent search: a tap searches it again, a tap on its mark removes it. The mark is small in
 * a chip 32 dp tall; its touch target is a finger tall over the end of the chip, which
 * stays the size it is.
 */
@Composable
private fun RecentSearchChip(
  term: String,
  onSelect: () -> Unit,
  onRemove: () -> Unit,
) {
  val removeLabel = stringResource(R.string.search_remove_from_recent_talkback)
  Box(contentAlignment = Alignment.CenterEnd) {
    Chip(
      title = term,
      onClick = onSelect,
      trailing = {
        Icon(
          imageVector = getClose(Palette.White),
          contentDescription = null,
          tint = Palette.GreyLight,
          modifier = Modifier.size(REMOVE_MARK_SIZE),
        )
      },
    )
    // Drawn after the chip, so that it takes the taps on the end of the chip
    Box(
      modifier = Modifier
        .size(width = REMOVE_TOUCH_WIDTH, height = REMOVE_TOUCH_HEIGHT)
        .semantics {
          role = Role.Button
          contentDescription = removeLabel
        }
        .clickable(onClick = onRemove)
    )
  }
}

/**
 * The popular apps, as a grid of at most two rows. Under their own placement, with their place,
 * and with no search: they are not the results of the term the screen last searched.
 */
@Composable
private fun PopularApps(
  apps: List<App>,
  navigate: (String) -> Unit,
) {
  CompositionLocalProvider(LocalUTMInfo provides UTMContext.current.withoutSearchTerm()) {
    WithUTM(content = POPULAR_APPS_UTM_CONTENT, navigate = navigate) { navigateWithUtm ->
      OverrideAnalyticsBundleMeta(
        bundleMeta = POPULAR_APPS_META,
        navigate = navigateWithUtm,
      ) { navigateNamed ->
        Column {
          SearchSuggestionHeader(
            title = stringResource(R.string.search_popular_now_title),
            modifier = Modifier.padding(top = 8.dp),
          )
          PopularAppsGrid(apps = apps, navigate = navigateNamed)
        }
      }
    }
  }
}

@Composable
private fun PopularAppsGrid(
  apps: List<App>,
  navigate: (String) -> Unit,
) {
  val analyticsContext = AnalyticsContext.current
  val utmContext = UTMContext.current
  val bundleAnalytics = rememberBundleAnalytics()
  val minCellWidth = rememberInstallButtonWidth()

  BoxWithConstraints(
    modifier = Modifier
      .fillMaxWidth()
      .padding(horizontal = 16.dp),
  ) {
    val columns = popularColumns(maxWidth, minCellWidth)
    val rows = popularRows(apps, columns)
    Column(verticalArrangement = Arrangement.spacedBy(POPULAR_ROW_GAP)) {
      rows.forEachIndexed { rowIndex, row ->
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(POPULAR_CELL_GAP),
        ) {
          row.forEachIndexed { columnIndex, app ->
            val index = popularCellIndex(row = rowIndex, column = columnIndex, columns = columns)
            // An install from the button reports the app's place, and no search
            OverrideAnalyticsContext(
              transform = { it.forPopularApp(index) },
              navigate = navigate,
            ) { navigateFromCell ->
              PopularAppCell(
                app = app,
                onOpen = {
                  app.campaigns?.toAptoideMMPCampaign()?.sendClickEvent(utmContext)
                  openPopularApp(app, index, analyticsContext, bundleAnalytics, navigateFromCell)
                },
                modifier = Modifier.weight(1f),
              )
            }
          }
          // A short last row keeps the cells the width of the others
          repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
        }
      }
    }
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
  )
  val measurer = rememberTextMeasurer()
  val density = LocalDensity.current
  return remember(labels, density) {
    val widest = labels.maxOf { measurer.measure(it, AGTypography.InputsS).size.width }
    with(density) { widest.toDp() } + BUTTON_LABEL_PADDING * 2
  }
}

/** The height of a row of the grid with icons of [iconSize]. */
@Composable
private fun popularRowHeight(iconSize: Dp): Dp =
  iconSize + POPULAR_CELL_SPACING + nameBlockHeight() + POPULAR_CELL_SPACING +
    POPULAR_BUTTON_HEIGHT

/** About two lines of a name, in the type it is set in: for the loading placeholder. */
@Composable
private fun nameBlockHeight(): Dp =
  with(LocalDensity.current) { (AGTypography.InputsS.lineHeight * 2).toDp() }

@Composable
private fun PopularAppCell(
  app: App,
  onOpen: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier = modifier,
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(POPULAR_CELL_SPACING),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .semantics(mergeDescendants = true) { }
        .clickable(onClick = onOpen),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(POPULAR_CELL_SPACING),
    ) {
      Box(
        modifier = Modifier
          .widthIn(max = POPULAR_ICON_MAX_SIZE)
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
      // Always two lines high, so that the buttons of a row stand on one line whether a name
      // takes one line or two. The text measures the two lines itself: a height worked out
      // from the type's line height came out short, and a long name kept one line only
      Text(
        text = app.name,
        modifier = Modifier.fillMaxWidth(),
        style = AGTypography.InputsS,
        color = Palette.White,
        textAlign = TextAlign.Center,
        overflow = TextOverflow.Ellipsis,
        minLines = 2,
        maxLines = 2,
      )
    }
    // The button gives its place to nothing while an app installs: the place is kept
    Box(
      modifier = Modifier.height(POPULAR_BUTTON_HEIGHT),
      contentAlignment = Alignment.Center,
    ) {
      InstallViewShort(app, onNavigateToAppView = onOpen)
    }
  }
}

/**
 * The genres to browse, as chips that wrap onto a second line. What is installed from a genre
 * opened here is reported under this placement.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BrowseCategories(
  categories: List<Category>,
  navigate: (String) -> Unit,
) {
  val categoriesAnalytics = rememberCategoriesAnalytics()
  // As the popular apps: a genre opened here is no result of the term last searched, so
  // neither its UTM nor its route carries that term
  CompositionLocalProvider(LocalUTMInfo provides UTMContext.current.withoutSearchTerm()) {
    WithUTM(content = BROWSE_UTM_CONTENT, navigate = navigate) { navigateWithUtm ->
      OverrideAnalyticsBundleMeta(
        bundleMeta = BROWSE_META,
        navigate = navigateWithUtm,
      ) { navigateNamed ->
        val analyticsContext = AnalyticsContext.current
        Column {
          SearchSuggestionHeader(
            title = stringResource(R.string.search_browse_title),
            modifier = Modifier.padding(top = 8.dp),
          )
          FlowRow(
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            categories.forEachIndexed { index, category ->
              Chip(
                title = category.title,
                onClick = {
                  categoriesAnalytics.sendCategoryClick(
                    categoryName = category.name,
                    analyticsContext = analyticsContext.copy(itemPosition = index)
                  )
                  navigateNamed(browseCategoryRoute(category, index))
                },
              )
            }
          }
        }
      }
    }
  }
}

@PreviewAll
@Composable
private fun SearchStartViewPreview() {
  AptoideTheme {
    SearchStartView(
      searchHistory = listOf("roblox", "free fire max", "minecraft"),
      onSelectSearchSuggestion = { _, _, _ -> },
      onRemoveSuggestion = {},
      navigate = {},
      onAskGameGenie = {},
    )
  }
}
