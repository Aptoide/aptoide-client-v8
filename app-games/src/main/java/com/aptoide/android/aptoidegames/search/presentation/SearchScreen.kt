package com.aptoide.android.aptoidegames.search.presentation

import android.view.KeyEvent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.Icon
import androidx.compose.material.IconButton
import androidx.compose.material.OutlinedTextField
import androidx.compose.material.Text
import androidx.compose.material.TextFieldDefaults
import androidx.compose.material.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Alignment.Companion
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavType
import androidx.navigation.navArgument
import androidx.navigation.navDeepLink
import cm.aptoide.pt.extensions.ScreenData
import cm.aptoide.pt.feature_apps.data.App
import cm.aptoide.pt.feature_campaigns.toAptoideMMPCampaign
import cm.aptoide.pt.feature_categories.domain.Category
import cm.aptoide.pt.feature_categories.presentation.AllCategoriesUiState
import cm.aptoide.pt.feature_categories.presentation.rememberAllCategories
import cm.aptoide.pt.feature_home.domain.BundleSource
import cm.aptoide.pt.feature_search.domain.model.SearchSuggestionType
import cm.aptoide.pt.feature_search.presentation.SearchUiState
import cm.aptoide.pt.feature_search.presentation.SingleSearchViewModel
import cm.aptoide.pt.feature_search.presentation.singleSearchViewModel
import cm.aptoide.pt.feature_search.utils.fixQuery
import cm.aptoide.pt.feature_search.utils.isValidSearch
import com.aptoide.android.aptoidegames.BuildConfig
import com.aptoide.android.aptoidegames.R
import com.aptoide.android.aptoidegames.ads.competitive.CompetitiveTrigger
import com.aptoide.android.aptoidegames.ads.competitive.presentation.CompetitiveAdSlot
import com.aptoide.android.aptoidegames.ads.competitive.presentation.CompetitiveAdViewModel
import com.aptoide.android.aptoidegames.ads.competitive.presentation.CompetitiveSearchCard
import com.aptoide.android.aptoidegames.ads.competitive.presentation.rememberCompetitiveAd
import com.aptoide.android.aptoidegames.ads.search.SearchAdOpportunity
import com.aptoide.android.aptoidegames.ads.search.SearchAdSlotViewModel
import com.aptoide.android.aptoidegames.ads.search.rememberSearchAdSlot
import com.aptoide.android.aptoidegames.analytics.dto.BundleMeta
import com.aptoide.android.aptoidegames.analytics.dto.SearchMeta
import com.aptoide.android.aptoidegames.analytics.presentation.AnalyticsContext
import com.aptoide.android.aptoidegames.analytics.presentation.OverrideAnalyticsBundleMeta
import com.aptoide.android.aptoidegames.analytics.presentation.OverrideAnalyticsSearchMeta
import com.aptoide.android.aptoidegames.analytics.presentation.withAnalytics
import com.aptoide.android.aptoidegames.analytics.presentation.withItemPosition
import com.aptoide.android.aptoidegames.analytics.presentation.withSearchMeta
import com.aptoide.android.aptoidegames.appview.LoadingView
import com.aptoide.android.aptoidegames.appview.buildAppViewRoute
import com.aptoide.android.aptoidegames.design_system.PrimarySmallOutlinedButton
import com.aptoide.android.aptoidegames.drawables.icons.getAsterisk
import com.aptoide.android.aptoidegames.drawables.icons.getClose
import com.aptoide.android.aptoidegames.drawables.icons.getGames
import com.aptoide.android.aptoidegames.drawables.icons.getGenericError
import com.aptoide.android.aptoidegames.drawables.icons.getSearch
import com.aptoide.android.aptoidegames.error_views.GenericErrorView
import com.aptoide.android.aptoidegames.error_views.NoConnectionView
import com.aptoide.android.aptoidegames.experiments.EXPERIMENTS_RUN
import com.aptoide.android.aptoidegames.experiments.ExperimentSlot
import com.aptoide.android.aptoidegames.experiments.searchCategory
import com.aptoide.android.aptoidegames.experiments.searchEmpty
import com.aptoide.android.aptoidegames.experiments.searchRows
import com.aptoide.android.aptoidegames.experiments.searchStart
import com.aptoide.android.aptoidegames.experiments.searchTop
import com.aptoide.android.aptoidegames.experiments.searchTyping
import com.aptoide.android.aptoidegames.feature_apps.presentation.AppFactsLine
import com.aptoide.android.aptoidegames.feature_apps.presentation.AppItem
import com.aptoide.android.aptoidegames.feature_apps.presentation.AppsGridBundle
import com.aptoide.android.aptoidegames.feature_apps.presentation.LargeAppItem
import com.aptoide.android.aptoidegames.feature_apps.presentation.rememberBundleAnalytics
import com.aptoide.android.aptoidegames.feature_apps.presentation.rememberTrendingBundle
import com.aptoide.android.aptoidegames.feature_rtb.data.RTBApp
import com.aptoide.android.aptoidegames.feature_rtb.presentation.rememberRTBAdClickHandler
import com.aptoide.android.aptoidegames.feature_rtb.presentation.rememberSearchSponsoredApp
import com.aptoide.android.aptoidegames.gamegenie.analytics.GameGenieEntryPoint
import com.aptoide.android.aptoidegames.gamegenie.presentation.composables.AskGameGenieEntry
import com.aptoide.android.aptoidegames.gamegenie.presentation.rememberAskGameGenie
import com.aptoide.android.aptoidegames.home.rememberBottomBarMenuScrollState
import com.aptoide.android.aptoidegames.installer.presentation.InstallViewShort
import com.aptoide.android.aptoidegames.installer.presentation.reportingCampaignClick
import com.aptoide.android.aptoidegames.mmp.UTMContext
import com.aptoide.android.aptoidegames.mmp.WithUTM
import com.aptoide.android.aptoidegames.paging.asksForMore
import com.aptoide.android.aptoidegames.paging.moreRow
import com.aptoide.android.aptoidegames.paging.moreRowItem
import com.aptoide.android.aptoidegames.paging.rememberNearsItsEnd
import com.aptoide.android.aptoidegames.percentEncoded
import com.aptoide.android.aptoidegames.search.SearchType
import com.aptoide.android.aptoidegames.search.analytics.resultPlaceParameters
import com.aptoide.android.aptoidegames.theme.AGTypography
import com.aptoide.android.aptoidegames.theme.Palette

private const val QUERY = "query"

private const val searchRoute = "search?$QUERY={$QUERY}"

private const val TAG = "search"

/**
 * The route of the search of [query], or of the search screen with nothing searched. The
 * term travels percent-encoded: as it is typed, or as the service names it, it can hold the
 * characters a route gives a meaning to ("&", "#", "?", "%"), which would cut it short.
 */
fun buildSearchRoute(query: String? = null): String =
  searchRoute.replace("{$QUERY}", query?.percentEncoded().toString())

/**
 * Keeps the search of the screen while another screen is in front of it: its three parts as
 * they are, and none when there is no search. [SearchMeta.toString] is what a route carries,
 * percent-encoded, and the navigation decodes it; nothing decodes what is kept here, so a
 * search kept in that form came back as "bus%20simulator", and as "bus%2520simulator" the
 * time after. What is not three texts, such as what an earlier version kept, is no search.
 */
internal val searchMetaSaver: Saver<MutableState<SearchMeta?>, Any> = Saver(
  save = { state ->
    state.value
      ?.let { arrayListOf(it.insertedKeyword, it.searchKeyword, it.searchType) }
      ?: arrayListOf<String>()
  },
  restore = { kept ->
    mutableStateOf(
      (kept as? List<*>)
        ?.takeIf { parts -> parts.size == 3 && parts.all { it is String } }
        ?.filterIsInstance<String>()
        ?.let { (inserted, searched, type) ->
          SearchMeta(insertedKeyword = inserted, searchKeyword = searched, searchType = type)
        }
    )
  }
)

@OptIn(ExperimentalComposeUiApi::class)
fun searchScreen() = ScreenData.withAnalytics(
  route = searchRoute,
  screenAnalyticsName = "Search",
  arguments = listOf(
    navArgument(QUERY) {
      type = NavType.StringType
      nullable = true
    },
  ),
  deepLinks = listOf(navDeepLink { uriPattern = BuildConfig.DEEP_LINK_SCHEMA + searchRoute }),
) { args, navigate, navigateBack ->
  val queryValue = args?.getString(QUERY)

  val searchViewModel: SingleSearchViewModel = singleSearchViewModel(queryValue)
  val uiState by searchViewModel.uiState.collectAsState()
  val searchAnalytics = rememberSearchAnalytics()
  val bundleAnalytics = rememberBundleAnalytics()
  val analyticsContext = AnalyticsContext.current

  var searchValue by rememberSaveable { mutableStateOf("") }
  var searchMeta by rememberSaveable(
    saver = searchMetaSaver,
    init = { mutableStateOf(analyticsContext.searchMeta) }
  )
  val focusManager = LocalFocusManager.current
  val keyboardController = LocalSoftwareKeyboardController.current

  val sponsoredApp = rememberSearchSponsoredApp()

  LaunchedEffect(Unit) {
    // Without a query argument, keep what was typed: this also runs when coming back from the
    // GameGenie chat opened from the suggestions.
    queryValue?.let { searchValue = it }

    if (!queryValue.isNullOrBlank()) {
      searchViewModel.loadResults()
    }
  }

  BackHandler {
    if (uiState is SearchUiState.Suggestions && searchViewModel.hasResults()) {
      searchValue = queryValue ?: ""
      searchViewModel.loadResults()
    } else {
      navigateBack()
    }
  }

  WithUTM(
    content = "search",
    term = searchMeta?.searchKeyword,
    navigate = navigate,
  ) { navigate ->
    OverrideAnalyticsBundleMeta(
      bundleMeta = BundleMeta(
        tag = "search",
        bundleSource = BundleSource.MANUAL.name
      ),
      navigate = navigate
    ) {
      OverrideAnalyticsSearchMeta(searchMeta = searchMeta, navigate = it) { navigateTo ->
        val askGameGenie = rememberAskGameGenie()

        SearchView(
          uiState = uiState,
          searchValue = searchValue,
          searchedValue = queryValue ?: searchValue,
          sponsoredApp = sponsoredApp,
          onSelectSearchSuggestion = { suggestion, searchType, index, navigateThrough ->
            focusManager.clearFocus()
            keyboardController?.hide()
            searchMeta = SearchMeta(
              insertedKeyword = searchValue,
              searchKeyword = suggestion,
              searchType = searchType.type
            )
              .also {
                searchAnalytics.sendSearchEvent(
                  searchMeta = it,
                  searchTermPosition = index,
                )
              }
            searchValue = suggestion
            navigateThrough(
              buildSearchRoute(query = suggestion).withSearchMeta(searchMeta)
            )
          },
          onRemoveSuggestion = { searchViewModel.onRemoveSearchSuggestion(it) },
          onSearchValueChanged = {
            searchValue = it
            searchMeta = null
            searchViewModel.onSearchInputValueChanged(it)
          },
          onSearchQueryClick = {
            if (searchValue.isValidSearch()) {
              searchValue = searchValue.trim()
              searchMeta = SearchMeta(
                insertedKeyword = searchValue,
                searchKeyword = searchValue,
                searchType = SearchType.MANUAL.type
              )
                .also(searchAnalytics::sendSearchEvent)
              focusManager.clearFocus()
              keyboardController?.hide()
              navigateTo(
                buildSearchRoute(query = searchValue).withSearchMeta(searchMeta)
              )
            }
          },
          onItemClick = { index, app, place, experiment ->
            // What this click always said, and now also its place and the arm of the test
            // the results are in
            bundleAnalytics.sendAppPromoClick(
              app = app,
              analyticsContext = analyticsContext.copy(
                itemPosition = index,
                experiment = experiment,
              ),
              extra = resultPlaceParameters(place?.dominantMatch, place?.serverPosition),
            )
            searchAnalytics.sendSearchResultClickEvent(
              app = app,
              position = index,
              searchMeta = searchMeta,
              dominantMatch = place?.dominantMatch,
              serverPosition = place?.serverPosition,
            )
          },
          onItemInstallStarted = {},
          onEmptyView = {
            searchMeta?.let { searchAnalytics.sendEmptySearchResultClickEvent(it) }
          },
          onRetry = {
            if (searchValue.isValidSearch()) {
              searchValue = searchValue.trim()
              searchMeta = SearchMeta(
                insertedKeyword = searchValue,
                searchKeyword = searchValue,
                searchType = SearchType.MANUAL.type
              )
                .also(searchAnalytics::sendSearchEvent)
              focusManager.clearFocus()
              keyboardController?.hide()
              searchViewModel.loadResults()
            }
          },
          onLoadMore = searchViewModel::loadMore,
          navigate = navigateTo,
          onAskGameGenie = askGameGenie?.let { ask ->
            { entryPoint, navigateThrough ->
              focusManager.clearFocus()
              keyboardController?.hide()
              ask(entryPoint, searchValue, navigateThrough)
            }
          },
        )
      }
    }
  }
}

/**
 * @param searchedValue the term the results are for, as opposed to [searchValue], what the
 *   field holds, which can be typed over while the results are still on screen. Without it,
 *   [searchValue] is taken.
 * @param onSelectSearchSuggestion a term picked, with the navigation to search it through: the
 *   experiment slot's for a term picked inside the slot.
 * @param onItemClick a result tapped: its place on screen, where the server had it, and the
 *   arms of the tests its list is in. The list opens the app itself, through its slots.
 * @param onAskGameGenie the same for the chat with GameGenie.
 */
@Composable
fun SearchView(
  uiState: SearchUiState,
  searchValue: String,
  searchedValue: String = searchValue,
  sponsoredApp: RTBApp? = null,
  onSelectSearchSuggestion: (String, SearchType, Int, navigate: (String) -> Unit) -> Unit,
  onRemoveSuggestion: (String) -> Unit,
  onSearchValueChanged: (String) -> Unit,
  onSearchQueryClick: () -> Unit,
  onItemClick: (
    position: Int,
    app: App,
    place: SearchResultPlace?,
    experiment: String?,
  ) -> Unit,
  onItemInstallStarted: (App) -> Unit,
  onEmptyView: () -> Unit,
  onRetry: () -> Unit,
  onLoadMore: () -> Unit = {},
  navigate: (String) -> Unit,
  onAskGameGenie: ((GameGenieEntryPoint, navigate: (String) -> Unit) -> Unit)? = null,
) {
  // Asked for when a search is made, once for the life of this screen, so that the genre it
  // means is known when its results land
  val searched = uiState == SearchUiState.ResultsLoading || uiState is SearchUiState.Results
  val categories = if (searched) {
    rememberSearchCategories()
  } else {
    emptyList()
  }
  // Decided from the moment the search is made, so that its place is known when it is drawn
  val competitive = if (searched) {
    rememberCompetitiveAd(CompetitiveTrigger.Search(searchedValue))
  } else {
    null
  }
  Column {
    SearchAppBar(
      query = searchValue,
      onSearchQueryChanged = onSearchValueChanged,
      onSearchQueryClick = onSearchQueryClick,
    )

    when (uiState) {
      is SearchUiState.NoConnection -> NoConnectionView(onRetryClick = onRetry)
      is SearchUiState.Error -> GenericErrorView(onRetryClick = onRetry)
      is SearchUiState.FirstLoading, SearchUiState.ResultsLoading -> LoadingView()
      is SearchUiState.Suggestions -> {
        // TODO buzz implementation after migration
        if (uiState.searchSuggestions.suggestionType == SearchSuggestionType.AUTO_COMPLETE) {
          val suggestions = uiState.searchSuggestions.suggestionsList
          val popularSearch = uiState.searchSuggestions.popularSearchList
          // Today's screen while typing, with everything opened from it going through
          // [navigateTo]: the slot's, so that what is installed from there names the arm
          val typingTerms = @Composable { navigateTo: (String) -> Unit, seen: Modifier ->
            onAskGameGenie?.let {
              AskGameGenieEntry(
                onClick = { it(GameGenieEntryPoint.SEARCH_SUGGESTIONS, navigateTo) },
                modifier = Modifier.padding(bottom = 8.dp),
              )
            }
            AutoCompleteSearchSuggestions(
              suggestions = suggestions,
              popularSearch = popularSearch,
              onSelectSearchSuggestion = { suggestion, searchType, index ->
                onSelectSearchSuggestion(suggestion, searchType, index, navigateTo)
              },
              modifier = seen,
            )
          }
          // Until the arm is known, which only a first launch has to wait for, today's screen
          // stands in: the user is typing, and a spinner would take the suggestions away
          ExperimentSlot(
            experiment = searchTyping,
            surface = SEARCH_TYPING_SURFACE,
            navigate = navigate,
            placeholder = { typingTerms(navigate, Modifier) },
          ) { arm, navigateTo, seen ->
            if (showsTypedApps(arm)) {
              SearchTypingView(
                typed = searchValue,
                suggestions = suggestions,
                popularSearch = popularSearch,
                onSelectSearchSuggestion = { suggestion, searchType, index ->
                  onSelectSearchSuggestion(suggestion, searchType, index, navigateTo)
                },
                navigate = navigateTo,
                modifier = seen,
                onAskGameGenie = onAskGameGenie?.let { ask ->
                  { ask(GameGenieEntryPoint.SEARCH_SUGGESTIONS, navigateTo) }
                },
              )
            } else {
              typingTerms(navigateTo, seen)
            }
          }
        } else {
          val searchAdSlot = rememberSearchAdSlot()
          // Until the arm is known, which only a first launch has to wait for, the screen
          // goes on loading rather than show one arm and then the other
          ExperimentSlot(
            experiment = searchStart,
            surface = SEARCH_START_SURFACE,
            navigate = navigate,
            placeholder = { LoadingView() },
          ) { arm, navigateTo, seen ->
            // A term or the chat opened from here goes through the slot, so that what is
            // installed from there names the arm
            val selectSuggestion = { suggestion: String, searchType: SearchType, index: Int ->
              onSelectSearchSuggestion(suggestion, searchType, index, navigateTo)
            }
            val askGameGenie = onAskGameGenie?.let { ask ->
              { ask(GameGenieEntryPoint.SEARCH_SUGGESTIONS, navigateTo) }
            }
            if (showsApps(arm)) {
              SearchStartView(
                searchHistory = uiState.searchSuggestions.suggestionsList,
                onSelectSearchSuggestion = selectSuggestion,
                onRemoveSuggestion = onRemoveSuggestion,
                navigate = navigateTo,
                modifier = seen,
                onAskGameGenie = askGameGenie,
                searchAdSlot = searchAdSlot,
              )
            } else {
              askGameGenie?.let {
                AskGameGenieEntry(
                  onClick = it,
                  modifier = Modifier.padding(bottom = 8.dp),
                )
              }
              SearchSuggestions(
                searchHistory = uiState.searchSuggestions.suggestionsList,
                popularSearch = uiState.searchSuggestions.popularSearchList,
                onSelectSearchSuggestion = selectSuggestion,
                onRemoveSuggestion = onRemoveSuggestion,
                searchAdSlot = searchAdSlot,
                modifier = seen,
              )
            }
          }
        }
      }

      is SearchUiState.Results -> {
        if (uiState.searchResults.isEmpty()) {
          // Said once for each search that found nothing: not on every redraw, and not again
          // when the screen comes back from another one. A search made again says it again,
          // since the loading in between takes this out of the screen
          var saidEmpty by rememberSaveable { mutableStateOf(false) }
          LaunchedEffect(Unit) {
            if (!saidEmpty) {
              saidEmpty = true
              onEmptyView()
            }
          }
          // Until the arm is known, which only a first launch has to wait for, the screen
          // goes on loading rather than show one arm and then the other
          ExperimentSlot(
            experiment = searchEmpty,
            surface = SEARCH_EMPTY_SURFACE,
            navigate = navigate,
            placeholder = { LoadingView() },
          ) { arm, navigateTo, seen ->
            // The chat opened from here goes through the slot, so that what is installed from
            // there names the arm
            val askGameGenie = onAskGameGenie?.let {
              { it(GameGenieEntryPoint.SEARCH_EMPTY, navigateTo) }
            }
            if (showsEmptyApps(arm)) {
              SearchEmptyAppsView(
                searchValue = searchValue,
                navigate = navigateTo,
                modifier = seen,
                onAskGameGenie = askGameGenie,
              )
            } else {
              EmptySearchView(
                searchValue = searchValue,
                navigate = navigateTo,
                onAskGameGenie = askGameGenie,
                modifier = seen,
              )
            }
          }
        } else {
          // Held here, so that the list keeps its place whether or not the genre's slot is drawn
          val listState = rememberLazyListState()
          val category = remember(searchedValue, categories) {
            categoryFor(searchedValue, categories)
          }
          // Until the arms are known, which only a first launch has to wait for, the screen
          // goes on loading rather than show one arm and then the other. Three tests share
          // these results: the line under the rows' names outside, the top of the list inside
          // it, and inside both the shortcut to the genre the search names. Each counts its own
          // exposure, and a click or an install from the results names them all, outermost
          // first
          ExperimentSlot(
            experiment = searchRows,
            surface = "search_results",
            navigate = navigate,
            placeholder = { LoadingView() },
          ) { rowsArm, rowsNavigate, rowsSeen ->
            val showsFacts = rowsArm == "facts"
            ExperimentSlot(
              experiment = searchTop,
              surface = "search_results",
              navigate = rowsNavigate,
              placeholder = { LoadingView() },
            ) { arm, topNavigate, topSeen ->
              // Where no experiment runs, the Play build, nobody looks for a match and a
              // click says what it says today
              val top = if (EXPERIMENTS_RUN) {
                rememberSearchTop(results = uiState.searchResults, searchedText = searchedValue)
              } else {
                null
              }
              // The results as the two tests above draw them, with everything opened from
              // them going through [navigateTo]
              val drawResults by rememberUpdatedState<ResultsContent> { navigateTo, seen, header ->
                // A click is reported by the screen and opens the app through the slots, so
                // that what is installed from there names the arms
                val experiment = AnalyticsContext.current.experiment
                val openResult = { position: Int, app: App, place: SearchResultPlace? ->
                  onItemClick(position, app, place, experiment)
                  navigateTo(buildAppViewRoute(app).withItemPosition(position))
                }
                when {
                  arm == "match_first" && top != null -> MatchFirstSearchResultsView(
                    results = uiState,
                    top = top,
                    onItemClick = { app, place -> openResult(place.position, app, place) },
                    onItemInstallStarted = onItemInstallStarted,
                    sponsoredApp = sponsoredApp,
                    competitive = competitive,
                    onLoadMore = onLoadMore,
                    navigate = navigateTo,
                    modifier = rowsSeen.then(topSeen).then(seen),
                    showsFacts = showsFacts,
                    listState = listState,
                    header = header,
                  )

                  else -> SearchResultsView(
                    results = uiState,
                    searchValue = searchValue,
                    onItemClick = { position, app ->
                      openResult(position, app, top?.placeInServerOrder(position))
                    },
                    onItemInstallStarted = onItemInstallStarted,
                    sponsoredApp = sponsoredApp,
                    competitive = competitive,
                    onLoadMore = onLoadMore,
                    navigate = navigateTo,
                    modifier = rowsSeen.then(topSeen).then(seen),
                    showsFacts = showsFacts,
                    listState = listState,
                    header = header,
                  )
                }
              }
              // The results are drawn from three places: with no genre, as the genre slot's
              // placeholder and in that slot. They move from one to the other as they are,
              // when the genres or the arm arrive after them: drawn anew, the list would lose
              // what its items hold, and the sponsored app would send its impression a second
              // time
              val results = remember {
                movableContentOf<(String) -> Unit, Modifier, (LazyListScope.() -> Unit)?> {
                    navigateTo, seen, header ->
                  drawResults(navigateTo, seen, header)
                }
              }
              if (category == null) {
                results(topNavigate, Modifier, null)
              } else {
                // Until the arm is known, which only a first launch has to wait for, today's
                // results stand in: they are what the user searched for
                ExperimentSlot(
                  experiment = searchCategory,
                  surface = SEARCH_CATEGORY_SURFACE,
                  navigate = topNavigate,
                  placeholder = { results(topNavigate, Modifier, null) },
                ) { categoryArm, navigateTo, seen ->
                  val header: (LazyListScope.() -> Unit)? =
                    if (showsCategoryShortcut(categoryArm)) {
                      {
                        item(key = "search_category") {
                          SearchCategoryShortcut(category = category, navigate = navigateTo)
                        }
                      }
                    } else {
                      null
                    }
                  results(navigateTo, seen, header)
                }
              }
            }
          }
        }
      }
    }
  }
}

@Composable
fun SearchAppBar(
  query: String,
  onSearchQueryChanged: (String) -> Unit,
  onSearchQueryClick: () -> Unit,
) {
  var isFocused by remember { mutableStateOf(false) }
  val placeholderText = stringResource(R.string.search_bar_label)
  val searchLabel = stringResource(R.string.search_item_talkback)
  val clearSearchLabel = stringResource(R.string.search_clear_talkback)

  OutlinedTextField(
    modifier = Modifier
      .padding(all = 16.dp)
      .fillMaxWidth()
      .defaultMinSize(minHeight = 40.dp)
      .onFocusChanged(onFocusChanged = { isFocused = it.isFocused })
      .onKeyEvent {
        if (it.nativeKeyEvent.keyCode == KeyEvent.KEYCODE_ENTER) {
          onSearchQueryClick()
          true
        } else {
          false
        }
      }
      .semantics {
        contentDescription = placeholderText
        customActions = if (isFocused && query.isNotEmpty()) {
          listOf(
            CustomAccessibilityAction(
              label = searchLabel,
              action = {
                onSearchQueryClick()
                true
              }
            ),
            CustomAccessibilityAction(
              label = clearSearchLabel,
              action = {
                onSearchQueryChanged("")
                true
              }
            )
          )
        } else {
          emptyList()
        }
      },
    shape = RectangleShape,
    value = query,
    onValueChange = { onSearchQueryChanged(it.fixQuery()) },
    placeholder = {
      Text(
        modifier = Modifier.clearAndSetSemantics { },
        text = if (query.isNotEmpty()) "" else placeholderText,
        style = AGTypography.DescriptionGames,
        color = Palette.GreyLight,
        overflow = TextOverflow.Ellipsis
      )
    },
    textStyle = AGTypography.DescriptionGames,
    singleLine = true,
    maxLines = 1,
    trailingIcon = {
      if (!isFocused) {
        IconButton(
          onClick = { onSearchQueryChanged("") },
        ) {
          Icon(
            imageVector = getSearch(Palette.White),
            contentDescription = null,
            tint = Palette.Grey
          )
        }
      } else {
        if (query.isNotEmpty()) {
          IconButton(
            modifier = Modifier.semantics {
              onClick(label = clearSearchLabel) {
                false //Return false in order to perform the already defined onClick
              }
            },
            onClick = { onSearchQueryChanged("") }
          ) {
            Icon(
              imageVector = getClose(Palette.White),
              contentDescription = clearSearchLabel,
              tint = Palette.GreyLight
            )
          }
        }
      }
    },
    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
    keyboardActions = KeyboardActions(onSearch = { onSearchQueryClick() }),
    colors = TextFieldDefaults.outlinedTextFieldColors(
      backgroundColor = Color.Transparent,
      cursorColor = Palette.Grey,
      textColor = Palette.White,
      focusedBorderColor = Palette.White,
      unfocusedBorderColor = Palette.Grey
    ),
  )
}

@Composable
fun SearchSuggestions(
  searchHistory: List<String>,
  popularSearch: List<String>,
  onSelectSearchSuggestion: (String, SearchType, Int) -> Unit,
  onRemoveSuggestion: (String) -> Unit,
  modifier: Modifier = Modifier,
  searchAdSlot: SearchAdSlotViewModel? = null,
) {
  // One shared ad opportunity item below the shortcuts. The assigned format alone is composed
  // (native or MREC, never both and never a fallback), nothing is requested until the assignment
  // is known, and both formats use the same near-viewport + resumed activation. GameGenie
  // answers are a different screen and get nothing here.
  val decision = searchAdSlot?.decision?.collectAsState()?.value

  LazyColumn(
    modifier = modifier.fillMaxSize(),
  ) {
    if (searchHistory.isNotEmpty()) {
      item {
        SearchSuggestionHeader(stringResource(id = R.string.search_recent_title))
      }
      itemsIndexed(searchHistory) { index, suggestion ->
        SearchHistoryItem(
          item = suggestion,
          onSelectSearchSuggestion = onSelectSearchSuggestion,
          onRemoveSuggestion = onRemoveSuggestion,
          index = index
        )
      }
    }
    if (popularSearch.isNotEmpty()) {
      item {
        SearchSuggestionHeader(
          stringResource(id = R.string.search_popular_title),
          if (searchHistory.isNotEmpty()) {
            Modifier.padding(top = 8.dp)
          } else {
            Modifier
          }
        )
      }
      itemsIndexed(popularSearch) { index, suggestion ->
        PopularSearchItem(
          item = suggestion,
          onSelectSearchSuggestion = onSelectSearchSuggestion,
          index = index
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
fun AutoCompleteSearchSuggestions(
  suggestions: List<String>,
  popularSearch: List<String>,
  onSelectSearchSuggestion: (String, SearchType, Int) -> Unit,
  modifier: Modifier = Modifier,
) {
  LazyColumn(
    modifier = modifier.fillMaxSize()
  ) {
    autoCompleteSuggestionItems(
      suggestions = suggestions,
      popularSearch = popularSearch,
      onSelectSearchSuggestion = onSelectSearchSuggestion,
    )
  }
}

/**
 * The search terms suggested for what is typed, then the popular ones, each under its header:
 * the items of [AutoCompleteSearchSuggestions], for a list that shows more than them.
 */
internal fun LazyListScope.autoCompleteSuggestionItems(
  suggestions: List<String>,
  popularSearch: List<String>,
  onSelectSearchSuggestion: (String, SearchType, Int) -> Unit,
) {
  if (suggestions.isNotEmpty()) {
    item {
      SearchSuggestionHeader(stringResource(id = R.string.search_suggested_title))
    }
    itemsIndexed(suggestions) { index, suggestion ->
      AutoCompleteSearchSuggestionItem(
        item = suggestion,
        onSelectSearchSuggestion = onSelectSearchSuggestion,
        index = index
      )
    }
  }
  if (popularSearch.isNotEmpty()) {
    item {
      SearchSuggestionHeader(
        title = stringResource(id = R.string.search_popular_title),
        modifier = if (suggestions.isNotEmpty()) {
          Modifier.padding(top = 8.dp)
        } else {
          Modifier
        }
      )
    }
    itemsIndexed(popularSearch) { index, suggestion ->
      PopularSearchItem(
        item = suggestion,
        onSelectSearchSuggestion = onSelectSearchSuggestion,
        index
      )
    }
  }
}

@Composable
fun SearchSuggestionHeader(
  title: String,
  modifier: Modifier = Modifier,
) {
  Text(
    modifier = modifier
      .padding(start = 16.dp, end = 16.dp, bottom = 10.dp)
      .semantics { },
    text = title,
    style = AGTypography.InputsL,
    color = Palette.White
  )
}

@Composable
fun PopularSearchItem(
  item: String,
  onSelectSearchSuggestion: (String, SearchType, Int) -> Unit,
  index: Int,
) {
  Row(
    modifier = Modifier
      .clickable(
        onClick = { onSelectSearchSuggestion(item, SearchType.POPULAR, index) },
        onClickLabel = stringResource(R.string.search_item_talkback)
      )
      .minimumInteractiveComponentSize()
      .fillMaxWidth()
      .padding(horizontal = 16.dp),
    verticalAlignment = Companion.CenterVertically
  ) {
    Image(
      modifier = Modifier
        .size(24.dp, 24.dp)
        .wrapContentHeight(Companion.CenterVertically),
      imageVector = getGames(Palette.Black, Palette.Grey),
      contentDescription = null
    )
    Text(
      modifier = Modifier
        .padding(start = 16.dp)
        .weight(1f)
        .wrapContentHeight(Companion.CenterVertically),
      text = item,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
      style = AGTypography.DescriptionGames,
      color = Palette.GreyLight,
    )
  }
}

@Composable
fun SearchHistoryItem(
  item: String,
  onSelectSearchSuggestion: (String, SearchType, Int) -> Unit,
  onRemoveSuggestion: (String) -> Unit,
  index: Int,
) {
  val removeSearchLabel = stringResource(R.string.search_remove_from_recent_talkback)

  Row(
    modifier = Modifier
      .clickable(
        onClick = { onSelectSearchSuggestion(item, SearchType.RECENT, index) },
        onClickLabel = stringResource(R.string.search_item_talkback)
      )
      .minimumInteractiveComponentSize()
      .fillMaxWidth(),
    verticalAlignment = Companion.CenterVertically
  ) {
    Image(
      modifier = Modifier
        .padding(start = 16.dp)
        .size(24.dp, 24.dp)
        .wrapContentHeight(Companion.CenterVertically),
      imageVector = getAsterisk(Palette.Grey),
      contentDescription = null
    )
    Text(
      modifier = Modifier
        .padding(start = 16.dp)
        .weight(1f)
        .wrapContentHeight(Companion.CenterVertically),
      text = item,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
      style = AGTypography.DescriptionGames,
      color = Palette.GreyLight,
    )
    Icon(
      imageVector = getClose(Palette.White),
      tint = Palette.GreyLight,
      contentDescription = null,
      modifier = Modifier
        .semantics {
          role = Role.Button
          contentDescription = removeSearchLabel
        }
        .padding(start = 8.dp, end = 6.dp)
        .clickable(onClick = { onRemoveSuggestion(item) })
        .minimumInteractiveComponentSize()
        .size(16.dp)
    )
  }
}

@Composable
fun AutoCompleteSearchSuggestionItem(
  item: String,
  onSelectSearchSuggestion: (String, SearchType, Int) -> Unit,
  index: Int,
) {
  Row(
    modifier = Modifier
      .clickable(
        onClick = { onSelectSearchSuggestion(item, SearchType.AUTO_COMPLETE, index) },
        onClickLabel = stringResource(R.string.search_item_talkback)
      )
      .minimumInteractiveComponentSize()
      .fillMaxWidth()
      .padding(horizontal = 16.dp),
    verticalAlignment = Alignment.CenterVertically
  ) {
    Image(
      modifier = Modifier
        .size(24.dp, 24.dp)
        .wrapContentHeight(Alignment.CenterVertically),
      imageVector = getSearch(Palette.Grey),
      contentDescription = null
    )
    Text(
      modifier = Modifier
        .padding(start = 16.dp),
      text = item,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
      style = AGTypography.DescriptionGames,
      color = Palette.GreyLight,
    )
  }
}

@Composable
fun EmptySearchView(
  searchValue: String,
  navigate: (String) -> Unit,
  modifier: Modifier = Modifier,
  onAskGameGenie: (() -> Unit)? = null,
) {
  val trendingBundle = rememberTrendingBundle()
  Column(
    modifier = modifier.fillMaxSize(),
    verticalArrangement = Arrangement.SpaceBetween
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .weight(1f),
      verticalArrangement = Arrangement.Center
    ) {
      val isVanilla = BuildConfig.FLAVOR_brand == "vanilla"
      Image(
        modifier = Modifier
          .fillMaxWidth()
          .padding(all = 16.dp),
        imageVector = getGenericError(
          Palette.Primary,
          Palette.GreyLight,
          if (isVanilla) Palette.Black else Palette.White,
        ),
        contentDescription = null,
      )
      Text(
        modifier = Modifier.padding(start = 40.dp, end = 40.dp, bottom = 32.dp),
        text = stringResource(R.string.search_empty_body, searchValue),
        style = AGTypography.Title,
        // Adaptive foreground: light on the dark themes, dark on Vanilla's light theme.
        color = Palette.White,
        maxLines = 4,
        overflow = TextOverflow.Ellipsis,
        textAlign = TextAlign.Center,
      )
      onAskGameGenie?.let {
        PrimarySmallOutlinedButton(
          onClick = it,
          modifier = Modifier
            .align(Alignment.CenterHorizontally)
            .padding(bottom = 32.dp),
          title = stringResource(R.string.gamegenie_search_entry_title),
        )
      }
    }
    trendingBundle?.let { AppsGridBundle(trendingBundle, navigate) }
  }
}

/**
 * Whether the list asks by itself for the results after the ones it shows. Not after a read
 * of them failed: then it shows a way to ask again, and leaves it to the user.
 */
internal fun SearchUiState.Results.asksForMore(nearsItsEnd: Boolean): Boolean =
  asksForMore(nearsItsEnd, hasMore, loadingMore, loadMoreFailed)

/**
 * @param listState the place of the list: held by the caller when the list can be drawn from
 *   two places of the screen and must keep its place between them.
 * @param header lines drawn first, above the sponsored app: none by default. They take no
 *   part in a result's place, which counts the results alone.
 */
@Composable
internal fun SearchResultsView(
  results: SearchUiState.Results,
  searchValue: String,
  onItemClick: (Int, App) -> Unit,
  onItemInstallStarted: (App) -> Unit,
  modifier: Modifier = Modifier,
  sponsoredApp: RTBApp? = null,
  competitive: CompetitiveAdViewModel? = null,
  onLoadMore: () -> Unit = {},
  navigate: (String) -> Unit,
  showsFacts: Boolean = false,
  listState: LazyListState = rememberLazyListState(),
  header: (LazyListScope.() -> Unit)? = null,
) {
  val searchResults = results.searchResults

  LazyColumn(
    state = rememberSearchResultsListState(results, onLoadMore, listState),
    modifier = modifier.padding(start = 16.dp, end = 16.dp),
    contentPadding = PaddingValues(bottom = 72.dp),
  ) {
    header?.invoke(this)
    sponsoredItem(sponsoredApp, competitive, navigate) { rtbApp, onClick ->
      SearchSponsoredBannerView(rtbApp = rtbApp, onClick = onClick)
    }

    itemsIndexed(
      items = searchResults,
    ) { index, app ->
      SearchResultItem(
        app = app,
        large = index == 0 && app.name.lowercase() == searchValue.lowercase(),
        onClick = { onItemClick(index, app) },
        onInstallStarted = { onItemInstallStarted(app) },
        showsFacts = showsFacts,
      )
    }

    moreRowItem(
      row = moreRow(results.loadingMore, results.loadMoreFailed),
      onRetry = onLoadMore,
    )
  }
}

/**
 * The state of a list of [results] that asks for the page after them as it nears its end.
 *
 * @param listState the place of the list, when the caller holds it: its own by default.
 */
@Composable
internal fun rememberSearchResultsListState(
  results: SearchUiState.Results,
  onLoadMore: () -> Unit,
  listState: LazyListState = rememberLazyListState(),
): LazyListState {
  val nearsItsEnd by rememberNearsItsEnd(listState)
  // Run again whenever the results change, so that a page that landed with the end still
  // near, having brought few results or a list started over, is followed by the next
  LaunchedEffect(nearsItsEnd, results) {
    if (results.asksForMore(nearsItsEnd)) onLoadMore()
  }
  return rememberBottomBarMenuScrollState(state = listState, route = searchRoute)
}

/**
 * The ad place of the results, the same in both of their layouts: the card of a promoted game
 * where a live-ops rule applies and the user is in its arm, else the sponsored result, if there
 * is one, as [banner] draws it.
 */
internal fun LazyListScope.sponsoredItem(
  sponsoredApp: RTBApp?,
  competitive: CompetitiveAdViewModel?,
  navigate: (String) -> Unit,
  banner: @Composable (RTBApp, onClick: () -> Unit) -> Unit,
) {
  if (sponsoredApp == null && competitive == null) return
  item(key = "sponsored") {
    CompetitiveAdSlot(
      competitive = competitive,
      surface = "search_results",
      navigate = navigate,
      card = { ad, actions, seen ->
        CompetitiveSearchCard(
          ad = ad,
          actions = actions,
          modifier = Modifier
            .padding(bottom = 8.dp)
            .then(seen),
        )
      },
      ordinary = { navigateTo ->
        if (sponsoredApp != null) {
          SponsoredSearchResult(sponsoredApp = sponsoredApp, navigate = navigateTo) { onClick ->
            banner(sponsoredApp, onClick)
          }
        }
      },
    )
  }
}

/**
 * The sponsored result of a search, drawn by [content] whatever its look: it is reported as
 * the search banner, with its impression sent once and its click sent and handled, and the
 * click opens what the ad says. [content] is given that click.
 */
@Composable
internal fun SponsoredSearchResult(
  sponsoredApp: RTBApp,
  navigate: (String) -> Unit,
  content: @Composable (onClick: () -> Unit) -> Unit,
) {
  OverrideAnalyticsBundleMeta(
    bundleMeta = BundleMeta(
      tag = "rtb-search-banner",
      bundleSource = BundleSource.MANUAL.name
    ),
    navigate = navigate,
  ) { rtbNavigate ->
    WithUTM(
      medium = "rtb",
      campaign = "regular",
      content = "search",
      navigate = rtbNavigate,
      shouldSendClickEvents = true
    ) { utmNavigate ->
      val clickHandler = rememberRTBAdClickHandler(
        rtbAppsList = listOf(sponsoredApp),
        navigate = utmNavigate,
      )

      val utmInfo = UTMContext.current
      var hasSentImpression by rememberSaveable(sponsoredApp.app.packageName) {
        mutableStateOf(false)
      }
      LaunchedEffect(sponsoredApp.app.packageName) {
        if (!hasSentImpression) {
          sponsoredApp.app.campaigns?.toAptoideMMPCampaign()
            ?.sendImpressionEvent(utmInfo, sponsoredApp.app.packageName)
          hasSentImpression = true
        }
      }

      content {
        sponsoredApp.app.campaigns?.toAptoideMMPCampaign()?.sendClickEvent(utmInfo)
        clickHandler(sponsoredApp.app.packageName, 0)
      }
    }
  }
}

/**
 * A result of the search as a row, or as a large card when [large], with its install.
 *
 * @param showsFacts whether the line under the name states what is known of the result, as
 *   the facts arm of [searchRows] does, in place of its rating.
 */
@Composable
internal fun SearchResultItem(
  app: App,
  large: Boolean,
  onClick: () -> Unit,
  onInstallStarted: () -> Unit,
  showsFacts: Boolean = false,
) {
  val installViewShort: @Composable () -> Unit = {
    InstallViewShort(
      app,
      onInstallStarted = onInstallStarted,
      onNavigateToAppView = onClick.reportingCampaignClick(app),
    )
  }
  val idle: (@Composable () -> Unit)? = if (showsFacts) {
    { AppFactsLine(facts = app.searchRowFacts(), keepsLineWhenEmpty = true) }
  } else {
    null
  }
  if (large) {
    LargeAppItem(
      app = app,
      onClick = onClick,
      idle = idle,
    ) {
      installViewShort()
    }
  } else {
    AppItem(
      app = app,
      onClick = onClick,
      idle = idle,
    ) {
      installViewShort()
    }
  }
}

/** The results of a search, drawn with a navigation, a modifier and lines above them. */
private typealias ResultsContent = @Composable (
  navigateTo: (String) -> Unit,
  seen: Modifier,
  header: (LazyListScope.() -> Unit)?,
) -> Unit

/** All the genres the app lists, in its order: none while they load or when they failed to. */
@Composable
private fun rememberSearchCategories(): List<Category> {
  val (state, _) = rememberAllCategories()
  return (state as? AllCategoriesUiState.Idle)?.categories.orEmpty()
}
