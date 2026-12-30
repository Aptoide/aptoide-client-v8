package com.aptoide.android.aptoidegames

import android.app.Application
import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStore
import androidx.hilt.work.HiltWorkerFactory
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import androidx.lifecycle.viewModelScope
import androidx.work.Configuration
import androidx.work.Configuration.Provider
import cm.aptoide.pt.campaigns.data.PaEMissionsFetches
import cm.aptoide.pt.feature_campaigns.AptoideMMPCampaign
import cm.aptoide.pt.feature_campaigns.MMPLinkerCampaign
import cm.aptoide.pt.feature_categories.analytics.AptoideAnalyticsInfoProvider
import cm.aptoide.pt.feature_flags.domain.FeatureFlags
import cm.aptoide.pt.feature_updates.domain.Updates
import cm.aptoide.pt.install_manager.InstallManager
import cm.aptoide.pt.installer.obb.isObbMoverProcess
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.decode.SvgDecoder
import coil.disk.DiskCache
import coil.memory.MemoryCache
import coil.util.DebugLogger
import com.aptoide.android.aptoidegames.ads.APP_OPEN_ADS_ENABLED
import com.aptoide.android.aptoidegames.ads.COMPETITIVE_ADS_AVAILABLE
import com.aptoide.android.aptoidegames.ads.competitive.data.CompetitiveAdsRepository
import com.aptoide.android.aptoidegames.analytics.BIAnalytics
import com.aptoide.android.aptoidegames.analytics.GenericAnalytics
import com.aptoide.android.aptoidegames.app_open_ads.AppOpenAdInitializer
import com.aptoide.android.aptoidegames.attribution.domain.AttributionManager
import com.aptoide.android.aptoidegames.device_info.DeviceSecurityChecker
import com.aptoide.android.aptoidegames.device_info.analytics.DeviceInfoAnalytics
import com.aptoide.android.aptoidegames.device_info.checks.DeviceCheckGroup
import com.aptoide.android.aptoidegames.experiments.ExperimentAssignments
import com.aptoide.android.aptoidegames.feature_companion_apps_notification.CompanionAppsManager
import com.aptoide.android.aptoidegames.feature_editors_choice_recommendation.EditorsChoiceRecommendationManager
import com.aptoide.android.aptoidegames.feature_rtb.InstalledPackagesSyncManager
import com.aptoide.android.aptoidegames.gamegenie.presentation.CompanionGamesCachePreloader
import com.aptoide.android.aptoidegames.home.repository.ThemePreferencesManager
import com.aptoide.android.aptoidegames.installer.analytics.ScheduledDownloadsListenerImpl
import com.aptoide.android.aptoidegames.installer.notifications.InstallerNotificationsManager
import com.aptoide.android.aptoidegames.launch.AppLaunchPreferencesManager
import com.aptoide.android.aptoidegames.network.AptoideGetHeaders
import com.aptoide.android.aptoidegames.play_and_earn.domain.installs.PaEInstallTracker
import com.aptoide.android.aptoidegames.play_and_earn.presentation.analytics.PaEMissionFunnel
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.crashlytics.crashlytics
import dagger.Lazy
import dagger.hilt.EntryPoint
import dagger.hilt.EntryPoints
import dagger.hilt.InstallIn
import dagger.hilt.android.HiltAndroidApp
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import okhttp3.Dispatcher
import okhttp3.OkHttpClient
import timber.log.Timber
import javax.inject.Inject

val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "permissions")
val Context.userFeatureFlagsDataStore: DataStore<Preferences> by preferencesDataStore(
  name = "userFeatureFlags"
)
val Context.themeDataStore: DataStore<Preferences> by preferencesDataStore(
  name = "themePreferences"
)
val Context.networkPreferencesDataStore: DataStore<Preferences> by preferencesDataStore(
  name = "networkPreferences"
)
val Context.appLaunchDataStore: DataStore<Preferences> by preferencesDataStore(name = "appLaunch")
val Context.idsDataStore: DataStore<Preferences> by preferencesDataStore(name = "ids")
val Context.subscribedAppsDataStore: DataStore<Preferences> by preferencesDataStore(name = "subscribedApps")
val Context.gamesFeedVisibilityDataStore: DataStore<Preferences> by preferencesDataStore(name = "gamesFeedVisibility")

@HiltAndroidApp
class AptoideApplication : Application(), ImageLoaderFactory, Provider {

  @EntryPoint
  @InstallIn(SingletonComponent::class)
  interface HiltWorkerFactoryEntryPoint {
    fun workerFactory(): HiltWorkerFactory
  }

  @Inject
  lateinit var featureFlags: FeatureFlags

  @Inject
  lateinit var appOpenAdInitializer: AppOpenAdInitializer

  @Inject
  lateinit var installManager: InstallManager

  @Inject
  lateinit var installerNotificationsManager: InstallerNotificationsManager

  @Inject
  lateinit var scheduledDownloadsListenerImpl: ScheduledDownloadsListenerImpl

  @Inject
  lateinit var genericAnalytics: GenericAnalytics

  @Inject
  lateinit var themePreferencesManager: ThemePreferencesManager

  @Inject
  lateinit var agGetUserAgent: AptoideGetHeaders

  @Inject
  lateinit var analyticsInfoProvider: AptoideAnalyticsInfoProvider

  @Inject
  lateinit var appLaunchPreferencesManager: AppLaunchPreferencesManager

  @Inject
  lateinit var biAnalytics: BIAnalytics

  @Inject
  lateinit var updates: Updates

  @Inject
  lateinit var companionAppsManager: CompanionAppsManager

  @Inject
  lateinit var companionGamesCachePreloader: CompanionGamesCachePreloader

  @Inject
  lateinit var editorsChoiceRecommendationManager: EditorsChoiceRecommendationManager

  @Inject
  lateinit var installedPackagesSyncManager: InstalledPackagesSyncManager

  @Inject
  lateinit var deviceSecurityChecker: DeviceSecurityChecker

  @Inject
  lateinit var deviceInfoAnalytics: DeviceInfoAnalytics

  // Built with the app, so that a local build told an arm that does not exist stops here,
  // and decided while it starts
  @Inject
  internal lateinit var experimentAssignments: ExperimentAssignments

  @Inject
  lateinit var attributionManager: AttributionManager

  // Lazy: built on the IO thread below, not on the main thread in onCreate.
  @Inject
  lateinit var paeInstallTracker: Lazy<PaEInstallTracker>

  // AND-1023: the mission funnel reads every missions answer; built on the IO thread too.
  @Inject
  lateinit var paeMissionFunnel: Lazy<PaEMissionFunnel>

  // Lazy so that its store and its client are built on the IO thread, and in no build without it
  @Inject
  internal lateinit var competitiveAds: Lazy<CompetitiveAdsRepository>

  @Inject
  lateinit var paeMissionsFetches: PaEMissionsFetches

  override fun onCreate() {
    FirebaseApp.initializeApp(this)
    super.onCreate()
    initTimber()
    initFeatureFlags()
    initExperiments()
    startInstallManager()
    initIndicative()
    setUserProperties()
    AndroidViewModel(this).viewModelScope.launch {
      try {
        updates.initialize(this@AptoideApplication)
      } catch (e: Throwable) {
        Firebase.crashlytics.recordException(e)
      }
    }
    AptoideMMPCampaign.init(BuildConfig.OEMID)
    MMPLinkerCampaign.init(BuildConfig.OEMID)
    initAttribution()
    initCompanionAppsManager()
    initCompanionGamesCachePreloader()
    initTrendingAppsRecommendationManager()
    initInstalledPackagesSyncManager()
    initPaEInstallReports()
    initPaEMissionFunnel()
    initCompetitiveAds()
  }

  // The rules are asked for whenever the app comes to the front, its start included. The
  // repository says when it is too soon to ask again
  private fun initCompetitiveAds() {
    if (!COMPETITIVE_ADS_AVAILABLE || applicationContext.isObbMoverProcess()) return
    ProcessLifecycleOwner.get().lifecycle.addObserver(
      object : DefaultLifecycleObserver {
        override fun onStart(owner: LifecycleOwner) {
          CoroutineScope(Dispatchers.IO).launch {
            runCatching { competitiveAds.get().refresh() }
              .onFailure { Timber.e(it, "Failed to refresh the competitive placement.") }
          }
        }
      }
    )
  }

  // AND-954: reports the Play & Earn installs that finished while the app was not running, then
  // each one as it finishes, whatever screen is open.
  private fun initPaEInstallReports() {
    if (applicationContext.isObbMoverProcess()) return
    CoroutineScope(Dispatchers.IO).launch {
      paeInstallTracker.get().initialize(
        packagesInstalled = installManager.appsChanges
          .filter { it.packageInfo != null }
          .map { it.packageName }
      )
    }
  }

  // AND-1023: the progress, completions and credits a missions sync brings, whatever screen
  // asked for it.
  private fun initPaEMissionFunnel() {
    if (applicationContext.isObbMoverProcess()) return
    CoroutineScope(Dispatchers.IO).launch {
      paeMissionFunnel.get().listen(paeMissionsFetches.fetches)
    }
  }

  private fun initAttribution() {
    if (applicationContext.isObbMoverProcess()) return
    CoroutineScope(Dispatchers.IO).launch {
      runCatching { attributionManager.resolve() }
        .onFailure { Timber.e(it, "Failed to resolve attribution.") }
    }
  }

  private fun initInstalledPackagesSyncManager() {
    CoroutineScope(Dispatchers.IO).launch {
      installedPackagesSyncManager.initialize()
    }
  }

  private suspend fun sendDeviceSecurityAnalytics() {
    val report = deviceSecurityChecker.runChecks()
    if (report.firedIn(DeviceCheckGroup.EMULATOR)) {
      deviceInfoAnalytics.sendDeviceEmulator()
    }
    if (report.firedIn(DeviceCheckGroup.ROOT)) {
      deviceInfoAnalytics.sendDeviceRooted()
    }
  }

  private fun initTrendingAppsRecommendationManager() {
    CoroutineScope(Dispatchers.IO).launch {
      editorsChoiceRecommendationManager.initialize()
    }
  }

  private fun initCompanionAppsManager() {
    CoroutineScope(Dispatchers.IO).launch {
      companionAppsManager.initialize()
    }
  }

  private fun initCompanionGamesCachePreloader() {
    CoroutineScope(Dispatchers.IO).launch {
      companionGamesCachePreloader.initialize()
    }
  }

  // While the app starts, so that a screen with a tested slot has the arm when it is drawn
  private fun initExperiments() {
    CoroutineScope(Dispatchers.IO).launch {
      runCatching { experimentAssignments.decideAhead() }
        .onFailure { throwable -> Timber.e(throwable, "Failed to decide the experiments.") }
    }
  }

  private fun initFeatureFlags() {
    CoroutineScope(Dispatchers.IO).launch {
      runCatching {
        featureFlags.initialize()
        initAppOpenAds()
      }.onFailure { throwable ->
        Timber.e(throwable, "Failed to initialize feature flags.")
      }
      // Here rather than in onCreate so the device checks read the loaded flags when they could
      // be fetched; otherwise they fall back to the cached or default list of checks.
      runCatching { sendDeviceSecurityAnalytics() }
        .onFailure { throwable -> Timber.e(throwable, "Failed to send device security events.") }
    }
  }

  private suspend fun initAppOpenAds() {
    if (APP_OPEN_ADS_ENABLED && !applicationContext.isObbMoverProcess()) {
      appOpenAdInitializer.initialize()
    }
  }

  private fun initIndicative() {
    if (!applicationContext.isObbMoverProcess()) {
      biAnalytics.setup(
        context = applicationContext,
        installManager = installManager,
        analyticsInfoProvider = analyticsInfoProvider,
        appLaunchPreferencesManager = appLaunchPreferencesManager,
      )
    }
  }

  private fun setUserProperties() {
    genericAnalytics.setUserProperties(
      context = this,
      themePreferencesManager = themePreferencesManager,
      installManager = installManager,
    )
  }

  private fun startInstallManager() {
    CoroutineScope(Dispatchers.IO).launch {
      try {
        installManager.restore()
      } catch (e: Exception) {
        Timber.e(e)
        e.printStackTrace()
      }

      installerNotificationsManager.initialize()
      scheduledDownloadsListenerImpl.initialize()
    }
  }

  override fun newImageLoader(): ImageLoader {
    return ImageLoader.Builder(this)
      .dispatcher(Dispatchers.Default)
      .allowHardware(true)
      .memoryCache {
        MemoryCache.Builder(this)
          // Set the max size to 25% of the app's available memory.
          .maxSizePercent(0.25)
          .build()
      }
      .diskCache {
        DiskCache.Builder()
          .directory(filesDir.resolve("image_cache"))
          .maxSizeBytes(512L * 1024 * 1024) // 512MB
          .build()
      }
      .okHttpClient {
        // Don't limit concurrent network requests by host.
        val dispatcher = Dispatcher().apply { maxRequestsPerHost = maxRequests }

        // Lazily create the OkHttpClient that is used for network operations.
        OkHttpClient.Builder()
          .dispatcher(dispatcher)
          .build()
      }
      .components {
        add(SvgDecoder.Factory())
      }
      // Enable logging to the standard Android log if this is a debug build.
      .apply { if (BuildConfig.DEBUG) logger(DebugLogger()) }
      .build()
  }

  private fun initTimber() {
    if (BuildConfig.DEBUG) {
      Timber.plant(Timber.DebugTree())
    }
  }

  override val workManagerConfiguration: Configuration
    get() = Configuration.Builder()
      .setWorkerFactory(
        EntryPoints.get(this, HiltWorkerFactoryEntryPoint::class.java).workerFactory()
      ).build()
}
