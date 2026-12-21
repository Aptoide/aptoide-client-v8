package com.aptoide.android.aptoidegames.home

import android.annotation.SuppressLint
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.Scaffold
import androidx.compose.material.Snackbar
import androidx.compose.material.SnackbarHost
import androidx.compose.material.SnackbarHostState
import androidx.compose.material.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.window.Popup
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import cm.aptoide.pt.extensions.animatedComposable
import cm.aptoide.pt.extensions.staticComposable
import com.aptoide.android.aptoidegames.AptoideGamesBottomSheet
import com.aptoide.android.aptoidegames.BottomSheetContent
import com.aptoide.android.aptoidegames.account.accountDeletionScreen
import com.aptoide.android.aptoidegames.account.accountEmailSignInScreen
import com.aptoide.android.aptoidegames.account.accountSignInScreen
import com.aptoide.android.aptoidegames.apkfy.presentation.ApkfyHandler
import com.aptoide.android.aptoidegames.apkfy.presentation.RobloxApkfyRecommendationScreen
import com.aptoide.android.aptoidegames.apkfy.presentation.apkfyScreen
import com.aptoide.android.aptoidegames.apkfy.presentation.detailedApkfyRoute
import com.aptoide.android.aptoidegames.apkfy.presentation.detailedApkfyScreen
import com.aptoide.android.aptoidegames.apkfy.presentation.freeFireApkfyRewardRoute
import com.aptoide.android.aptoidegames.apkfy.presentation.freeFireApkfyRewardScreen
import com.aptoide.android.aptoidegames.apkfy.presentation.robloxApkfyRecommendationRoute
import com.aptoide.android.aptoidegames.apkfy.presentation.robloxApkfyRewardRoute
import com.aptoide.android.aptoidegames.apkfy.presentation.robloxApkfyRewardScreen
import com.aptoide.android.aptoidegames.apkfy.presentation.robloxApkfyRoute
import com.aptoide.android.aptoidegames.apkfy.presentation.robloxApkfyScreen
import com.aptoide.android.aptoidegames.appview.appReviewsScreen
import com.aptoide.android.aptoidegames.appview.appViewScreen
import com.aptoide.android.aptoidegames.appview.permissions.appPermissionsScreen
import com.aptoide.android.aptoidegames.appview.reviewFormScreen
import com.aptoide.android.aptoidegames.bottom_bar.AppGamesBottomBar
import com.aptoide.android.aptoidegames.categories.presentation.allCategoriesScreen
import com.aptoide.android.aptoidegames.categories.presentation.categoryDetailScreen
import com.aptoide.android.aptoidegames.editorial.editorialBySlugScreen
import com.aptoide.android.aptoidegames.editorial.editorialScreen
import com.aptoide.android.aptoidegames.editorial.seeMoreEditorialScreen
import com.aptoide.android.aptoidegames.feature_apps.presentation.seeAllMyGamesScreen
import com.aptoide.android.aptoidegames.feature_apps.presentation.seeMoreBonusScreen
import com.aptoide.android.aptoidegames.feature_apps.presentation.seeMoreScreen
import com.aptoide.android.aptoidegames.feature_rtb.presentation.rtbSeeMoreScreen
import com.aptoide.android.aptoidegames.gamegenie.presentation.gameGenieScreen
import com.aptoide.android.aptoidegames.gamegenie.presentation.gameGenieSearchScreen
import com.aptoide.android.aptoidegames.gamegenie.presentation.genieRoute
import com.aptoide.android.aptoidegames.gamegenie.presentation.genieSearchRoute
import com.aptoide.android.aptoidegames.gamesfeed.presentation.gamesFeedScreen
import com.aptoide.android.aptoidegames.installer.UserActionDialog
import com.aptoide.android.aptoidegames.mmp.WithUTM
import com.aptoide.android.aptoidegames.notifications.NotificationsPermissionRequester
import com.aptoide.android.aptoidegames.permissions.notifications.NotificationsPermissionViewModel
import com.aptoide.android.aptoidegames.play_and_earn.presentation.installs.PaEInstallLimitSnack
import com.aptoide.android.aptoidegames.play_and_earn.presentation.level_up.levelUpScreen
import com.aptoide.android.aptoidegames.play_and_earn.presentation.history.playAndEarnHistoryScreen
import com.aptoide.android.aptoidegames.play_and_earn.presentation.permissions.playAndEarnPermissionsScreen
import com.aptoide.android.aptoidegames.play_and_earn.presentation.rewards.ClaimedRewardDialog
import com.aptoide.android.aptoidegames.play_and_earn.presentation.rewards.PaERewardType
import com.aptoide.android.aptoidegames.play_and_earn.presentation.rewards.SignInBonusNoticeSnack
import com.aptoide.android.aptoidegames.play_and_earn.presentation.rewards.SignInBonusRefusedSnack
import com.aptoide.android.aptoidegames.play_and_earn.presentation.rewards.playAndEarnNotEligibleInfoScreen
import com.aptoide.android.aptoidegames.play_and_earn.presentation.rewards.playAndEarnRewardsPausedInfoScreen
import com.aptoide.android.aptoidegames.play_and_earn.presentation.rewards.playAndEarnRewardsScreen
import com.aptoide.android.aptoidegames.play_and_earn.presentation.sign_in.playAndEarnInstallSignInScreen
import com.aptoide.android.aptoidegames.play_and_earn.presentation.sign_in.playAndEarnRewardSignInRoute
import com.aptoide.android.aptoidegames.play_and_earn.presentation.sign_in.playAndEarnRewardSignInScreen
import com.aptoide.android.aptoidegames.play_and_earn.presentation.sign_in.playAndEarnSignInRoute
import com.aptoide.android.aptoidegames.play_and_earn.presentation.sign_in.playAndEarnSignInScreen
import com.aptoide.android.aptoidegames.play_and_earn.presentation.unit_exchange_flow.buildExchangeEmailRoute
import com.aptoide.android.aptoidegames.play_and_earn.presentation.unit_exchange_flow.buildExchangeSuccessRoute
import com.aptoide.android.aptoidegames.play_and_earn.presentation.unit_exchange_flow.buildPickRewardRoute
import com.aptoide.android.aptoidegames.play_and_earn.presentation.unit_exchange_flow.exchangeEmailScreen
import com.aptoide.android.aptoidegames.play_and_earn.presentation.unit_exchange_flow.exchangeSuccessScreen
import com.aptoide.android.aptoidegames.play_and_earn.presentation.unit_exchange_flow.pickRewardScreen
import com.aptoide.android.aptoidegames.play_and_earn.presentation.unit_exchange_flow.redeemRewardScreen
import com.aptoide.android.aptoidegames.promo_codes.PromoCodeBottomSheet
import com.aptoide.android.aptoidegames.promo_codes.rememberPromoCodeApp
import com.aptoide.android.aptoidegames.promotions.presentation.PromotionDialog
import com.aptoide.android.aptoidegames.search.presentation.searchScreen
import com.aptoide.android.aptoidegames.settings.settingsScreen
import com.aptoide.android.aptoidegames.theme.AptoideTheme
import com.aptoide.android.aptoidegames.theme.Palette
import com.aptoide.android.aptoidegames.toolbar.AppGamesToolBar
import com.aptoide.android.aptoidegames.updates.presentation.updatesScreen
import kotlinx.coroutines.launch

private val routesWithoutTopBar = listOf(
  genieRoute,
  detailedApkfyRoute,
  genieSearchRoute,
  robloxApkfyRoute,
  robloxApkfyRecommendationRoute,
  robloxApkfyRewardRoute,
  freeFireApkfyRewardRoute,
)

// Routes that intentionally draw behind the status bar (they handle the inset themselves)
private val fullBleedRoutes = listOf(
  robloxApkfyRewardRoute,
  freeFireApkfyRewardRoute,
)

@SuppressLint("UnusedMaterialScaffoldPaddingParameter")
@Composable
fun MainView(navController: NavHostController) {
  //val themeViewModel = hiltViewModel<AppThemeViewModel>()
  //val isDarkTheme by themeViewModel.uiState.collectAsState()
  val notificationsPermissionViewModel = hiltViewModel<NotificationsPermissionViewModel>()
  val showNotificationsRationaleDialog by notificationsPermissionViewModel.uiState.collectAsState()
  val snackBarHostState = remember { SnackbarHostState() }
  val coroutineScope = rememberCoroutineScope()
  val goBackHome: () -> Unit = { navController.popToHome() }

  var showTopBar by remember { mutableStateOf(true) }
  var padStatusBar by remember { mutableStateOf(false) }
  val (promoCodeApp, clearPromoCode) = rememberPromoCodeApp()

  val currentRoute =
    navController.currentBackStackEntryFlow.collectAsState(initial = navController.currentBackStackEntry)

  LaunchedEffect(currentRoute.value?.destination?.route) {
    val route = currentRoute.value?.destination?.route
    showTopBar = route == null || routesWithoutTopBar.none(route::contains)
    padStatusBar = !showTopBar && route != null && fullBleedRoutes.none(route::contains)
  }

  AptoideTheme {
    WithUTM(
      source = "aptoide",
      medium = "store-placement",
      campaign = "organic-discovery",
      navigate = navController::navigateTo
    ) { navigate ->
      AptoideGamesBottomSheet(
        navigate = navigate
      ) { showBottomSheet ->
        Scaffold(
          snackbarHost = {
            SnackbarHost(hostState = snackBarHostState) {
              Popup {
                Snackbar(
                  snackbarData = it,
                  modifier = Modifier
                    .focusable(false)
                    .clearAndSetSemantics {},
                  backgroundColor = Palette.GreyDark,
                  contentColor = Palette.White
                )
              }
            }
          },
          bottomBar = {
            AppGamesBottomBar(navController = navController)
          },
          topBar = {
            if (showTopBar) {
              AppGamesToolBar(
                navigate = {
                  // Compared without the query: the chip's route says its entry (AND-1011).
                  val current = currentRoute.value?.destination?.route?.substringBefore("?")
                  if (current != it.substringBefore("?")) {
                    navController.navigateTo(it)
                  }
                },
                goBackHome
              )
            }
          }
        ) { padding ->
          NotificationsPermissionRequester(
            showDialog = showNotificationsRationaleDialog,
            onDismiss = { notificationsPermissionViewModel.dismissDialog() },
            onPermissionResult = {}
          )

          PromotionDialog(navigate = navController::navigateTo)

          ClaimedRewardDialog(navigate = navController::navigateTo)

          SignInBonusRefusedSnack(
            showSnack = { message, actionLabel ->
              snackBarHostState.showSnackbar(message = message, actionLabel = actionLabel)
            }
          )

          // AND-1009: a bonus claim that ended otherwise also says so, with Retry on a failure.
          SignInBonusNoticeSnack(
            showSnack = { message, actionLabel, duration ->
              snackBarHostState.showSnackbar(
                message = message,
                actionLabel = actionLabel,
                duration = duration,
              ) == SnackbarResult.ActionPerformed
            }
          )

          PaEInstallLimitSnack(
            showSnack = { message, duration ->
              coroutineScope.launch {
                snackBarHostState.showSnackbar(message = message, duration = duration)
              }
            }
          )

          Box(
            modifier = Modifier
              .padding(padding)
              .consumeWindowInsets(padding)
              .then(if (padStatusBar) Modifier.statusBarsPadding() else Modifier)
              .navigationBarsPadding()
              .imePadding()
          ) {
            NavigationGraph(
              navController,
              showSnack = {
                coroutineScope.launch {
                  snackBarHostState.showSnackbar(message = it)
                }
              },
              showBottomSheet = showBottomSheet
            )
          }
          ApkfyHandler(navigate = navController::navigateTo)

          LaunchedEffect(promoCodeApp) {
            if (promoCodeApp != null) {
              showBottomSheet(
                PromoCodeBottomSheet(
                  promoCode = promoCodeApp,
                  showSnack = {
                    coroutineScope.launch {
                      snackBarHostState.showSnackbar(message = it)
                    }
                  }
                )
              )
              clearPromoCode()
            }
          }
        }
      }
      UserActionDialog()
    }
  }
}

private fun NavBackStackEntry.lifecycleIsResumed() =
  this.lifecycle.currentState == Lifecycle.State.RESUMED

// Without the arguments: a route's optional query (e.g. the hub's entry) names the same screen.
private fun String.getRouteScreenName() = this.substringBefore("/").substringBefore("?")

/** Goes back to home, closing what was opened over it. See [gamesRoutePattern]. */
fun NavHostController.popToHome() {
  popBackStack(route = gamesRoutePattern, inclusive = false)
}

fun NavHostController.navigateTo(route: String) {
  if (route.substringBefore("?") == graph.startDestinationRoute?.substringBefore("?")) {
    //Navigating to the start destination (home): if it's already on top (e.g. opening a specific
    //home tab from within home) reuse it in place; otherwise push it on top, preserving the
    //back stack below so the user can return to where they came from.
    navigate(route) {
      launchSingleTop = true
    }
    return
  }
  currentBackStackEntry?.let {
    if (!it.lifecycleIsResumed()
      && currentDestination?.route?.getRouteScreenName() == route.getRouteScreenName()
    ) { //Avoids duplicate navigation events to the same screen
      return
    } else {
      navigate(route)
    }
  } ?: navigate(route) //Still navigates as a safe measure in case the currentBackStackEntry is null
}

@Composable
private fun NavigationGraph(
  navController: NavHostController,
  showSnack: (String) -> Unit,
  showBottomSheet: (BottomSheetContent?) -> Unit,
) {
  NavHost(
    navController = navController,
    startDestination = gamesRoute
  ) {
    staticComposable(
      navigate = navController::navigateTo,
      goBack = navController::navigateUp,
      screenData = gamesScreen()
    )

    animatedComposable(
      navigate = navController::navigateTo,
      goBack = navController::navigateUp,
      screenData = settingsScreen(showSnack = showSnack)
    )

    animatedComposable(
      navigate = navController::navigateTo,
      goBack = navController::navigateUp,
      screenData = appViewScreen(showBottomSheet = showBottomSheet)
    )

    staticComposable(
      navigate = navController::navigateTo,
      goBack = navController::navigateUp,
      screenData = searchScreen()
    )

    animatedComposable(
      navigate = navController::navigateTo,
      goBack = navController::navigateUp,
      screenData = editorialScreen()
    )

    animatedComposable(
      navigate = navController::navigateTo,
      goBack = navController::navigateUp,
      screenData = editorialBySlugScreen()
    )

    animatedComposable(
      navigate = navController::navigateTo,
      goBack = navController::navigateUp,
      screenData = seeMoreScreen()
    )

    animatedComposable(
      navigate = navController::navigateTo,
      goBack = navController::navigateUp,
      screenData = seeMoreBonusScreen()
    )

    animatedComposable(
      navigate = navController::navigateTo,
      goBack = navController::navigateUp,
      screenData = rtbSeeMoreScreen()
    )

    animatedComposable(
      navigate = navController::navigateTo,
      goBack = navController::navigateUp,
      screenData = seeAllMyGamesScreen()
    )

    staticComposable(
      navigate = navController::navigateTo,
      goBack = navController::navigateUp,
      screenData = allCategoriesScreen()
    )

    animatedComposable(
      navigate = navController::navigateTo,
      goBack = navController::navigateUp,
      screenData = seeMoreEditorialScreen()
    )

    animatedComposable(
      navigate = navController::navigateTo,
      goBack = navController::navigateUp,
      screenData = categoryDetailScreen()
    )

    animatedComposable(
      navigate = navController::navigateTo,
      goBack = navController::navigateUp,
      screenData = appPermissionsScreen()
    )

    staticComposable(
      navigate = navController::navigateTo,
      goBack = navController::navigateUp,
      screenData = updatesScreen()
    )

    staticComposable(
      navigate = navController::navigateTo,
      goBack = navController::navigateUp,
      screenData = gameGenieScreen(showBottomSheet = showBottomSheet)
    )

    staticComposable(
      navigate = navController::navigateTo,
      goBack = navController::navigateUp,
      screenData = gameGenieSearchScreen()
    )

    animatedComposable(
      navigate = navController::navigateTo,
      goBack = navController::navigateUp,
      screenData = apkfyScreen()
    )

    animatedComposable(
      navigate = navController::navigateTo,
      goBack = navController::navigateUp,
      screenData = detailedApkfyScreen()
    )

    animatedComposable(
      navigate = navController::navigateTo,
      goBack = navController::navigateUp,
      screenData = robloxApkfyScreen()
    )

    animatedComposable(
      navigate = navController::navigateTo,
      goBack = navController::navigateUp,
      screenData = RobloxApkfyRecommendationScreen()
    )

    animatedComposable(
      navigate = navController::navigateTo,
      goBack = navController::navigateUp,
      screenData = robloxApkfyRewardScreen(
        navigateToSignIn = {
          navController.navigate(playAndEarnRewardSignInRoute)
        },
        navigateToHome = { navController.popToHome() }
      )
    )

    animatedComposable(
      navigate = navController::navigateTo,
      goBack = navController::navigateUp,
      screenData = freeFireApkfyRewardScreen(
        navigateToSignIn = {
          navController.navigate(playAndEarnRewardSignInRoute)
        },
        navigateToHome = { navController.popToHome() }
      )
    )

    animatedComposable(
      navigate = navController::navigateTo,
      goBack = navController::navigateUp,
      screenData = gamesFeedScreen()
    )

    animatedComposable(
      navigate = navController::navigateTo,
      goBack = navController::navigateUp,
      screenData = playAndEarnRewardsScreen()
    )

    // Not inside the restricted gate: a restricted account reads its own history (AND-1012, P10).
    animatedComposable(
      navigate = navController::navigateTo,
      goBack = navController::navigateUp,
      screenData = playAndEarnHistoryScreen()
    )

    animatedComposable(
      navigate = navController::navigateTo,
      goBack = navController::navigateUp,
      screenData = playAndEarnSignInScreen()
    )

    animatedComposable(
      navigate = navController::navigateTo,
      goBack = navController::navigateUp,
      screenData = accountSignInScreen()
    )

    animatedComposable(
      navigate = navController::navigateTo,
      goBack = navController::navigateUp,
      screenData = accountEmailSignInScreen()
    )

    animatedComposable(
      navigate = navController::navigateTo,
      goBack = navController::navigateUp,
      screenData = accountDeletionScreen(showSnack = showSnack)
    )

    animatedComposable(
      navigate = navController::navigateTo,
      goBack = navController::navigateUp,
      screenData = appReviewsScreen()
    )

    animatedComposable(
      navigate = navController::navigateTo,
      goBack = navController::navigateUp,
      screenData = reviewFormScreen(showSnack = showSnack)
    )

    animatedComposable(
      navigate = navController::navigateTo,
      goBack = navController::navigateUp,
      screenData = playAndEarnInstallSignInScreen()
    )

    animatedComposable(
      navigate = navController::navigateTo,
      goBack = navController::navigateUp,
      screenData = playAndEarnRewardsPausedInfoScreen()
    )

    animatedComposable(
      navigate = navController::navigateTo,
      goBack = navController::navigateUp,
      screenData = playAndEarnNotEligibleInfoScreen()
    )

    animatedComposable(
      navigate = navController::navigateTo,
      goBack = navController::navigateUp,
      screenData = playAndEarnRewardSignInScreen()
    )

    animatedComposable(
      navigate = navController::navigateTo,
      goBack = navController::navigateUp,
      screenData = playAndEarnPermissionsScreen(showSnack = showSnack)
    )

    animatedComposable(
      navigate = navController::navigateTo,
      goBack = navController::navigateUp,
      screenData = levelUpScreen()
    )

    animatedComposable(
      navigate = navController::navigateTo,
      goBack = navController::navigateUp,
      screenData = redeemRewardScreen(
        navigateToPickReward = { formattedAmount ->
          navController.navigate(buildPickRewardRoute(formattedAmount))
        }
      )
    )

    animatedComposable(
      navigate = navController::navigateTo,
      goBack = navController::navigateUp,
      screenData = pickRewardScreen(
        navigateToEmail = { rewardType: PaERewardType, formattedAmount: String ->
          navController.navigate(buildExchangeEmailRoute(rewardType, formattedAmount))
        }
      )
    )

    animatedComposable(
      navigate = navController::navigateTo,
      goBack = navController::navigateUp,
      screenData = exchangeEmailScreen(
        navigateToSuccess = { rewardType: PaERewardType, formattedAmount: String, email: String ->
          navController.navigate(buildExchangeSuccessRoute(rewardType, formattedAmount, email))
        }
      )
    )

    animatedComposable(
      navigate = navController::navigateTo,
      goBack = navController::navigateUp,
      screenData = exchangeSuccessScreen()
    )
  }
}
