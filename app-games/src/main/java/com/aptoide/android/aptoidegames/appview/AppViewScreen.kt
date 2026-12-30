package com.aptoide.android.aptoidegames.appview

import android.net.Uri.encode
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CollectionInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.collectionInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.navigation.NavType
import androidx.navigation.navArgument
import androidx.navigation.navDeepLink
import cm.aptoide.pt.aptoide_network.data.network.model.Screenshot
import cm.aptoide.pt.aptoide_ui.textformatter.TextFormatter
import cm.aptoide.pt.extensions.PreviewDark
import cm.aptoide.pt.extensions.ScreenData
import cm.aptoide.pt.extensions.extractVideoId
import cm.aptoide.pt.extensions.formatDownloads
import cm.aptoide.pt.extensions.isYoutubeURL
import cm.aptoide.pt.extensions.openUrlInBrowser
import cm.aptoide.pt.extensions.parseDate
import cm.aptoide.pt.extensions.sendMail
import cm.aptoide.pt.extensions.toFormattedString
import cm.aptoide.pt.feature_apps.data.App
import cm.aptoide.pt.feature_apps.data.randomApp
import cm.aptoide.pt.feature_apps.domain.AppSource
import cm.aptoide.pt.feature_apps.domain.AppSource.Companion.appendIfRequired
import cm.aptoide.pt.feature_apps.domain.Rating
import cm.aptoide.pt.feature_apps.presentation.AppUiState
import cm.aptoide.pt.feature_apps.presentation.rememberApp
import cm.aptoide.pt.feature_editorial.domain.ArticleMeta
import cm.aptoide.pt.play_and_earn.exchange.presentation.rememberExchangeRate
import com.aptoide.android.aptoidegames.APP_LINK_HOST
import com.aptoide.android.aptoidegames.APP_LINK_SCHEMA
import com.aptoide.android.aptoidegames.AppIconImage
import com.aptoide.android.aptoidegames.AptoideAsyncImageWithFullscreen
import com.aptoide.android.aptoidegames.AptoideFeatureGraphicImage
import com.aptoide.android.aptoidegames.AptoideOutlinedText
import com.aptoide.android.aptoidegames.BottomSheetContent
import com.aptoide.android.aptoidegames.BuildConfig
import com.aptoide.android.aptoidegames.R
import com.aptoide.android.aptoidegames.account.accountEmailSignInRoute
import com.aptoide.android.aptoidegames.ads.competitive.CompetitiveTrigger
import com.aptoide.android.aptoidegames.ads.competitive.presentation.CompetitiveAdSlot
import com.aptoide.android.aptoidegames.ads.competitive.presentation.CompetitiveAppViewCard
import com.aptoide.android.aptoidegames.ads.competitive.presentation.rememberCompetitiveAd
import com.aptoide.android.aptoidegames.ads.native_ads.NativeAdSlot
import com.aptoide.android.aptoidegames.ads.native_ads.rememberAppDetailBottomNativeAd
import com.aptoide.android.aptoidegames.ads.native_ads.rememberAppDetailNativeAd
import com.aptoide.android.aptoidegames.analytics.mapOfNonNull
import com.aptoide.android.aptoidegames.analytics.presentation.AnalyticsContext
import com.aptoide.android.aptoidegames.analytics.presentation.rememberGeneralAnalytics
import com.aptoide.android.aptoidegames.analytics.presentation.withAnalytics
import com.aptoide.android.aptoidegames.analytics.presentation.withParameter
import com.aptoide.android.aptoidegames.appview.AppViewHeaderConstants.FEATURE_GRAPHIC_HEIGHT
import com.aptoide.android.aptoidegames.appview.AppViewHeaderConstants.VIDEO_HEIGHT
import com.aptoide.android.aptoidegames.appview.permissions.buildAppPermissionsRoute
import com.aptoide.android.aptoidegames.appview.postinstall.PostInstallRecommendsView
import com.aptoide.android.aptoidegames.design_system.AptoideGamesSwitch
import com.aptoide.android.aptoidegames.design_system.IndeterminateCircularLoading
import com.aptoide.android.aptoidegames.drawables.backgrounds.myiconpack.getAppViewBonusGiftBackground
import com.aptoide.android.aptoidegames.drawables.icons.getBonusIconLeft
import com.aptoide.android.aptoidegames.drawables.icons.getBookmarkStar
import com.aptoide.android.aptoidegames.drawables.icons.getForward
import com.aptoide.android.aptoidegames.drawables.icons.getLeftArrow
import com.aptoide.android.aptoidegames.drawables.icons.getRatingStar
import com.aptoide.android.aptoidegames.editorial.EditorialsViewCardLarge
import com.aptoide.android.aptoidegames.editorial.buildEditorialRoute
import com.aptoide.android.aptoidegames.editorial.relatedEditorialsCardViewModel
import com.aptoide.android.aptoidegames.editorial.rememberRelatedEditorials
import com.aptoide.android.aptoidegames.error_views.AppUnavailableView
import com.aptoide.android.aptoidegames.error_views.GenericErrorView
import com.aptoide.android.aptoidegames.error_views.NoConnectionView
import com.aptoide.android.aptoidegames.feature_apps.presentation.SmallEmptyView
import com.aptoide.android.aptoidegames.feature_apps.presentation.buildSeeMoreBonusRoute
import com.aptoide.android.aptoidegames.feature_apps.presentation.rememberBonusBundle
import com.aptoide.android.aptoidegames.feature_rtb.presentation.isRTB
import com.aptoide.android.aptoidegames.feature_rtb.presentation.rememberRTBCampaigns
import com.aptoide.android.aptoidegames.installer.autoopen.autoOpenUtmMedium
import com.aptoide.android.aptoidegames.installer.autoopen.rememberAutoOpenAfterInstallAnswer
import com.aptoide.android.aptoidegames.installer.autoopen.rememberAutoOpenAfterInstallController
import com.aptoide.android.aptoidegames.installer.autoopen.rememberAutoOpenAfterInstallExperiment
import com.aptoide.android.aptoidegames.installer.autoopen.rememberAutoOpenAfterInstallPreferences
import com.aptoide.android.aptoidegames.installer.presentation.InstallView
import com.aptoide.android.aptoidegames.installer.presentation.PlayAttributionLabel
import com.aptoide.android.aptoidegames.installer.presentation.rememberIsPlayCatalog
import com.aptoide.android.aptoidegames.mmp.LocalUTMInfo
import com.aptoide.android.aptoidegames.mmp.WithUTM
import com.aptoide.android.aptoidegames.play_and_earn.presentation.app_view.AppRewardsView
import com.aptoide.android.aptoidegames.play_and_earn.presentation.app_view.PaEInstallHintView
import com.aptoide.android.aptoidegames.play_and_earn.presentation.components.PaEInstallView
import com.aptoide.android.aptoidegames.play_and_earn.presentation.components.animations.PaEAnimatedGift
import com.aptoide.android.aptoidegames.play_and_earn.presentation.rememberIsPackageInPaE
import com.aptoide.android.aptoidegames.play_and_earn.presentation.rememberPaEApp
import com.aptoide.android.aptoidegames.play_and_earn.rememberShouldShowPlayAndEarn
import com.aptoide.android.aptoidegames.theme.AGTypography
import com.aptoide.android.aptoidegames.theme.AptoideTheme
import com.aptoide.android.aptoidegames.theme.FixedColors
import com.aptoide.android.aptoidegames.theme.Palette
import com.aptoide.android.aptoidegames.videos.presentation.AppViewYoutubePlayer

private val tabsList = listOf(
  AppViewTab.DETAILS,
  AppViewTab.REWARDS,
  AppViewTab.RELATED,
  AppViewTab.INFO,
)
private const val PACKAGE_UNAME = "package_uname"

private const val PATH = "path"
private const val APP_PATH = "app"

private const val SOURCE = "source"
private const val UTM_CAMPAIGN = "utm_campaign"
private const val UTM_MEDIUM = "utm_medium"
private const val UTM_SOURCE = "utm_source"
private const val UTM_CONTENT = "utm_content"
private const val IS_GAMIFIED = "is_gamified"

// The package of an app opened by its v7 id, for the backend that knows no ids
private const val APP_PACKAGE = "app_package"

private val allAppViewArguments = listOf(
  navArgument(UTM_CAMPAIGN) {
    type = NavType.StringType
    nullable = true
  },
  navArgument(UTM_MEDIUM) {
    type = NavType.StringType
    nullable = true
  },
  navArgument(UTM_SOURCE) {
    type = NavType.StringType
    nullable = true
  },
  navArgument(UTM_CONTENT) {
    type = NavType.StringType
    nullable = true
  },
  navArgument(IS_GAMIFIED) {
    type = NavType.BoolType
    defaultValue = false
  },
  navArgument(APP_PACKAGE) {
    type = NavType.StringType
    nullable = true
  },
)

const val appViewRoute =
  "${APP_PATH}/{$SOURCE}?"

fun appViewScreen(
  // AND-1006: the Play & Earn sheets (why new installs only, a mission's full text).
  showBottomSheet: ((BottomSheetContent?) -> Unit)? = null,
) = ScreenData.withAnalytics(
  route = "$appViewRoute$UTM_MEDIUM={$UTM_MEDIUM}&$UTM_CONTENT={$UTM_CONTENT}&$UTM_SOURCE={$UTM_SOURCE}&$UTM_CAMPAIGN={$UTM_CAMPAIGN}&$IS_GAMIFIED={$IS_GAMIFIED}&$APP_PACKAGE={$APP_PACKAGE}",
  screenAnalyticsName = "AppView",
  arguments = allAppViewArguments,
  deepLinks = listOf(
    navDeepLink { uriPattern = BuildConfig.DEEP_LINK_SCHEMA + appViewRoute },
    navDeepLink {
      uriPattern =
        "$APP_LINK_SCHEMA{$SOURCE}.$APP_LINK_HOST/{$PATH}?$UTM_MEDIUM={$UTM_MEDIUM}&$UTM_CONTENT={$UTM_CONTENT}&$UTM_SOURCE={$UTM_SOURCE}&$UTM_CAMPAIGN={$UTM_CAMPAIGN}"
    },
  ),
) { arguments, navigate, navigateBack ->
  val path = arguments?.getString(PATH)
  val source = when (path) {
    "app" -> "$PACKAGE_UNAME=${arguments.getString(SOURCE)}"
    else -> arguments?.getString(SOURCE)!!
  }
  val isRtb = AnalyticsContext.current.isRTB()
  val utmsMap = mapOfNonNull(
    UTM_CAMPAIGN to arguments.getString(UTM_CAMPAIGN),
    UTM_MEDIUM to arguments.getString(UTM_MEDIUM),
    UTM_CONTENT to arguments.getString(UTM_CONTENT),
    UTM_SOURCE to arguments.getString(UTM_SOURCE),
  )

  val isGamified = arguments.getBoolean(IS_GAMIFIED, false)

  WithUTM(
    source = arguments.getString(UTM_SOURCE),
    campaign = arguments.getString(UTM_CAMPAIGN),
    medium = arguments.getString(UTM_MEDIUM),
    content = arguments.getString(UTM_CONTENT),
    navigate = navigate,
  ) { navigate ->
    val opened = rememberAppViewSource(
      source = source,
      packageName = arguments.getString(APP_PACKAGE),
    )
    if (opened == null) {
      LoadingView()
    } else {
      AppViewScreen(
        source = if (isRtb || isGamified) {
          opened
        } else {
          opened.appendIfRequired(BuildConfig.MARKET_NAME)
        },
        navigate = navigate,
        navigateBack = navigateBack,
        utmsMap = utmsMap,
        isRtb = isRtb,
        isGamified = isGamified,
        showBottomSheet = showBottomSheet,
      )
    }
  }
}

fun buildAppViewRoute(
  appSource: AppSource,
  utmCampaign: String? = "",
  utmMedium: String? = "",
  utmContent: String? = "",
  utmSource: String? = "",
  isGamified: Boolean = false,
  opensByPackage: Boolean = APPVIEW_OPENS_BY_PACKAGE,
): String =
  appViewRouteTo(appSource, utmCampaign, utmMedium, utmContent, utmSource, isGamified)
    // Where apps open by package, one named by its v7 id says its package too: the new
    // services know no ids. Elsewhere the route is the one it always was
    .withParameter(
      APP_PACKAGE,
      appSource.packageName.takeIf { opensByPackage && appSource.hasV7Id() },
    )

// A link kept outside the app, in a notification, names no package beside the id: the
// pattern it is matched against knows no such parameter
fun buildAppViewDeepLinkUri(appSource: AppSource) =
  BuildConfig.DEEP_LINK_SCHEMA + appViewRouteTo(appSource)

private fun appViewRouteTo(
  appSource: AppSource,
  utmCampaign: String? = "",
  utmMedium: String? = "",
  utmContent: String? = "",
  utmSource: String? = "",
  isGamified: Boolean = false
): String =
  // Without the pattern's trailing "?": `withParameter` adds its own, and a "?&name=value" query
  // leaves the first parameter unparsed by Navigation (AND-914: is_gamified read as false).
  appViewRoute.removeSuffix("?").replace("{$SOURCE}", appSource.asSource())
    .withParameter(UTM_CAMPAIGN, utmCampaign)
    .withParameter(UTM_MEDIUM, utmMedium)
    .withParameter(UTM_CONTENT, utmContent)
    .withParameter(UTM_SOURCE, utmSource)
    .withParameter(IS_GAMIFIED, isGamified.toString())

private fun AppSource.hasV7Id() = (appId ?: 0) > 0

@Composable
fun AppViewScreen(
  source: String,
  navigate: (String) -> Unit,
  navigateBack: () -> Unit,
  utmsMap: Map<String, String>,
  isRtb: Boolean = false,
  isGamified: Boolean,
  showBottomSheet: ((BottomSheetContent?) -> Unit)? = null,
) {
  val (baseUiState, reload) = rememberApp(source = source)
  // What was read is kept for as long as the app runs, and an app that was not to be had has
  // no retry: it is asked for again each time its screen is entered, as it may be by now
  LaunchedEffect(Unit) {
    if (baseUiState is AppUiState.Unavailable) reload()
  }
  val analyticsContext = AnalyticsContext.current
  val generalAnalytics = rememberGeneralAnalytics()

  val uiState = when (baseUiState) {
    is AppUiState.Idle -> {
      val app = baseUiState.app
      val rtbCampaigns = if (isRtb) {
        rememberRTBCampaigns(app.packageName)
      } else {
        null
      }
      if (rtbCampaigns != null) {
        AppUiState.Idle(app.copy(campaigns = rtbCampaigns))
      } else {
        baseUiState
      }
    }

    else -> baseUiState
  }

  val relatedEditorialsUiState = (uiState as? AppUiState.Idle)?.app?.packageName?.let {
    rememberRelatedEditorials(packageName = it)
  }

  val showPaE = rememberShouldShowPlayAndEarn()
  val isPackageInPaE = (uiState as? AppUiState.Idle)?.app?.packageName?.let {
    rememberIsPackageInPaE(packageName = it)
  } ?: false

  val tabsList by remember(relatedEditorialsUiState, isPackageInPaE) {
    derivedStateOf {
      tabsList
        .let {
          if (relatedEditorialsUiState.isNullOrEmpty()) {
            it.filter { it != AppViewTab.RELATED }
          } else {
            it
          }
        }
        .let {
          if (showPaE && isPackageInPaE) {
            it
          } else {
            it.filter { it != AppViewTab.REWARDS }
          }
        }
    }
  }

  MainAppViewView(
    uiState = uiState,
    reload = reload,
    noNetworkReload = reload,
    navigate = navigate,
    navigateBack = {
      generalAnalytics.sendBackButtonClick(analyticsContext)
      navigateBack()
    },
    tabsList = tabsList,
    utmsMap = utmsMap,
    isGamified = isGamified,
    showBottomSheet = showBottomSheet,
  )
}

@Composable
fun MainAppViewView(
  uiState: AppUiState,
  reload: () -> Unit,
  noNetworkReload: () -> Unit,
  navigate: (String) -> Unit,
  navigateBack: () -> Unit,
  tabsList: List<AppViewTab>,
  utmsMap: Map<String, String>,
  isGamified: Boolean,
  showBottomSheet: ((BottomSheetContent?) -> Unit)? = null,
) {
  when (uiState) {
    is AppUiState.Idle ->
      AppViewContent(
        app = uiState.app,
        tabsList = tabsList,
        navigate = navigate,
        navigateBack = navigateBack,
        utmsMap = utmsMap,
        isGamified = isGamified,
        showBottomSheet = showBottomSheet,
      )

    is AppUiState.NoConnection -> NoConnectionView(onRetryClick = noNetworkReload)
    is AppUiState.Error -> GenericErrorView(reload)
    is AppUiState.Unavailable -> AppUnavailableView(
      reason = uiState.reason,
      onBackClick = navigateBack,
    )

    is AppUiState.Loading -> LoadingView()
  }
}

@Composable
fun LoadingView() {
  Column(
    modifier = Modifier
      .fillMaxWidth()
      .fillMaxHeight(),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.Center
  ) {
    IndeterminateCircularLoading(color = Palette.Primary)
  }
}

@Composable
fun AppViewContent(
  app: App,
  tabsList: List<AppViewTab>,
  navigate: (String) -> Unit,
  navigateBack: () -> Unit,
  utmsMap: Map<String, String>,
  isGamified: Boolean,
  showBottomSheet: ((BottomSheetContent?) -> Unit)? = null,
) {
  val bonusBundle = rememberBonusBundle()

  var selectedTab by rememberSaveable(key = tabsList.size.toString()) { mutableIntStateOf(0) }
  var showRecommends by rememberSaveable { mutableStateOf(false) }
  var hasAutoSelectedRewards by rememberSaveable { mutableStateOf(false) }
  val autoOpenController = rememberAutoOpenAfterInstallController()
  val autoOpenExperiment = rememberAutoOpenAfterInstallExperiment()
  val autoOpenPreferences = rememberAutoOpenAfterInstallPreferences()
  val autoOpenAnswer = rememberAutoOpenAfterInstallAnswer()
  // A user with no answer keeps the off default; only the cohort tag depends on the answer
  val autoOpenDefault = autoOpenAnswer ?: false
  val autoOpenSavedChoice = remember(autoOpenPreferences) { autoOpenPreferences?.getUserChoice() }
  val autoOpenInitial = autoOpenSavedChoice ?: autoOpenDefault
  var autoOpenAfterInstall by rememberSaveable(autoOpenInitial) {
    mutableStateOf(autoOpenInitial)
  }

  val autoOpenBillingEligible = !isGamified && app.isAppCoins
  val appImageString = stringResource(id = R.string.app_view_image_description_body, app.name)

  val scrollState = rememberScrollState()
  val localDensity = LocalDensity.current

  val showYoutubeVideo = app.videos.isNotEmpty()
    && app.videos[0].let { it.isNotEmpty() && it.isYoutubeURL() }

  LaunchedEffect(tabsList) {
    if (isGamified && !hasAutoSelectedRewards && tabsList.contains(AppViewTab.REWARDS)) {
      selectedTab = tabsList.indexOf(AppViewTab.REWARDS)
      hasAutoSelectedRewards = true
    }
  }

  Box(
    modifier = Modifier.verticalScroll(scrollState)
  ) {
    val featureGraphicContent: @Composable () -> Unit = {
      AptoideFeatureGraphicImage(
        modifier = Modifier
          .clearAndSetSemantics { contentDescription = appImageString }
          .graphicsLayer {
            translationY = scrollState.value * 0.8f
          }
          .height(FEATURE_GRAPHIC_HEIGHT.dp)
          .fillMaxWidth(),
        data = app.featureGraphic,
        contentDescription = null
      )
    }

    if (showYoutubeVideo) {
      val videoId = app.videos[0].extractVideoId()
      val videoHeightPx = with(localDensity) { VIDEO_HEIGHT.dp.toPx() }
      val contentDesc = String.format("Video of %1s", app.name)

      val shouldVideoPause by remember {
        derivedStateOf { scrollState.value > (videoHeightPx * 1.2f) }
      }

      AppViewYoutubePlayer(
        modifier = Modifier
          .semantics { contentDescription = contentDesc }
          .graphicsLayer {
            translationY = scrollState.value * 0.8f
          }
          .height(VIDEO_HEIGHT.dp)
          .fillMaxWidth(),
        videoId = videoId,
        shouldPause = shouldVideoPause,
        contentDesc = contentDesc,
        onErrorContent = featureGraphicContent
      )
    } else {
      featureGraphicContent()
    }
    Image(
      imageVector = getLeftArrow(Palette.Primary, FixedColors.Dark),
      contentDescription = stringResource(id = R.string.button_back_title),
      contentScale = ContentScale.Crop,
      modifier = Modifier
        .clickable(onClick = navigateBack)
        .padding(top = 4.dp, start = 16.dp)
        .size(32.dp)
    )
    Column(
      modifier = Modifier
        .padding(top = if (showYoutubeVideo) VIDEO_HEIGHT.dp else FEATURE_GRAPHIC_HEIGHT.dp)
        .background(Palette.Black)
    ) {
      AppPresentationView(app)

      if (isGamified) {
        val totalPrizes = rememberPaEApp(app.packageName)?.totalPrizes
        // Convert the prize units to their monetary value via the exchange rate.
        val rewardAmount = rememberExchangeRate((totalPrizes ?: 0).toLong())
          ?.takeIf { it.signum() > 0 }
        // AND-1006: as the install button sees it, for the lines under it.
        var paeInstalled by remember(app.packageName) { mutableStateOf<Boolean?>(null) }
        PaEInstallView(
          modifier = Modifier.padding(top = 24.dp, start = 16.dp, end = 16.dp),
          app = app,
          rewardAmount = rewardAmount,
          navigate = navigate,
          showUninstall = true,
          onInstalledChange = { paeInstalled = it },
        )
        // The campaign total, the same amount as the Play button (decision P11).
        PaEInstallHintView(
          modifier = Modifier.padding(top = 12.dp, start = 16.dp, end = 16.dp),
          packageName = app.packageName,
          appName = app.name,
          totalUnits = totalPrizes,
          rewardAmount = rewardAmount,
          buttonInstalled = paeInstalled,
          showBottomSheet = showBottomSheet,
        )
      } else {
        // No answer, no tag: the medium is left as it is, as for apps outside the test
        val autoOpenUTMMedium = autoOpenUtmMedium(
          medium = utmsMap[UTM_MEDIUM]?.takeIf { it.isNotEmpty() }
            ?: LocalUTMInfo.current.utmMedium,
          answer = autoOpenAnswer,
          eligible = autoOpenBillingEligible
        )
        WithUTM(medium = autoOpenUTMMedium, navigate = navigate) { _ ->
          InstallView(
            modifier = Modifier.padding(top = 24.dp, start = 16.dp, end = 16.dp),
            app = app,
            showUninstall = true,
            autoOpenAfterInstall = autoOpenAfterInstall.takeIf { autoOpenBillingEligible },
            onInstallStarted = {
              showRecommends = true
              if (autoOpenBillingEligible) {
                autoOpenExperiment?.sendActivationEvent()
                if (autoOpenAfterInstall) {
                  autoOpenController?.open(app.packageName)
                }
              }
            },
          )
        }
        if (autoOpenBillingEligible) {
          AutoOpenAfterInstallToggle(
            checked = autoOpenAfterInstall,
            onCheckedChange = { checked ->
              autoOpenAfterInstall = checked
              autoOpenPreferences?.setUserChoice(checked)
              if (checked) autoOpenController?.open(app.packageName)
              else autoOpenController?.cancel(app.packageName)
            },
            modifier = Modifier.padding(top = 8.dp, start = 16.dp, end = 16.dp)
          )
        }
      }

      AnimatedVisibility(
        visible = showRecommends,
        enter = expandVertically() + fadeIn(),
      ) {
        PostInstallRecommendsView(
          navigate = navigate,
          modifier = Modifier.padding(top = 16.dp, start = 16.dp, end = 16.dp)
        )
      }

      AppInfoViewPager(
        selectedTab = selectedTab,
        tabsList = tabsList,
        onSelectTab = { selectedTab = it }
      )

      ViewPagerContent(
        app = app,
        selectedTab = tabsList[selectedTab],
        navigate = navigate,
        showBottomSheet = showBottomSheet,
      )
    }
    if (app.isAppCoins) {
      val isVanillaBanner = BuildConfig.FLAVOR_brand == "vanilla"
      Row(
        modifier = Modifier
          .padding(top = 160.dp)
          .align(Alignment.TopStart)
          .clickable {
            val bonusTitle = bonusBundle.first
            val route = buildSeeMoreBonusRoute(title = encode(bonusTitle))

            navigate(route)
          }
      ) {
        if (isGamified) {
          Box(
            modifier = Modifier
              .zIndex(1f)
              .size(40.dp)
              .graphicsLayer {
                this.translationY = 6.dp.toPx()
              },
            contentAlignment = Alignment.Center
          ) {
            Image(
              imageVector = getAppViewBonusGiftBackground(),
              contentDescription = null,
            )
            PaEAnimatedGift(
              modifier = Modifier
                .size(44.dp)
                .offset(x = (-2).dp)
            )
          }
        } else {
          Image(
            imageVector = getBonusIconLeft(
              iconColor = Palette.Primary,
              outlineColor = FixedColors.Dark,
              backgroundColor = Palette.Secondary
            ),
            contentDescription = null,
            modifier = Modifier
              .zIndex(1f)
              .size(40.dp)
              .graphicsLayer {
                this.translationY = 6.dp.toPx()
              }
          )
        }
        if (isVanillaBanner) {
          Text(
            text = stringResource(
              id = R.string.bonus_banner_title,
              "20" //TODO Hardcoded value (should come from backend in the future)
            ),
            style = AGTypography.InputsM,
            color = FixedColors.Dark,
            modifier = Modifier
              .align(Alignment.Bottom)
              .offset(x = (-12).dp)
              .clip(RoundedCornerShape(topEnd = 16.dp, bottomEnd = 16.dp))
              // Same orange as the gift next to it: the P&E gift sits on Palette.Secondary,
              // the plain bonus gift on FixedColors.VanillaOrange (BonusIconBrand).
              .background(if (isGamified) Palette.Secondary else FixedColors.VanillaOrange)
              .padding(start = 20.dp, end = 12.dp, top = 6.dp, bottom = 6.dp)
          )
        } else {
          AptoideOutlinedText(
            text = stringResource(
              id = R.string.bonus_banner_title,
              "20" //TODO Hardcoded value (should come from backend in the future)
            ),
            style = AGTypography.InputsM,
            outlineWidth = 10f,
            outlineColor = Palette.Black,
            textColor = Palette.White,
            modifier = Modifier
              .align(Alignment.Bottom)
              .background(color = Palette.Secondary)
              .padding(horizontal = 8.dp, vertical = 4.dp)
          )
        }
      }
    }
  }
}

@Composable
fun AppInfoViewPager(
  selectedTab: Int,
  tabsList: List<AppViewTab>,
  onSelectTab: (Int) -> Unit,
) {
  AppViewTabRow(
    modifier = Modifier
      .padding(top = 24.dp, bottom = 4.dp)
      .height(40.dp),
    tabsList = tabsList,
    selectedTabIndex = selectedTab,
    onSelectTab = onSelectTab
  )
}

@Composable
fun ViewPagerContent(
  app: App,
  selectedTab: AppViewTab,
  navigate: (String) -> Unit,
  showBottomSheet: ((BottomSheetContent?) -> Unit)? = null,
) {
  when (selectedTab) {
    AppViewTab.DETAILS -> DetailsView(app = app, navigate = navigate)

    AppViewTab.REWARDS -> AppRewardsView(
      packageName = app.packageName,
      appName = app.name,
      navigate = navigate,
      showBottomSheet = showBottomSheet,
    )

    AppViewTab.RELATED -> RelatedContentView(
      packageName = app.packageName,
      navigate = navigate
    )

    AppViewTab.INFO -> AppInfoSection(
      app = app,
      navigate = navigate
    )
  }
}

@Composable
fun DetailsView(
  app: App,
  navigate: (String) -> Unit = {},
) {
  // Native ad slots: the top one right after the screenshots, before the release notes and the
  // description can push it off screen, and a bottom one that only loads for long descriptions
  // (appview_native_bottom_min_content_length), so a short page never shows two ads back to
  // back. Both take no space until an ad is actually loaded. The install action stays above
  // the tabs, untouched.
  val topNativeAd = rememberAppDetailNativeAd()
  val bottomNativeAd = rememberAppDetailBottomNativeAd()
  // On a competitor's page the top slot may show a promoted game instead: the ad is then not
  // composed, so it is never requested
  val competitive = rememberCompetitiveAd(CompetitiveTrigger.Page(app.packageName))
  // Null where this build has no reviews, or its config has them off: the tab is then what
  // it was before there were any
  val (reviews, loadMoreReviews) = rememberReviews(app.packageName)
  val (ownReview, deleteOwnReview) = rememberOwnReview(app.packageName)

  Column(
    modifier = Modifier.padding(top = 16.dp)
  ) {
    app.screenshots?.let { ScreenshotsList(it) }

    CompetitiveAdSlot(
      competitive = competitive,
      surface = "app_view",
      navigate = navigate,
      card = { ad, actions, seen ->
        CompetitiveAppViewCard(
          ad = ad,
          actions = actions,
          modifier = Modifier
            .padding(top = 24.dp, start = 16.dp, end = 16.dp)
            .then(seen),
        )
      },
      ordinary = {
        NativeAdSlot(
          viewModel = topNativeAd,
          modifier = Modifier.padding(top = 16.dp),
        )
      },
    )

    app.news?.let {
      WhatsNew(app = app)
    }

    if (reviews == null) {
      app.description?.let {
        Text(
          text = it,
          modifier = Modifier.padding(top = 16.dp, bottom = 32.dp, start = 16.dp, end = 16.dp),
          style = AGTypography.ArticleText,
          color = Palette.White
        )

        NativeAdSlot(
          viewModel = bottomNativeAd,
          contentLength = it.length,
        )
      }
    } else {
      app.description?.let {
        AboutSection(
          description = it,
          modifier = Modifier.padding(top = 16.dp),
        )
      }
      RatingsAndReviewsSection(
        rating = app.rating,
        reviews = reviews,
        onRetry = loadMoreReviews,
        onSeeAll = { navigate(buildAppReviewsRoute(app.packageName)) },
        own = ownReview,
        // A review is signed with the Aptoide account, so that is the sign-in it leads to
        onSignIn = { navigate(accountEmailSignInRoute) },
        onWrite = { navigate(buildReviewFormRoute(app.packageName)) },
        onDelete = deleteOwnReview,
        modifier = Modifier.padding(top = 32.dp, bottom = 32.dp),
      )
      // After the reviews, which stand between it and the ad at the top
      app.description?.let {
        NativeAdSlot(
          viewModel = bottomNativeAd,
          contentLength = it.length,
        )
      }
    }
    if (APPVIEW_SHOWS_RELATED_APPS) {
      RelatedAppsRow(app = app, navigate = navigate)
    }
  }
}

@Composable
fun LatestBox() {
  Box(
    modifier = Modifier
      .defaultMinSize(minHeight = 24.dp, minWidth = 68.dp)
      .background(Palette.GreyLight),
  ) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      Icon(
        modifier = Modifier
          .padding(start = 3.dp, end = 4.dp, top = 4.dp, bottom = 4.dp)
          .size(16.dp),
        imageVector = getBookmarkStar(Palette.Black),
        contentDescription = "bookmark star",
        tint = Color.Unspecified
      )
      Text(
        modifier = Modifier
          .padding(end = 8.dp),
        text = stringResource(id = R.string.latest_title),
        color = Palette.Black,
        style = AGTypography.InputsS,
        textAlign = TextAlign.Center,
      )
    }

  }
}

@Composable
fun WhatsNew(app: App) {
  Box(
    modifier = Modifier
      .fillMaxWidth()
      .padding(start = 16.dp, end = 16.dp, top = 24.dp, bottom = 16.dp)
      .background(Palette.GreyDark)
  ) {
    Column(
      horizontalAlignment = Alignment.CenterHorizontally
    ) {
      LatestBox()
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(start = 16.dp, end = 16.dp, top = 18.dp)
      ) {
        if (app.showsVersion) {
          Text(
            modifier = Modifier
              .padding(end = 8.dp)
              .alignByBaseline(),
            text = app.versionName,
            color = Palette.Primary,
            style = AGTypography.InputsL,
          )
        }
        if (app.showsSize) {
          Text(
            modifier = Modifier
              .alignByBaseline(),
            text = TextFormatter.formatBytes(app.appSize),
            color = Palette.GreyLight,
            style = AGTypography.InputsM
          )
        }
        Spacer(modifier = Modifier.weight(1f))
        app.updateDate?.takeIf { app.showsUpdateDate }?.let {
          Text(
            modifier = Modifier
              .align(Alignment.CenterVertically),
            text = it.parseDate()?.toFormattedString(pattern = "dd.MM.yyyy") ?: "",
            color = Palette.GreyLight,
            style = AGTypography.SmallGames,
          )
        }
      }
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .padding(
            start = 16.dp,
            end = 16.dp,
            top = 12.dp,
            bottom = 16.dp,
          )
      ) {
        Text(
          text = stringResource(id = R.string.whats_new_title),
          color = Palette.White,
          style = AGTypography.InputsM,
        )
        Text(
          text = app.news!!,
          color = Palette.White,
          style = AGTypography.SmallGames,
        )
      }
    }
  }
}

@Composable
fun ScreenshotsList(screenshots: List<Screenshot>) {
  val density = LocalDensity.current.density
  val densityDpi = LocalConfiguration.current.densityDpi

  LazyRow(
    modifier = Modifier
      .fillMaxWidth()
      .semantics {
        collectionInfo = CollectionInfo(1, screenshots.size)
      },
    horizontalArrangement = Arrangement.spacedBy(16.dp),
    contentPadding = PaddingValues(horizontal = 16.dp)
  ) {
    val isVanilla = BuildConfig.FLAVOR_brand == "vanilla"
    itemsIndexed(screenshots) { index, screenshot ->
      val stringResource = stringResource(id = R.string.app_view_screenshot_number, index + 1)
      val baseModifier = Modifier
        .clearAndSetSemantics {
          contentDescription = stringResource
        }
        .height(152.dp)
        .aspectRatio(screenshot.width.toFloat() / screenshot.height.toFloat())
      AptoideAsyncImageWithFullscreen(
        modifier = if (isVanilla) baseModifier.clip(RoundedCornerShape(16.dp)) else baseModifier,
        data = screenshot.url.toImageUrlByDensity(
          density = density,
          densityDpi = densityDpi,
          isPortrait = screenshot.height > screenshot.width
        ),
        contentDescription = null,
        selectedIndex = index,
        images = screenshots.map { it.url },
        contentScale = ContentScale.Fit,
      )
    }
  }
}

fun String.toImageUrlByDensity(density: Float, densityDpi: Int, isPortrait: Boolean): String {
  if (this.contains("_screen")) {
    val densityMultiplier = getDensityMultiplier(density)
    val dpi = getDensityDpi(densityDpi)
    val defaultSize = if (isPortrait) 96 else 256
    val splitUrl = this.split("_screen")
    return splitUrl[0] + "_screen_" + (defaultSize * densityMultiplier.toInt()).toString() + "x" + dpi + splitUrl[1]
  } else {
    return this
  }
}

private fun getDensityMultiplier(density: Float): Float {
  return if (density <= 0.75f) {
    0.75f
  } else if (density <= 1f) {
    1f
  } else if (density <= 1.333f) {
    1.3312500f
  } else if (density <= 1.5f) {
    1.5f
  } else if (density <= 2f) {
    2f
  } else if (density <= 3f) {
    3f
  } else {
    4f
  }
}

private fun getDensityDpi(densityDpi: Int): Int {
  return if (densityDpi <= 120) {
    120
  } else if (densityDpi <= 160) {
    160
  } else if (densityDpi <= 213) {
    213
  } else if (densityDpi <= 240) {
    240
  } else if (densityDpi <= 320) {
    320
  } else if (densityDpi <= 480) {
    480
  } else {
    640
  }
}

@Composable
fun AppInfoSection(
  app: App,
  navigate: (String) -> Unit,
) {
  val context = LocalContext.current
  Column(
    modifier = Modifier.padding(top = 12.dp, bottom = 48.dp, start = 16.dp, end = 16.dp),
  ) {
    if (app.showsVersion) {
      AppInfoRow(
        infoCategory = stringResource(R.string.appview_info_version_name_title),
        infoContent = app.versionName
      )
    }
    AppInfoRow(
      infoCategory = stringResource(R.string.appview_info_package_name_title),
      infoContent = app.packageName
    )
    if (app.showsReleaseDate) {
      AppInfoRow(
        infoCategory = stringResource(R.string.appview_info_release_title),
        infoContent = app.releaseDate
          ?.parseDate()
          ?.toFormattedString(pattern = "d MMM yyyy") ?: ""
      )
    }
    if (app.showsUpdateDate) {
      AppInfoRow(
        infoCategory = stringResource(R.string.appview_info_update_title),
        infoContent = app.updateDate
          ?.parseDate(pattern = "yyyy-MM-dd")
          ?.toFormattedString(pattern = "d MMM yyyy") ?: ""
      )
    }
    if (app.showsSize) {
      AppInfoRow(
        infoCategory = stringResource(R.string.appview_info_download_size_title),
        infoContent = TextFormatter.formatBytes(app.appSize)
      )
    }
    app.website?.let {
      AppInfoRowWithAction(
        infoCategory = stringResource(R.string.appview_info_website_title),
        onClick = { context.openUrlInBrowser(it) }
      )
    }
    app.email?.let {
      val subject = stringResource(R.string.app_info_send_email_subject)
      AppInfoRowWithAction(
        infoCategory = stringResource(R.string.appview_info_email_title),
        onClick = { context.sendMail(it, subject) }
      )
    }
    app.privacyPolicy?.let {
      AppInfoRowWithAction(
        infoCategory = stringResource(R.string.overflow_menu_privacy_policy),
        onClick = { context.openUrlInBrowser(it) }
      )
    }
    app.permissions?.let {
      AppInfoRowWithAction(
        infoCategory = stringResource(R.string.appview_info_permissions_title),
        onClick = {
          navigate(buildAppPermissionsRoute(app))
        }
      )
    }
  }
}

@Composable
fun AppInfoRow(
  infoCategory: String,
  infoContent: String,
) {
  Row(
    modifier = Modifier
      .padding(vertical = 12.dp)
      .fillMaxWidth()
      .clearAndSetSemantics {
        contentDescription = "$infoCategory $infoContent"
      },
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically
  ) {
    Text(
      text = infoCategory,
      modifier = Modifier.padding(end = 16.dp),
      style = AGTypography.InputsM,
      overflow = TextOverflow.Ellipsis,
      color = Palette.White
    )
    Text(
      text = infoContent,
      style = AGTypography.DescriptionGames,
      overflow = TextOverflow.Ellipsis,
      color = Palette.GreyLight
    )
  }
}

@Composable
fun AppInfoRowWithAction(
  infoCategory: String,
  onClick: () -> Unit,
) {
  Row(
    modifier = Modifier
      .clickable { onClick() }
      .padding(vertical = 12.dp)
      .fillMaxWidth()
      .clearAndSetSemantics {
        contentDescription = infoCategory
      },
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically
  ) {
    Text(
      text = infoCategory,
      style = AGTypography.InputsM,
      color = Palette.White
    )
    Image(
      modifier = Modifier.size(32.dp),
      imageVector = getForward(Palette.Primary),
      contentDescription = null,
    )
  }
}

@Composable
fun RelatedContentView(
  packageName: String,
  navigate: (String) -> Unit,
) {
  val editorialsCardViewModel = relatedEditorialsCardViewModel(packageName = packageName)
  val uiState by editorialsCardViewModel.uiState.collectAsState()

  ShowRelatedContentView(
    state = uiState,
    navigate = navigate,
  )
}

@Composable
private fun ShowRelatedContentView(
  state: List<ArticleMeta>?,
  navigate: (String) -> Unit,
) {
  if (state == null) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(vertical = 44.dp),
      horizontalAlignment = Alignment.CenterHorizontally
    ) {
      IndeterminateCircularLoading(color = Palette.Primary)
    }
  } else if (state.isEmpty()) {
    SmallEmptyView(
      padding = PaddingValues(vertical = 64.dp, horizontal = 48.dp),
      title = stringResource(id = R.string.error_no_content_body)
    )
  } else {
    Column(
      modifier = Modifier.padding(all = 16.dp),
      verticalArrangement = Arrangement.spacedBy(24.dp)
    ) {
      state.forEach { articleMeta ->
        EditorialsViewCardLarge(
          articleMeta = articleMeta,
          onClick = {
            navigate(
              buildEditorialRoute(articleMeta)
            )
          }
        )
      }
    }
    if (state.isNotEmpty()) {
      Spacer(modifier = Modifier.height(16.dp))
    }
  }
}

@Composable
fun AppPresentationView(app: App) {
  Row(
    modifier = Modifier
      .padding(start = 16.dp, top = 16.dp)
      .fillMaxWidth()
      .wrapContentHeight(),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    val appIconString = stringResource(id = R.string.app_view_icon_description_body, app.name)
    AppIconImage(
      modifier = Modifier
        .clearAndSetSemantics { contentDescription = appIconString }
        .padding(end = 16.dp)
        .size(88.dp),
      data = app.icon,
      contentDescription = null,
    )
    Column(
      modifier = Modifier
        .padding(end = 16.dp)
        .weight(1f),
      horizontalAlignment = Alignment.Start,
    ) {
      Text(
        text = app.name,
        maxLines = 2,
        style = AGTypography.TitleGames,
        fontWeight = FontWeight.Bold,
        overflow = TextOverflow.Ellipsis,
      )
      app.developerName?.let {
        Text(
          text = it,
          maxLines = 1,
          style = AGTypography.SmallGames,
          overflow = TextOverflow.Ellipsis,
        )
      }
      if (rememberIsPlayCatalog(app = app, prefetch = true)) {
        // Same font and style as the surrounding text, per the Play brand guidelines
        PlayAttributionLabel(style = AGTypography.SmallGames)
      }
      if (app.showsRating || app.showsDownloads) {
        AppRatingAndDownloads(
          rating = app.pRating,
          downloads = app.pDownloads.takeIf { app.showsDownloads },
          showRating = app.showsRating,
        )
      }
    }
  }
}

@Composable
fun AppRatingAndDownloads(
  modifier: Modifier = Modifier,
  rating: Rating,
  downloads: Int? = null,
  showRating: Boolean = true,
) {
  Row(
    modifier = modifier
      .wrapContentHeight(
        unbounded = true,
        align = Alignment.Top
      ),
    verticalAlignment = Alignment.CenterVertically
  ) {
    if (showRating) {
      Icon(
        imageVector = getRatingStar(Palette.Black),
        contentDescription = null,
        modifier = Modifier
          .padding(end = 2.dp)
          .size(12.dp),
      )
      Text(
        modifier = modifier
          .padding(end = 8.dp),
        text = if (rating.avgRating == 0.0) {
          "--"
        } else {
          TextFormatter.formatDecimal(rating.avgRating)
        },
        maxLines = 1,
        style = AGTypography.InputsXS,
        overflow = TextOverflow.Ellipsis,
      )
    }
    downloads?.let {
      Text(
        text = stringResource(R.string.downloads_number_title, it.formatDownloads()),
        maxLines = 1,
        style = AGTypography.InputsXS,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

private object AppViewHeaderConstants {
  const val VIDEO_HEIGHT = 200
  const val FEATURE_GRAPHIC_HEIGHT = 200
}

@Composable
private fun AutoOpenAfterInstallToggle(
  checked: Boolean,
  onCheckedChange: (Boolean) -> Unit,
  modifier: Modifier = Modifier,
) {
  Row(
    modifier = modifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
      text = stringResource(R.string.appview_auto_open_when_ready),
      style = AGTypography.InputsS,
      color = Palette.White,
      modifier = Modifier.weight(1f),
    )
    AptoideGamesSwitch(
      checked = checked,
      onCheckedChanged = onCheckedChange,
    )
  }
}

@PreviewDark
@Composable
fun AppViewScreenPreview() {
  AptoideTheme {
    AppViewContent(
      app = randomApp,
      tabsList = listOf(
        AppViewTab.DETAILS,
        AppViewTab.RELATED,
        AppViewTab.INFO,
      ),
      navigateBack = {},
      navigate = {},
      utmsMap = emptyMap(),
      isGamified = false
    )
  }
}

@PreviewDark
@Composable
fun DetailsViewPreview() {
  AptoideTheme {
    DetailsView(app = randomApp)
  }
}

@PreviewDark
@Composable
fun WhatsNewViewPreview() {
  AptoideTheme {
    WhatsNew(app = randomApp)
  }
}

@PreviewDark
@Composable
fun AppInfoSectionPreview() {
  AptoideTheme {
    AppInfoSection(
      app = randomApp,
      navigate = {}
    )
  }
}
