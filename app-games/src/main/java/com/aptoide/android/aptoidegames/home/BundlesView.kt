package com.aptoide.android.aptoidegames.home

import android.annotation.SuppressLint
import android.content.Context
import android.net.Uri.encode
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.ExperimentalMaterialApi
import androidx.compose.material.Text
import androidx.compose.material.pullrefresh.PullRefreshIndicator
import androidx.compose.material.pullrefresh.pullRefresh
import androidx.compose.material.pullrefresh.rememberPullRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CollectionInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.collectionInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import cm.aptoide.pt.feature_apps.data.App
import cm.aptoide.pt.feature_home.domain.Bundle
import cm.aptoide.pt.feature_home.domain.BundleContent
import cm.aptoide.pt.feature_home.domain.Type
import cm.aptoide.pt.feature_home.presentation.BundlesViewUiState
import cm.aptoide.pt.feature_home.presentation.BundlesViewUiStateType
import cm.aptoide.pt.feature_home.presentation.homeBundles
import com.aptoide.android.aptoidegames.AptoideAsyncImage
import com.aptoide.android.aptoidegames.BuildConfig
import com.aptoide.android.aptoidegames.Platform.isHmd
import com.aptoide.android.aptoidegames.Platform.isHmdDevice
import com.aptoide.android.aptoidegames.R
import com.aptoide.android.aptoidegames.ads.native_ads.HomeDeepNativeAdViewModel
import com.aptoide.android.aptoidegames.ads.native_ads.HomeNativeAdLayout
import com.aptoide.android.aptoidegames.ads.native_ads.HomeNativeAdViewModel
import com.aptoide.android.aptoidegames.ads.native_ads.NativeAdBundle
import com.aptoide.android.aptoidegames.ads.native_ads.NativeAdConfig
import com.aptoide.android.aptoidegames.ads.native_ads.NativeAdPlacement
import com.aptoide.android.aptoidegames.ads.native_ads.NativeAdUiState
import com.aptoide.android.aptoidegames.ads.native_ads.rememberHomeDeepNativeAd
import com.aptoide.android.aptoidegames.ads.native_ads.rememberHomeNativeAd
import com.aptoide.android.aptoidegames.ads.native_ads.rememberHostResumed
import com.aptoide.android.aptoidegames.analytics.presentation.AnalyticsContext
import com.aptoide.android.aptoidegames.analytics.presentation.SwipeListener
import com.aptoide.android.aptoidegames.analytics.presentation.withBundleMeta
import com.aptoide.android.aptoidegames.categories.presentation.CategoriesBundle
import com.aptoide.android.aptoidegames.design_system.IndeterminateCircularLoading
import com.aptoide.android.aptoidegames.drawables.icons.getForward
import com.aptoide.android.aptoidegames.editorial.EditorialBundle
import com.aptoide.android.aptoidegames.error_views.GenericErrorView
import com.aptoide.android.aptoidegames.error_views.NoConnectionView
import com.aptoide.android.aptoidegames.experiments.homeGenres
import com.aptoide.android.aptoidegames.experiments.rememberAssignment
import com.aptoide.android.aptoidegames.feature_apps.presentation.AppsGridBundle
import com.aptoide.android.aptoidegames.feature_apps.presentation.BonusSectionView
import com.aptoide.android.aptoidegames.feature_apps.presentation.CarouselBundle
import com.aptoide.android.aptoidegames.feature_apps.presentation.CarouselLargeBundle
import com.aptoide.android.aptoidegames.feature_apps.presentation.DEFAULT_AUTO_SCROLL_SPEED
import com.aptoide.android.aptoidegames.feature_apps.presentation.EditorsChoiceBundle
import com.aptoide.android.aptoidegames.feature_apps.presentation.MyGamesBundleView
import com.aptoide.android.aptoidegames.feature_apps.presentation.PublisherTakeOverBundle
import com.aptoide.android.aptoidegames.feature_apps.presentation.buildSeeMoreRoute
import com.aptoide.android.aptoidegames.feature_apps.presentation.isEditorsChoiceRow
import com.aptoide.android.aptoidegames.feature_apps.presentation.perCarouselViewModel
import com.aptoide.android.aptoidegames.feature_apps.presentation.rememberBundleAnalytics
import com.aptoide.android.aptoidegames.feature_promotional.AppComingSoonPromotionalView
import com.aptoide.android.aptoidegames.feature_promotional.EventPromotionalView
import com.aptoide.android.aptoidegames.feature_promotional.FeaturedBannerView
import com.aptoide.android.aptoidegames.feature_promotional.NewAppPromotionalView
import com.aptoide.android.aptoidegames.feature_promotional.NewAppVersionPromotionalView
import com.aptoide.android.aptoidegames.feature_promotional.NewsPromotionalView
import com.aptoide.android.aptoidegames.feature_promotional.PromoCardView
import com.aptoide.android.aptoidegames.feature_rtb.presentation.RTBSectionView
import com.aptoide.android.aptoidegames.gamesfeed.presentation.GamesFeedBundle
import com.aptoide.android.aptoidegames.gamesfeed.presentation.rememberGamesFeedVisibility
import com.aptoide.android.aptoidegames.home.analytics.meta
import com.aptoide.android.aptoidegames.mmp.WithUTM
import com.aptoide.android.aptoidegames.mmp.getBundleHomeUTMInfo
import com.aptoide.android.aptoidegames.play_and_earn.presentation.components.PaEBundleView
import com.aptoide.android.aptoidegames.play_and_earn.rememberShouldShowPlayAndEarn
import com.aptoide.android.aptoidegames.theme.AGTypography
import com.aptoide.android.aptoidegames.theme.Palette
import kotlin.math.absoluteValue
import kotlin.math.sign
import kotlinx.coroutines.launch

val translatedTitles = mapOf(
  "Just Arrived" to R.string.fixed_bundle_just_arrived_title,
  "My Games" to R.string.fixed_bundle_my_games_title,
  "Editors' Choice" to R.string.fixed_bundle_editors_choice_title,
  "Editorial" to R.string.fixed_bundle_editorial_title,
  "Trending" to R.string.fixed_bundle_trending_title,
  "Categories" to R.string.categories,
  "Highlighted" to R.string.fixed_bundle_highlighted,
  "Must-Play Games" to R.string.fixed_bundle_must_play_games_title,
  "Top Games" to R.string.fixed_bundle_top_games_title,
)

@OptIn(ExperimentalMaterialApi::class)
@Composable
fun BundlesScreen(
  navigate: (String) -> Unit,
) {
  val home = homeBundles()
  val viewState = home.uiState
  val gamesFeedVisibility = rememberGamesFeedVisibility()
  val homeNativeAd = rememberHomeNativeAd()
  val homeDeepNativeAd = rememberHomeDeepNativeAd()
  var shouldShowLoadingView by remember { mutableStateOf(false) }

  val isRefreshing = (viewState.type == BundlesViewUiStateType.RELOADING)

  val pullRefreshState = rememberPullRefreshState(
    refreshing = isRefreshing,
    onRefresh = home.refresh
  )

  Box(
    modifier = Modifier
      .pullRefresh(pullRefreshState)
  ) {
    Column(
      modifier = Modifier
        .fillMaxSize()
        .wrapContentSize(Alignment.TopCenter)
    ) {
      when {
        shouldShowLoadingView || viewState.type == BundlesViewUiStateType.LOADING || viewState.type == BundlesViewUiStateType.RELOADING -> LoadingView()

        // Trying again is not pulling the home down: only that asks for a fresh one
        viewState.type == BundlesViewUiStateType.NO_CONNECTION -> NoConnectionView(
          onRetryClick = home.retry
        )

        viewState.type == BundlesViewUiStateType.ERROR -> GenericErrorView(
          onRetryClick = home.retry
        )

        viewState.type == BundlesViewUiStateType.IDLE -> {
          val shouldInject = gamesFeedVisibility?.shouldShow == true
          val filteredBundles = remember(viewState.bundles, shouldInject) {
            val bundles = if (shouldInject) {
              viewState.bundles.injectGamesFeed()
            } else {
              viewState.bundles
            }

            viewState.copy(bundles = bundles)
              .filterHMD()
              .filterExcludedBundleTypes()
              .bundles
          }

          val prepared = viewState.copy(bundles = filteredBundles).injectPaEBundle()
          // A home with its genre rows is in the genres experiment, and the arm decides the
          // list: until it is read, on a first launch, the list is today's
          val genreHome = remember(prepared.bundles) { prepared.bundles.groupGenres() }
          val genresArm = genreHome?.let { rememberAssignment(homeGenres)?.arm }

          BundlesView(
            viewState = if (genreHome != null && genresArm == GENRES_SELECTOR) {
              prepared.copy(bundles = genreHome.selectorBundles)
            } else {
              prepared
            },
            navigate = navigate,
            genreHome = genreHome,
            installedTrackedPackages = gamesFeedVisibility?.installedTrackedPackages.orEmpty(),
            homeNativeAd = homeNativeAd,
            homeDeepNativeAd = homeDeepNativeAd,
            onShowLoading = { showLoading ->
              shouldShowLoadingView = showLoading
            }
          )
        }
      }
    }

    when (viewState.type) {
      BundlesViewUiStateType.IDLE,
      BundlesViewUiStateType.LOADING,
      BundlesViewUiStateType.RELOADING,
        -> PullRefreshIndicator(
        refreshing = isRefreshing,
        state = pullRefreshState,
        modifier = Modifier.align(Alignment.TopCenter)
      )

      else -> {}
    }
  }
}

@Composable
internal fun BundlesView(
  viewState: BundlesViewUiState,
  navigate: (String) -> Unit,
  installedTrackedPackages: List<String> = emptyList(),
  homeNativeAd: HomeNativeAdViewModel? = null,
  homeDeepNativeAd: HomeDeepNativeAdViewModel? = null,
  genreHome: GenreHome? = null,
  onShowLoading: (Boolean) -> Unit
) {
  val bundleTypes = remember(viewState.bundles) { viewState.bundles.map { bundle -> bundle.type } }

  // Both home slots are located from the *effective* configured position (the remote value once
  // read, the default before that), whether or not an ad has loaded, so a late-loading primary ad
  // never moves the deep one, neither ad sits next to a sponsored bundle, and each is requested
  // only when a valid spot exists and that spot is near the visible range.
  val nativeAd = homeNativeAd?.uiState?.collectAsState()?.value as? NativeAdUiState.Loaded
  val primaryConfiguredPosition = homeNativeAd?.configuredPosition?.collectAsState()?.value
  val primaryIndex = remember(bundleTypes, primaryConfiguredPosition, homeNativeAd) {
    if (homeNativeAd == null) null else {
      HomeNativeAdLayout.firstIndex(
        bundleTypes = bundleTypes,
        position = primaryConfiguredPosition ?: NativeAdPlacement.HOME_BUNDLE.defaultPosition,
      )
    }
  }
  val nativeAdIndex = primaryIndex.takeIf { nativeAd != null }

  val deepAd = homeDeepNativeAd?.uiState?.collectAsState()?.value as? NativeAdUiState.Loaded
  val deepConfiguredPosition = homeDeepNativeAd?.configuredPosition?.collectAsState()?.value
  val deepConfiguredGap = homeDeepNativeAd?.configuredMinGap?.collectAsState()?.value
  val deepIndex = remember(
    bundleTypes, primaryIndex, deepConfiguredPosition, deepConfiguredGap, homeDeepNativeAd,
  ) {
    if (homeDeepNativeAd == null) null else {
      HomeNativeAdLayout.deepIndex(
        bundleTypes = bundleTypes,
        firstIndex = primaryIndex,
        requestedIndex = deepConfiguredPosition ?: NativeAdPlacement.HOME_DEEP.defaultPosition,
        minGap = deepConfiguredGap ?: NativeAdConfig.DEFAULT_MIN_GAP,
      )
    }
  }
  val deepAdIndex = deepIndex.takeIf { deepAd != null }
  val lazyListState = rememberLazyListState()
  val seasons = rememberHomeSeasons()

  // Activity of both home slots follows the host lifecycle and the live visible range.
  val resumed = rememberHostResumed()
  val visibleRange by remember(lazyListState) {
    derivedStateOf {
      val visible = lazyListState.layoutInfo.visibleItemsInfo
      (visible.firstOrNull()?.index ?: 0) to (visible.lastOrNull()?.index ?: 0)
    }
  }
  if (homeNativeAd != null) {
    val primaryNear = HomeNativeAdLayout.isNearVisible(
      primaryIndex, visibleRange.first, visibleRange.second,
    )
    LaunchedEffect(homeNativeAd, primaryNear, resumed, bundleTypes) {
      homeNativeAd.setSlotActive(primaryNear && resumed)
      if (primaryNear) {
        homeNativeAd.startLoading(
          locationCheck = { position, _ -> HomeNativeAdLayout.firstIndex(bundleTypes, position) != null },
        )
      }
    }
    DisposableEffect(homeNativeAd) { onDispose { homeNativeAd.setSlotActive(false) } }
  }
  if (homeDeepNativeAd != null) {
    val deepNear = HomeNativeAdLayout.isNearVisible(
      deepIndex, visibleRange.first, visibleRange.second,
    )
    LaunchedEffect(homeDeepNativeAd, deepNear, resumed, bundleTypes, primaryIndex) {
      homeDeepNativeAd.setSlotActive(deepNear && resumed)
      if (deepNear) {
        homeDeepNativeAd.startLoading(
          locationCheck = { position, minGap ->
            HomeNativeAdLayout.deepIndex(bundleTypes, primaryIndex, position, minGap) != null
          },
        )
      }
    }
    DisposableEffect(homeDeepNativeAd) { onDispose { homeDeepNativeAd.setSlotActive(false) } }
  }

  Column(
    modifier = Modifier
      .fillMaxSize()
      .wrapContentSize(Alignment.TopCenter)
      .padding(top = 16.dp)
  ) {
    LazyColumn(
      state = rememberBottomBarMenuScrollState(state = lazyListState, route = gamesRoute),
      modifier = Modifier
        .fillMaxSize()
        .wrapContentSize(Alignment.TopCenter),
      contentPadding = PaddingValues(bottom = 72.dp)
    ) {
      itemsIndexed(viewState.bundles) { index, bundle ->
        if (homeNativeAd != null && nativeAd != null && index == nativeAdIndex) {
          NativeAdBundle(
            ad = nativeAd.ad,
            template = homeNativeAd.placement.template,
            onRender = homeNativeAd::render,
          )
        }
        if (homeDeepNativeAd != null && deepAd != null && index == deepAdIndex) {
          NativeAdBundle(
            ad = deepAd.ad,
            template = homeDeepNativeAd.placement.template,
            onRender = homeDeepNativeAd::render,
          )
        }
        WithUTM(
          utmInfo = getBundleHomeUTMInfo(bundle.tag, bundle.type),
          navigate = navigate
        ) { navigate ->
          HomeRowMeta(bundle = bundle, seasons = seasons, navigate = navigate) { navigateTo ->
            when {
              genreHome != null && bundle.tag == GENRES_TAG -> GenreSelectorSlot(
                genres = genreHome.genres,
                navigate = navigateTo,
              )

              genreHome != null && bundle.genreKey() != null -> GenreRowSlot(
                navigate = navigateTo,
              ) { navigateRow, modifier ->
                HomeBundleView(
                  bundle = bundle,
                  navigate = navigateRow,
                  installedTrackedPackages = installedTrackedPackages,
                  onShowLoading = onShowLoading,
                  modifier = modifier,
                )
              }

              bundle.isJustArrivedRow() -> JustArrivedSlot(
                navigate = navigateTo,
              ) { dated, navigateRow, modifier ->
                if (dated) {
                  JustArrivedBundle(bundle = bundle, navigate = navigateRow, modifier = modifier)
                } else {
                  HomeBundleView(
                    bundle = bundle,
                    navigate = navigateRow,
                    installedTrackedPackages = installedTrackedPackages,
                    onShowLoading = onShowLoading,
                    modifier = modifier,
                  )
                }
              }

              bundle.isCollectionRow() -> CollectionSlot(
                navigate = navigateTo,
              ) { grid, navigateRow, modifier ->
                if (grid) {
                  CollectionGridBundle(bundle = bundle, navigate = navigateRow, modifier = modifier)
                } else {
                  HomeBundleView(
                    bundle = bundle,
                    navigate = navigateRow,
                    installedTrackedPackages = installedTrackedPackages,
                    onShowLoading = onShowLoading,
                    modifier = modifier,
                  )
                }
              }

              bundle.isChartRow() -> TrendingSlot(
                navigate = navigateTo,
              ) { ranked, navigateRow, modifier ->
                if (ranked) {
                  RankedChartBundle(bundle = bundle, navigate = navigateRow, modifier = modifier)
                } else {
                  HomeBundleView(
                    bundle = bundle,
                    navigate = navigateRow,
                    installedTrackedPackages = installedTrackedPackages,
                    onShowLoading = onShowLoading,
                    modifier = modifier,
                  )
                }
              }

              bundle.isMyGamesRow() -> MyGamesSlot(
                navigate = navigateTo,
              ) { strip, navigateRow, modifier ->
                if (strip) {
                  MyGamesStripBundle(
                    title = bundle.title.translateOrKeep(LocalContext.current),
                    icon = bundle.bundleIcon,
                    navigate = navigateRow,
                    spaceBy = 32,
                    modifier = modifier,
                  )
                } else {
                  HomeBundleView(
                    bundle = bundle,
                    navigate = navigateRow,
                    installedTrackedPackages = installedTrackedPackages,
                    onShowLoading = onShowLoading,
                    modifier = modifier,
                  )
                }
              }

              // Asked of the row as it is drawn: Aptoide hides the title of some rows, and
              // the See All with it
              bundle.hideActionItemCurationTitleForVanilla().isEditorialCardRow() ->
                HomeEditorialSlot(navigate = navigateTo) { appCard, navigateRow, modifier ->
                  if (appCard) {
                    EditorialAppCardBundle(
                      bundle = bundle.hideActionItemCurationTitleForVanilla(),
                      navigate = navigateRow,
                      modifier = modifier,
                      spaceBy = 32,
                      readsV7 = true,
                    )
                  } else {
                    HomeBundleView(
                      bundle = bundle,
                      navigate = navigateRow,
                      installedTrackedPackages = installedTrackedPackages,
                      onShowLoading = onShowLoading,
                      modifier = modifier,
                    )
                  }
                }

              else -> HomeBundleView(
                bundle = bundle,
                navigate = navigateTo,
                installedTrackedPackages = installedTrackedPackages,
                onShowLoading = onShowLoading,
              )
            }
          }
        }
      }
    }
  }
}

/**
 * One row of the home, as its type draws it. [modifier] goes on the rows that show a list of
 * apps read by their tag, the ones a genre row or the Just Arrived row can be, and on the
 * Editorial row and the My Games row.
 */
@Composable
private fun HomeBundleView(
  bundle: Bundle,
  navigate: (String) -> Unit,
  installedTrackedPackages: List<String>,
  onShowLoading: (Boolean) -> Unit,
  modifier: Modifier = Modifier,
) {
  // A card of a home answered whole says itself what it shows and where it leads
  val promo = bundle.content as? BundleContent.Promo
  if (promo != null) {
    PromoCardView(
      bundle = bundle,
      promo = promo,
      navigate = navigate,
      spaceBy = 32,
    )
  } else when (bundle.type) {
    Type.FEATURE_GRAPHIC -> FeaturedBannerView(
      bundle = bundle,
      navigate = navigate,
      spaceBy = 32,
    )

    Type.APP_GRID -> AppsGridBundle(
      bundle = bundle,
      navigate = navigate,
      spaceBy = 32,
      modifier = modifier,
    )

    // A row this home places is v7's, as the home is
    Type.EDITORIAL -> EditorialBundle(
      bundle = bundle.hideActionItemCurationTitleForVanilla(),
      modifier = modifier,
      navigate = navigate,
      spaceBy = 32,
      readsV7 = true,
    )

    Type.CAROUSEL -> {
      if (isEditorsChoiceRow(bundle.tag)) {
        EditorsChoiceSlot(bundle = bundle, navigate = navigate) { slotNavigate, seen ->
          EditorsChoiceBundle(
            bundle = bundle,
            navigate = slotNavigate,
            modifier = seen,
            spaceBy = 32,
          )
        }
      } else {
        CarouselBundle(
          bundle = bundle,
          navigate = navigate,
          spaceBy = 32,
          modifier = modifier,
        )
      }
    }

    // Aptoide's home gives the Editor's Choice row this layout: the same test
    Type.CAROUSEL_LARGE -> if (isEditorsChoiceRow(bundle.tag)) {
      EditorsChoiceSlot(bundle = bundle, navigate = navigate) { slotNavigate, seen ->
        CarouselLargeBundle(
          bundle = bundle,
          navigate = slotNavigate,
          modifier = modifier.then(seen),
          spaceBy = 32,
        )
      }
    } else {
      CarouselLargeBundle(
        bundle = bundle,
        navigate = navigate,
        spaceBy = 32,
        modifier = modifier,
      )
    }

    Type.CATEGORIES -> CategoriesBundle(
      bundle = bundle,
      navigate = navigate,
      spaceBy = 32
    )

    Type.MY_GAMES -> MyGamesBundleView(
      title = bundle.title.translateOrKeep(LocalContext.current),
      icon = bundle.bundleIcon,
      navigate = navigate,
      spaceBy = 32,
      modifier = modifier,
    )

    Type.PUBLISHER_TAKEOVER -> PublisherTakeOverBundle(
      bundle = bundle,
      navigate = navigate,
      spaceBy = 32
    )

    Type.GAMES_FEED -> GamesFeedBundle(
      bundle = bundle,
      navigate = navigate,
      installedTrackedPackages = installedTrackedPackages,
      spaceBy = 32
    )

    Type.APPC_BANNER -> BonusSectionView(
      bundle = bundle,
      navigate = navigate,
      spaceBy = 32
    )

    Type.NEW_APP -> NewAppPromotionalView(
      bundle = bundle,
      navigate = navigate,
      spaceBy = 32
    )

    Type.NEW_APP_VERSION -> NewAppVersionPromotionalView(
      bundle = bundle,
      navigate = navigate,
      spaceBy = 32
    )

    Type.NEWS_ITEM -> NewsPromotionalView(
      bundle = bundle,
      navigate = navigate,
      spaceBy = 32
    )

    Type.IN_GAME_EVENT -> EventPromotionalView(
      bundle = bundle,
      navigate = navigate,
      spaceBy = 32
    )

    Type.APP_COMING_SOON -> AppComingSoonPromotionalView(
      bundle = bundle,
      spaceBy = 32
    )

    Type.RTB_PROMO -> RTBSectionView(
      bundle = bundle.copy(title = "Highlighted".translateOrKeep(LocalContext.current)),
      navigate = navigate,
      spaceBy = 32,
      onShowLoading = onShowLoading
    )

    Type.PLAY_AND_EARN -> PaEBundleView(
      navigate = navigate,
      spaceBy = 32
    )

    else -> Unit
  }
}

@Composable
fun LoadingBundleView(height: Dp) {
  Box(
    modifier = Modifier
      .fillMaxWidth()
      .height(height),
    contentAlignment = Alignment.Center,
  ) {
    IndeterminateCircularLoading(color = Palette.Primary)
  }
}

@Composable
fun BundleHeader(
  title: String,
  icon: String?,
  hasMoreAction: Boolean,
  onClick: () -> Unit = {},
  titleColor: Color = Color.Unspecified,
  iconColor: Color? = null,
  tag: String? = null,
) {
  val label = stringResource(R.string.button_see_all_title)
  val deadline = LocalRowDeadline.current
  val described = if (tag == null) "$title bundle" else "$title, $tag bundle"
  if (deadline == null) {
    Row(
      modifier = Modifier
        .bundleHeaderSemantics(described, hasMoreAction, label, onClick)
        .fillMaxWidth()
        .padding(top = 0.dp, start = 16.dp, end = 16.dp, bottom = 16.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically
    ) {
      BundleHeaderTitle(title, icon, hasMoreAction, onClick, titleColor, iconColor, tag)
    }
  } else {
    // A seasonal row says when it ends, under its title
    Column(
      modifier = Modifier
        .bundleHeaderSemantics("$described, $deadline", hasMoreAction, label, onClick)
        .fillMaxWidth()
        .padding(top = 0.dp, start = 16.dp, end = 16.dp, bottom = 16.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        BundleHeaderTitle(title, icon, hasMoreAction, onClick, titleColor, iconColor, tag)
      }
      Text(
        text = deadline,
        modifier = Modifier.padding(top = 4.dp),
        style = AGTypography.InputsXS,
        color = Palette.Primary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

private fun Modifier.bundleHeaderSemantics(
  description: String,
  hasMoreAction: Boolean,
  label: String,
  onClick: () -> Unit,
): Modifier = clearAndSetSemantics {
  heading()
  contentDescription = description
  if (hasMoreAction) {
    onClick(label = label) {
      onClick()
      true
    }
  }
}

@Composable
private fun RowScope.BundleHeaderTitle(
  title: String,
  icon: String?,
  hasMoreAction: Boolean,
  onClick: () -> Unit,
  titleColor: Color,
  iconColor: Color?,
  tag: String?,
) {
  Row(
    verticalAlignment = Alignment.CenterVertically,
    modifier = Modifier.weight(1f, fill = false)
  ) {
    icon?.let {
      AptoideAsyncImage(
        modifier = Modifier
          .padding(end = 8.dp)
          .size(24.dp),
        data = icon,
        contentDescription = null,
      )
    }
    if (tag == null) {
      BundleTitle(title = title, color = titleColor)
    } else {
      // A label that does not fit beside the title goes under it, whole: it is a disclosure
      FlowRow(
        modifier = Modifier.weight(1f, fill = false),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
      ) {
        BundleTitle(title = title, color = titleColor)
        // As a sponsored list item is labelled in the browsing lists (NativeAdListCard)
        Text(
          text = tag,
          maxLines = 1,
          softWrap = false,
          style = AGTypography.InputsS,
          color = Palette.GreyLight,
        )
      }
    }
  }
  if (hasMoreAction) {
    SeeMoreView(
      onClick = onClick,
      iconColor = iconColor,
    )
  }
}

@Composable
private fun BundleTitle(
  title: String,
  color: Color,
) {
  Text(
    text = title.translateOrKeep(LocalContext.current),
    maxLines = 2,
    modifier = Modifier.clearAndSetSemantics { },
    style = AGTypography.Title,
    color = color,
    overflow = TextOverflow.Ellipsis
  )
}

@Composable
fun SeeMoreView(
  modifier: Modifier = Modifier,
  onClick: () -> Unit,
  iconColor: Color? = null,
) {
  Row(
    modifier = modifier
      .padding(start = 8.dp)
      .clickable {
        onClick()
      },
    verticalAlignment = Alignment.CenterVertically
  ) {
    Text(
      text = stringResource(R.string.button_see_all_title),
      modifier = Modifier.padding(end = 4.dp),
      style = AGTypography.InputsM,
      overflow = TextOverflow.Ellipsis,
      maxLines = 2,
    )
    Image(
      modifier = Modifier
        .requiredSize(24.dp)
        .padding(all = 3.dp),
      imageVector = getForward(iconColor ?: Palette.Primary),
      contentDescription = null,
    )
  }
}

@SuppressLint("ConfigurationScreenWidthHeight")
@Composable
fun HorizontalPagerView(
  appsList: List<App>,
  modifier: Modifier = Modifier,
  scrollSpeedInSeconds: Long = DEFAULT_AUTO_SCROLL_SPEED,
  content: @Composable (modifier: Modifier, page: Int, app: App, isCurrentPage: Boolean) -> Unit,
) {
  val screenWidth = LocalConfiguration.current.screenWidthDp.dp
  val padding = (screenWidth - 280.dp - 16.dp) / 2 + 8.dp
  val contentPadding = PaddingValues(
    start = padding,
    end = padding
  )

  val initialItem = remember(appsList) {
    calculateLoopedBundleInitialItem(appsList.size)
  }

  val pagerState = rememberPagerState(
    initialPage = initialItem,
    pageCount = { Int.MAX_VALUE }
  )
  val scope = rememberCoroutineScope()

  val autoScrollViewModel = perCarouselViewModel(
    carouselTag = appsList.hashCode().toString(),
    scrollSpeedInSeconds = scrollSpeedInSeconds.takeIf { it > 0L } ?: DEFAULT_AUTO_SCROLL_SPEED
  )
  val currentPage by autoScrollViewModel.uiState.collectAsState()

  LaunchedEffect(initialItem) {
    pagerState.animateScrollToPage(
      page = initialItem,
      animationSpec = tween(durationMillis = 500)
    )
  }

  /*Used when the current page state is changed in the AutoScrollViewModel*/
  LaunchedEffect(currentPage) {
    currentPage?.let {
      scope.launch {
        pagerState.animateScrollToPage(
          page = it,
          animationSpec = tween(durationMillis = 500)
        )
      }
    }
  }

  /* Used to update the current page in the autoscroll ViewModel */
  LaunchedEffect(pagerState.isScrollInProgress) {
    if (pagerState.isScrollInProgress)
      autoScrollViewModel.cancel()
    else
      autoScrollViewModel.start()
  }

  LaunchedEffect(pagerState.currentPage) {
    autoScrollViewModel.updateCurrentItem(pagerState.currentPage)
  }

  SwipeListener(interactionSource = pagerState.interactionSource)
  HorizontalPager(
    pageSpacing = 16.dp,
    contentPadding = contentPadding,
    state = pagerState,
    modifier = modifier.semantics {
      collectionInfo = CollectionInfo(1, appsList.size)
    }
  ) { index ->
    val page = (index - 1).floorMod(appsList.size)
    val app = appsList[page]
    val pageModifier = Modifier
      .graphicsLayer {
        val pageOffset = (
          (pagerState.currentPage - index) + pagerState
            .currentPageOffsetFraction
          )

        lerp(
          start = 0.87f,
          stop = 1f,
          fraction = 1f - pageOffset.absoluteValue.coerceIn(0f, 1f)
        ).also { scale ->
          scaleY = scale
          scaleX = scale

          translationX = ((size.width - (size.width * scale)) / 2) * pageOffset.sign
        }
      }
    content(
      pageModifier,
      page,
      app,
      page == pagerState.currentPage.minus(1).floorMod(appsList.size)
    )
  }
}

@Composable
fun LoadingView(modifier: Modifier = Modifier) {
  Column(
    modifier = modifier
      .fillMaxWidth()
      .fillMaxHeight(),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.Center
  ) {
    IndeterminateCircularLoading(color = Palette.Primary)
  }
}

@Composable
fun getSeeMoreRouteNavigation(
  bundle: Bundle,
  navigate: (String) -> Unit,
): () -> Unit {
  val analyticsContext = AnalyticsContext.current
  val bundleAnalytics = rememberBundleAnalytics()

  val context = LocalContext.current
  val title = encode(bundle.title.translateOrKeep(context))
  return {
    bundleAnalytics.sendSeeAllClick(analyticsContext)
    navigate(
      buildSeeMoreRoute(title, "${bundle.tag}-more")
        .withBundleMeta(bundle.meta.copy(tag = "${bundle.tag}-more"))
    )
  }
}

fun calculateLoopedBundleInitialItem(appsListSize: Int): Int {
  val numberOfLists: Int = Int.MAX_VALUE / appsListSize
  val middleList: Int = numberOfLists / 2
  val middleListLastIndex: Int = middleList * appsListSize
  return (middleListLastIndex - appsListSize) + 1
}

fun Int.floorMod(other: Int): Int = when (other) {
  0 -> this
  else -> this - floorDiv(other) * other
}

private fun BundlesViewUiState.filterHMD(): BundlesViewUiState {
  return if (isHmd && isHmdDevice) {
    this
  } else {
    this.copy(bundles = bundles.filter { it.tag != "apps-group-hmd-controller" })
  }
}

private fun BundlesViewUiState.filterExcludedBundleTypes(): BundlesViewUiState =
  copy(bundles = bundles.filterNot { it.type in EXCLUDED_HOME_BUNDLE_TYPES })

fun List<Bundle>.injectGamesFeed(): List<Bundle> {
  val gamesFeedBundle = Bundle(
    title = "Roblox",
    actions = emptyList(),
    type = Type.GAMES_FEED,
    tag = "games-feed",
    bundleIcon = null,
    background = null,
    view = null
  )

  return toMutableList().apply {
    add(0, gamesFeedBundle)
  }
}

@Composable
private fun BundlesViewUiState.injectPaEBundle(): BundlesViewUiState {
  val shouldShowPlayAndEarn = rememberShouldShowPlayAndEarn()

  if (shouldShowPlayAndEarn) {
    val paeBundle = Bundle(
      title = stringResource(R.string.play_and_earn_title),
      actions = emptyList(),
      type = Type.PLAY_AND_EARN,
      tag = "play-and-earn-injected-bundle"
    )

    return copy(
      bundles = bundles.toMutableList().apply {
        if (bundles.size >= 3) {
          add(2, paeBundle)
        } else {
          add(paeBundle)
        }
      }
    )
  } else {
    return this
  }
}

fun String.translateOrKeep(localContext: Context): String {
  return translatedTitles[this]
    ?.let { localContext.getString(it) }
    ?: this
}

private fun Bundle.hideActionItemCurationTitleForVanilla(): Bundle =
  if (BuildConfig.FLAVOR_brand == "vanilla" && tag.startsWith("action-item-curation-")) {
    copy(title = "")
  } else {
    this
  }
