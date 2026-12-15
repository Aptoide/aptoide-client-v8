package com.aptoide.android.aptoidegames

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.lifecycleScope
import androidx.navigation.NavHostController
import androidx.navigation.compose.rememberNavController
import cm.aptoide.pt.install_manager.InstallManager
import com.aptoide.android.aptoidegames.analytics.BIAnalytics
import com.aptoide.android.aptoidegames.analytics.GeneralAnalytics
import com.aptoide.android.aptoidegames.analytics.presentation.withPrevScreen
import com.aptoide.android.aptoidegames.feature_companion_apps_notification.CompanionAppsNotificationBuilder
import com.aptoide.android.aptoidegames.feature_editors_choice_recommendation.EditorsChoiceAppsRecommendationNotificationBuilder
import com.aptoide.android.aptoidegames.firebase.FirebaseConstants
import com.aptoide.android.aptoidegames.gamegenie.presentation.GameGenieOverlayService
import com.aptoide.android.aptoidegames.gamegenie.presentation.buildGameGenieRoute
import com.aptoide.android.aptoidegames.gamesfeed.presentation.GamesFeedManager
import com.aptoide.android.aptoidegames.home.MainView
import com.aptoide.android.aptoidegames.home.navigateTo
import com.aptoide.android.aptoidegames.installer.analytics.InstallAnalytics
import com.aptoide.android.aptoidegames.installer.analytics.getNetworkType
import com.aptoide.android.aptoidegames.installer.notifications.InstallerNotificationsBuilder
import com.aptoide.android.aptoidegames.launch.AppLaunchPreferencesManager
import com.aptoide.android.aptoidegames.network.repository.NetworkPreferencesRepository
import com.aptoide.android.aptoidegames.notifications.analytics.FirebaseNotificationAnalytics
import com.aptoide.android.aptoidegames.notifications.analytics.NotificationsAnalytics
import com.aptoide.android.aptoidegames.notifications.toFirebaseNotificationAnalyticsInfo
import com.aptoide.android.aptoidegames.play_and_earn.PaEClientConfigManager
import com.aptoide.android.aptoidegames.play_and_earn.presentation.service.PaEForegroundService
import com.aptoide.android.aptoidegames.promo_codes.PromoCode
import com.aptoide.android.aptoidegames.promo_codes.PromoCodeRepository
import com.aptoide.android.aptoidegames.settings.settingsRoute
import com.aptoide.android.aptoidegames.updates.domain.UpdatesNotificationAnalyticsManager
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import timber.log.Timber
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : AppCompatActivity() {

  @Inject
  lateinit var generalAnalytics: GeneralAnalytics

  @Inject
  lateinit var installAnalytics: InstallAnalytics

  @Inject
  lateinit var notificationsAnalytics: NotificationsAnalytics

  @Inject
  lateinit var biAnalytics: BIAnalytics

  @Inject
  lateinit var appLaunchPreferencesManager: AppLaunchPreferencesManager

  @Inject
  lateinit var installManager: InstallManager

  @Inject
  lateinit var networkPreferencesRepository: NetworkPreferencesRepository

  @Inject
  lateinit var promoCodeRepository: PromoCodeRepository

  @Inject
  lateinit var firebaseNotificationAnalytics: FirebaseNotificationAnalytics

  @Inject
  lateinit var updatesNotificationAnalyticsManager: UpdatesNotificationAnalyticsManager

  @Inject
  lateinit var paEClientConfigManager: PaEClientConfigManager

  private var navController: NavHostController? = null

  private val coroutinesScope: CoroutineScope = CoroutineScope(Job() + Dispatchers.IO)

  private var notificationsPermissionLauncher: ActivityResultLauncher<String>? = null

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    intent.addSourceContext()

    notificationsPermissionLauncher =
      registerForActivityResult(ActivityResultContracts.RequestPermission()) { isGranted: Boolean ->
        coroutinesScope.launch {
          if (isGranted) {
            notificationsAnalytics.sendNotificationOptIn()
            notificationsAnalytics.sendExperimentNotificationsAllowed()
            updatesNotificationAnalyticsManager.loadUserProperty()
          } else {
            notificationsAnalytics.sendNotificationOptOut()
          }
        }
      }

    handleStartup()
    setContent {
      val navController = rememberNavController()
        .also { this.navController = it }

      MainView(navController)

      LaunchedEffect(key1 = navController) {
        handleNotificationIntent(intent = intent)
      }
    }
  }

  private fun handleStartup() {
    lifecycleScope.launch {
      val isFirstLaunch = appLaunchPreferencesManager.isFirstLaunch()
      sendAGStartAnalytics(isFirstLaunch)

      if (isFirstLaunch) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
          runCatching {
            notificationsPermissionLauncher?.launch(Manifest.permission.POST_NOTIFICATIONS)
          }
        } else {
          notificationsAnalytics.sendExperimentNotificationsAllowed()
          updatesNotificationAnalyticsManager.loadUserProperty()
        }
        appLaunchPreferencesManager.setIsNotFirstLaunch()
      }
    }

    coroutinesScope.launch {
      paEClientConfigManager.fetchAndSaveClientConfig()
    }
  }

  private fun sendAGStartAnalytics(isFirstLaunch: Boolean) {
    generalAnalytics.sendOpenAppEvent(
      appOpenSource = intent.appOpenSource,
      isFirstLaunch = isFirstLaunch,
      networkType = getNetworkType()
    )
    if (isFirstLaunch) {
      biAnalytics.sendFirstLaunchEvent()
    } else {
      generalAnalytics.sendEngagedUserEvent()
    }
  }

  private fun handleNotificationIntent(intent: Intent?) {
    intent.takeIf { it.isAhab }?.brandDeepLink.takeIf { it?.scheme == "promocode" }?.run {
      promoCodeRepository.setPromoCode(
        PromoCode(
          packageName = host!!,
          code = path!!,
          value = getQueryParameter("value")?.toIntOrNull()?.takeIf { it in 1..100 }
        )
      )
    }

    intent.externalUrl?.takeIf { it.scheme in listOf("http", "https") }
      ?.let { uri ->
        if (uri.toString().isNotEmpty()) {
          if (intent.shouldOpenWebView) {
            UrlActivity.open(this, uri.toString())
          } else {
            val intent = Intent(Intent.ACTION_VIEW, uri)
            startActivity(intent)
          }
        }
      }

    CoroutineScope(Dispatchers.IO).launch {
      intent?.getStringExtra(InstallerNotificationsBuilder.ALLOW_METERED_DOWNLOAD_FOR_PACKAGE)
        ?.let(installManager::getApp)
        ?.task
        ?.also {
          installAnalytics.sendDownloadNowClicked(
            packageName = it.packageName,
            appSize = it.installPackageInfo.filesSize,
            promptType = "notification",
            downloadOnlyOverWifi = networkPreferencesRepository
              .shouldDownloadOnlyOverWifi()
              .first()
          )
        }
        ?.allowDownloadOnMetered()
    }
    intent.brandDeepLink?.takeIf { isBrandDeepLinkScheme(it.scheme) }?.let {
      fromOutside { navController?.navigate(it) }
    }

    intent?.getStringExtra(
      com.aptoide.android.aptoidegames.gamesfeed.GamesFeedNotificationBuilder.GAMESFEED_ROUTE_KEY
    )?.let(::openLaunchRoute)

    intent.consumeNotificationRoute()?.let(::openLaunchRoute)

    // Handle gamesfeed notifications auto-displayed by Firebase when app is in background.
    // When the app is backgrounded, onMessageReceived is NOT called for notification messages,
    // so our custom PendingIntent is never built. Firebase puts FCM data fields as intent extras.
    if (intent?.getStringExtra("from")
        ?.startsWith("/topics/${GamesFeedManager.TOPIC_PREFIX}") == true
    ) {
      val packageName = intent.getStringExtra("package_name")
      val route = if (packageName != null) {
        "gamesFeed?package_name=${Uri.encode(packageName)}"
      } else {
        "gamesFeed"
      }
      fromOutside { navController?.navigateTo(route) }
    }

    if (intent?.getBooleanExtra(PaEForegroundService.NAVIGATE_TO_SETTINGS, false) == true) {
      navController?.navigate(settingsRoute)
    }

    intent.takeIf { it.isAGNotification }?.let {
      val notificationTag = it.notificationTag
      val notificationPackage = it.notificationPackage

      notificationsAnalytics.sendExperimentNotificationClick(notificationTag!!, notificationPackage)
      notificationsAnalytics.sendNotificationClicked(notificationTag!!, notificationPackage)

      if (notificationTag == CompanionAppsNotificationBuilder.COMPANION_APPS_NOTIFICATION_TAG) {
        notificationsAnalytics.sendRobloxNotificationClick()
      } else if (notificationTag == EditorsChoiceAppsRecommendationNotificationBuilder.EDITORS_CHOICE_RECOMMENDATION_NOTIFICATION_TAG) {
        notificationsAnalytics.sendEditorsChoiceNotificationClick()
      }

    }

    handleFirebaseNotificationAnalytics(intent)
    handleGameGenieOverlayIntent(intent)
  }

  private fun openLaunchRoute(route: String) {
    if (isLaunchRoute(route)) {
      fromOutside { navController?.navigateTo(route) }
    } else {
      Timber.w("A launch route to a screen that launches do not open was not followed")
    }
  }

  /**
   * What comes with the intent that started the app is not ours: where it leads to no screen
   * of the app, it is passed over and the app stays where it was.
   */
  private inline fun fromOutside(navigate: () -> Unit) {
    try {
      navigate()
    } catch (e: IllegalArgumentException) {
      Timber.w(e, "A launch route or link that leads to no screen was not followed")
    }
  }

  private fun handleFirebaseNotificationAnalytics(intent: Intent?) {
    val messageId = intent?.extras?.getString(FirebaseConstants.FIREBASE_MESSAGE_ID)
    val notificationAnalyticsBundle =
      intent?.extras?.getBundle(FirebaseConstants.FIREBASE_ANALYTICS_DATA)

    if (messageId != null && notificationAnalyticsBundle != null) {
      notificationAnalyticsBundle.putString(FirebaseConstants.FIREBASE_MESSAGE_ID, messageId)

      notificationAnalyticsBundle.toFirebaseNotificationAnalyticsInfo()?.let {
        firebaseNotificationAnalytics.sendNotificationOpened(it)
      }
    }
  }

  private fun handleGameGenieOverlayIntent(intent: Intent?) {
    val companionPackage = intent?.getStringExtra(GameGenieOverlayService.EXTRA_COMPANION_PACKAGE)
    if (!companionPackage.isNullOrBlank()) {
      intent.removeExtra(GameGenieOverlayService.EXTRA_COMPANION_PACKAGE)
      navController?.navigate(buildGameGenieRoute(companionPackage)) {
        launchSingleTop = true
      }
    }
  }

  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    intent.addSourceContext()
    navController?.handleDeepLink(intent)
    handleNotificationIntent(intent)
  }

  private fun Intent.addSourceContext() {
    val currentData = data ?: return

    val scheme = currentData.scheme
    data = when {
      isBrandDeepLinkScheme(scheme) -> currentData.withPrevScreen("deeplink")

      scheme == "http" || scheme == "https" -> currentData.withPrevScreen("app_link")

      // Play-style store intents other apps fire; direct builds join the store chooser for them.
      // A market URI the client cannot map stays as it is: no route matches and home opens.
      scheme == "market" -> marketUriToDeepLink(currentData.toString())
        ?.let(Uri::parse)
        ?.withPrevScreen("market_link")
        ?: currentData

      else -> currentData
    }
  }
}
