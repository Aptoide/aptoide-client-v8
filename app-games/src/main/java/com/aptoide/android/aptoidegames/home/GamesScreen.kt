package com.aptoide.android.aptoidegames.home

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.navigation.NavType
import androidx.navigation.navArgument
import cm.aptoide.pt.extensions.ScreenData
import cm.aptoide.pt.feature_apps.presentation.appsBySortType
import cm.aptoide.pt.feature_categories.presentation.rememberAllCategories
import com.aptoide.android.aptoidegames.analytics.presentation.InitialAnalyticsMeta
import com.aptoide.android.aptoidegames.analytics.presentation.OverrideAnalyticsBundleMeta
import com.aptoide.android.aptoidegames.analytics.presentation.OverrideAnalyticsHomeTab
import com.aptoide.android.aptoidegames.categories.presentation.AllCategoriesView
import com.aptoide.android.aptoidegames.categories.presentation.CATEGORIES_SURFACE
import com.aptoide.android.aptoidegames.categories.presentation.TWO_COLUMNS
import com.aptoide.android.aptoidegames.categories.presentation.TwoColumnsCategoriesView
import com.aptoide.android.aptoidegames.editorial.SeeMoreEditorialsContent
import com.aptoide.android.aptoidegames.editorial.rememberEditorialListState
import com.aptoide.android.aptoidegames.experiments.ExperimentSlot
import com.aptoide.android.aptoidegames.experiments.browseCategories
import com.aptoide.android.aptoidegames.experiments.topCharts
import com.aptoide.android.aptoidegames.feature_apps.presentation.BONUS_SORT
import com.aptoide.android.aptoidegames.feature_apps.presentation.MoreBonusBundleView
import com.aptoide.android.aptoidegames.mmp.WithUTM
import com.aptoide.android.aptoidegames.play_and_earn.presentation.analytics.PaEHubEntry
import com.aptoide.android.aptoidegames.play_and_earn.presentation.analytics.rememberPaEAnalytics
import com.aptoide.android.aptoidegames.play_and_earn.presentation.rewards.PlayAndEarnRewardsScreen
import com.aptoide.android.aptoidegames.play_and_earn.presentation.rewards.buildPlayAndEarnRewardsRoute
import com.aptoide.android.aptoidegames.play_and_earn.rememberPaERewardsNavEnabled
import com.aptoide.android.aptoidegames.play_and_earn.rememberShouldShowPlayAndEarn

const val gamesRoute = "games"
const val INITIAL_HOME_TAB_PARAM = "initialHomeTab"

// The order Top Charts is read in when the tab's config names none
private const val DEFAULT_TOP_CHARTS_SORT = "pdownloads"

/**
 * The route home is registered with. The graph starts at the bare [gamesRoute], which resolves
 * to this destination, but the graph's start destination id is the id of the bare route and no
 * screen on the back stack has it. Reach home on the back stack by this route, never by that id:
 * popping to the id does nothing.
 */
const val gamesRoutePattern = "$gamesRoute?$INITIAL_HOME_TAB_PARAM={$INITIAL_HOME_TAB_PARAM}"

fun buildGamesRoute(initialTab: HomeTab? = null): String =
  if (initialTab == null) gamesRoute
  else "$gamesRoute?$INITIAL_HOME_TAB_PARAM=${initialTab.id}"

/** Where a "go to rewards" action navigates; see [rewardsDestination]. */
@Composable
fun rememberRewardsDestination(): String {
  val (showHomeTabRow, tabs) = rememberHomeTabRowState()
  return rewardsDestination(
    navEnabled = rememberPaERewardsNavEnabled(),
    showPlayAndEarn = rememberShouldShowPlayAndEarn(),
    showHomeTabRow = showHomeTabRow,
    tabs = tabs,
  )
}

/**
 * With the pae_rewards_nav_enabled switch on and Play & Earn shown, the Rewards route: the
 * destination of the bottom bar's Rewards item (AND-1010). Otherwise as before:
 * the Rewards home tab when the tab row shows it, else the Rewards route. The route says it was
 * reached by a link (AND-1011).
 */
internal fun rewardsDestination(
  navEnabled: Boolean,
  showPlayAndEarn: Boolean,
  showHomeTabRow: Boolean,
  tabs: List<HomeTab>,
): String = when {
  navEnabled && showPlayAndEarn -> buildPlayAndEarnRewardsRoute(PaEHubEntry.LINK)
  showHomeTabRow && tabs.any { it is HomeTab.Rewards } -> buildGamesRoute(HomeTab.Rewards)
  else -> buildPlayAndEarnRewardsRoute(PaEHubEntry.LINK)
}

fun gamesScreen() = ScreenData(
  route = gamesRoutePattern,
  arguments = listOf(
    navArgument(INITIAL_HOME_TAB_PARAM) {
      type = NavType.StringType
      nullable = true
    }
  ),
) { args, navigate, _ ->
  InitialAnalyticsMeta(
    screenAnalyticsName = "Home",
    navigate = navigate
  ) {
    GamesScreenContent(
      navigate = navigate,
      initialHomeTabId = args?.getString(INITIAL_HOME_TAB_PARAM)
    )
  }
}

@Composable
private fun GamesScreenContent(
  navigate: (String) -> Unit,
  initialHomeTabId: String? = null,
) {
  val (showHomeTabRow, tabs) = rememberHomeTabRowState()
  // Keyed on the tabs themselves, not their count: the list can change once Play & Earn's
  // visibility is known, and a list of the same size but other tabs must not keep the index.
  var selectedTab by rememberSaveable(key = tabs.joinToString(",") { it.id }) {
    mutableIntStateOf(0)
  }

  LaunchedEffect(initialHomeTabId, tabs) {
    initialHomeTabId
      ?.let { id -> tabs.indexOfFirst { it.id == id } }
      ?.takeIf { it >= 0 }
      ?.let { selectedTab = it }
  }

  val homeAnalytics = rememberHomeAnalytics()
  val paeAnalytics = rememberPaEAnalytics()

  Column {
    if (showHomeTabRow) {
      HomeTabRow(
        selectedTab = selectedTab,
        tabsList = tabs.map { it.getTitle() },
        onSelectTab = {
          if (it != selectedTab) {
            homeAnalytics.sendHomeTabClick(tabs[it]::class.simpleName.toString())

            if (tabs[it] is HomeTab.Rewards) {
              paeAnalytics.sendPaERewardsHomeTabClick()
            }
          }
          selectedTab = it
        }
      )
    }
    GamesScreenTabView(
      navigate = navigate,
      currentTab = tabs[selectedTab]
    )
  }
}

@Composable
private fun GamesScreenTabView(
  navigate: (String) -> Unit,
  currentTab: HomeTab
) {
  OverrideAnalyticsHomeTab(
    navigate = navigate,
    homeTab = currentTab::class.simpleName.toString(),
  ) { navigateTo ->
    when (currentTab) {
      HomeTab.ForYou -> BundlesScreen(navigate = navigateTo)

      is HomeTab.TopCharts -> TopChartsTabView(sort = currentTab.sort, navigate = navigateTo)

      HomeTab.Bonus -> AppCoinsTabView(navigateTo)

      HomeTab.Editorial -> EditorialTabView(navigateTo)

      HomeTab.Categories -> CategoriesTabView(navigateTo)

      HomeTab.Rewards -> PlayAndEarnRewardsScreen(navigateTo, entry = PaEHubEntry.HOME_TAB)
    }
  }
}

/**
 * Top Charts under its own placement name, so that a download that starts here says so, and
 * in the arm of [topCharts] this user sees.
 */
@Composable
private fun TopChartsTabView(
  sort: String?,
  navigate: (String) -> Unit,
) {
  val chartSort = sort ?: DEFAULT_TOP_CHARTS_SORT
  // Read before the arm is known, so that the chart is on its way while the arm is decided
  val (uiState, reload) = appsBySortType(sort = chartSort)

  WithUTM(
    content = TOP_CHARTS_UTM_CONTENT,
    navigate = navigate,
  ) { navigateWithUtm ->
    OverrideAnalyticsBundleMeta(
      bundleMeta = TOP_CHARTS_META,
      navigate = navigateWithUtm,
    ) { navigateNamed ->
      ExperimentSlot(
        experiment = topCharts,
        surface = TOP_CHARTS_SURFACE,
        navigate = navigateNamed,
        placeholder = { LoadingView() },
      ) { arm, navigateTo, seen ->
        when (arm) {
          PODIUM -> PodiumTopChartsView(
            sort = chartSort,
            navigate = navigateTo,
            modifier = seen,
          )

          else -> TopChartsViewContent(
            uiState = uiState,
            navigate = navigateTo,
            reload = reload,
            modifier = seen,
          )
        }
      }
    }
  }
}

@Composable
private fun AppCoinsTabView(navigate: (String) -> Unit) {
  val (uiState, reload) = appsBySortType(sort = BONUS_SORT)

  MoreBonusBundleView(
    uiState = uiState,
    navigate = navigate,
    reload = reload,
    noNetworkReload = reload
  )
}

@Composable
private fun EditorialTabView(navigate: (String) -> Unit) {
  val tag = "editorials-more"
  val (uiState, reload, loadMore) = rememberEditorialListState(
    tag = tag,
    subtype = null
  )

  SeeMoreEditorialsContent(
    tag = tag,
    uiState = uiState,
    navigate = navigate,
    onError = reload,
    onLoadMore = loadMore,
  )
}

@Composable
private fun CategoriesTabView(navigate: (String) -> Unit) {
  val (uiState, reload) = rememberAllCategories()

  ExperimentSlot(
    experiment = browseCategories,
    surface = CATEGORIES_SURFACE,
    navigate = navigate,
    placeholder = { LoadingView() },
  ) { arm, navigateTo, seen ->
    when (arm) {
      TWO_COLUMNS -> TwoColumnsCategoriesView(
        uiState = uiState,
        onError = reload,
        navigate = navigateTo,
        modifier = seen,
      )

      else -> AllCategoriesView(
        uiState = uiState,
        navigate = navigateTo,
        onError = reload,
        modifier = seen,
      )
    }
  }
}
