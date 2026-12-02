package com.aptoide.android.aptoidegames.di

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import cm.aptoide.pt.appcomingsoon.repository.AppComingSoonPromotionalRepository
import cm.aptoide.pt.aptoide_network.data.network.AABInterceptor
import cm.aptoide.pt.aptoide_network.data.network.GetAcceptLanguage
import cm.aptoide.pt.aptoide_network.data.network.GetUserAgent
import cm.aptoide.pt.aptoide_network.data.network.QLogicInterceptor
import cm.aptoide.pt.aptoide_network.data.network.PlayAndEarnIdInterceptor
import cm.aptoide.pt.aptoide_network.data.network.QueryLangInterceptor
import cm.aptoide.pt.aptoide_network.di.ApiChainCatappultDomain
import cm.aptoide.pt.aptoide_network.di.BaseOkHttp
import cm.aptoide.pt.aptoide_network.di.RawOkHttp
import cm.aptoide.pt.aptoide_network.di.RetrofitBuzz
import cm.aptoide.pt.aptoide_network.di.RewardsDomain
import cm.aptoide.pt.aptoide_network.di.StoreDomain
import cm.aptoide.pt.aptoide_network.di.StoreEnvironmentDomain
import cm.aptoide.pt.aptoide_network.di.StoreName
import cm.aptoide.pt.aptoide_network.di.VersionCode
import cm.aptoide.pt.aptoide_network.di.WebServicesDomain
import cm.aptoide.pt.device_api.di.DeviceApiRetrofit
import cm.aptoide.pt.environment_info.DeviceInfo
import cm.aptoide.pt.environment_info.PaEDeviceIdentity
import cm.aptoide.pt.feature_apkfy.di.MMPDomain
import cm.aptoide.pt.feature_apps.data.walletApp
import cm.aptoide.pt.feature_campaigns.CampaignRepository
import cm.aptoide.pt.feature_editorial.di.DefaultEditorialUrl
import cm.aptoide.pt.feature_flags.data.FeatureFlagsRepository
import cm.aptoide.pt.feature_flags.di.FeatureFlagsDataStore
import cm.aptoide.pt.feature_flags.domain.FeatureFlags
import cm.aptoide.pt.feature_flags.domain.FeatureFlagsDefaults
import cm.aptoide.pt.feature_home.di.WidgetsUrl
import cm.aptoide.pt.feature_oos.di.UninstallPackagesFilter
import cm.aptoide.pt.feature_search.data.AutoCompleteSuggestionsRepository
import cm.aptoide.pt.feature_search.domain.repository.SearchStoreManager
import cm.aptoide.pt.feature_updates.di.PrioritizedPackagesFilter
import cm.aptoide.pt.install_manager.InstallManager
import com.aptoide.android.aptoidegames.AptoideIdsRepository
import com.aptoide.android.aptoidegames.BuildConfig
import com.aptoide.android.aptoidegames.LocalIdsRepository
import com.aptoide.android.aptoidegames.ahab.di.AhabDomain
import com.aptoide.android.aptoidegames.appLaunchDataStore
import com.aptoide.android.aptoidegames.dataStore
import com.aptoide.android.aptoidegames.device_info.PaENetworkState
import com.aptoide.android.aptoidegames.feature_flags.CONFIG_VARIANT
import com.aptoide.android.aptoidegames.feature_flags.ConfigApi
import com.aptoide.android.aptoidegames.feature_flags.ConfigBucketIdStore
import com.aptoide.android.aptoidegames.feature_flags.DeviceApiFeatureFlagsRepository
import com.aptoide.android.aptoidegames.feature_flags.XmlFeatureFlagsDefaults
import com.aptoide.android.aptoidegames.feature_flags.analytics.FeatureFlagsAnalytics
import com.aptoide.android.aptoidegames.feature_promotional.domain.AppComingSoonManager
import com.aptoide.android.aptoidegames.feature_promotional.repository.SubscribedAppsManager
import com.aptoide.android.aptoidegames.feature_rtb.analytics.RTBErrorLogger
import com.aptoide.android.aptoidegames.feature_rtb.di.RetrofitRTB
import com.aptoide.android.aptoidegames.feature_rtb.di.RetrofitRTBCollector
import com.aptoide.android.aptoidegames.feature_rtb.repository.AptoideInstalledPackagesRTBRepository
import com.aptoide.android.aptoidegames.feature_rtb.repository.AptoideRTBRepository
import com.aptoide.android.aptoidegames.feature_rtb.repository.InstalledPackagesRTBRepository
import com.aptoide.android.aptoidegames.feature_rtb.repository.RTBApi
import com.aptoide.android.aptoidegames.feature_rtb.repository.RTBCollectorApi
import com.aptoide.android.aptoidegames.feature_rtb.repository.RTBRepository
import com.aptoide.android.aptoidegames.home.repository.ThemePreferencesManager
import com.aptoide.android.aptoidegames.idsDataStore
import com.aptoide.android.aptoidegames.launch.AppLaunchPreferencesManager
import com.aptoide.android.aptoidegames.network.AptoideAABInterceptor
import com.aptoide.android.aptoidegames.network.AptoideGetHeaders
import com.aptoide.android.aptoidegames.network.AptoideQLogicInterceptor
import com.aptoide.android.aptoidegames.network.AptoideQueryLangInterceptor
import com.aptoide.android.aptoidegames.play_and_earn.AptoidePlayAndEarnIdInterceptor
import com.aptoide.android.aptoidegames.play_and_earn.PlayAndEarnIdProvider
import com.aptoide.android.aptoidegames.network.repository.AdvertisingIdsRepository
import com.aptoide.android.aptoidegames.networkPreferencesDataStore
import com.aptoide.android.aptoidegames.permissions.AppPermissionsManager
import com.aptoide.android.aptoidegames.search.repository.AppGamesAutoCompleteSuggestionsRepository
import com.aptoide.android.aptoidegames.search.repository.AppGamesAutoCompleteSuggestionsRepository.AutoCompleteSearchRetrofitService
import com.aptoide.android.aptoidegames.search.repository.AppGamesSearchStoreManager
import com.aptoide.android.aptoidegames.subscribedAppsDataStore
import com.aptoide.android.aptoidegames.themeDataStore
import com.aptoide.android.aptoidegames.userFeatureFlagsDataStore
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.Locale
import javax.inject.Qualifier
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
class RepositoryModule {

  @Singleton
  @Provides
  @WidgetsUrl
  fun provideWidgetsUrl(): String = WIDGETS_URL_PATH

  @Singleton
  @Provides
  @DefaultEditorialUrl
  fun provideDefaultEditorialUrl(): String {
    val base = "${BuildConfig.STORE_DOMAIN}user/action/item/cards/get/type=CURATION_1/limit=10"
    // Vanilla's "apps" store has only one CURATION_1 card tagged to it, so scoping by
    // store_name returns a single article. Match legacy Aptoide behavior by omitting the
    // store filter for vanilla; AG still scopes to aptoide-games where the full set lives.
    return if (BuildConfig.FLAVOR_brand == "vanilla") {
      base
    } else {
      "$base/store_name=${BuildConfig.MARKET_NAME}"
    }
  }

  @Singleton
  @Provides
  @DefaultTrendingUrl
  fun provideDefaultTrendingUrl(): String = DEFAULT_TRENDING_URL

  @Singleton
  @Provides
  @StoreName
  fun provideStoreName(): String = BuildConfig.MARKET_NAME.lowercase(Locale.ROOT)

  @Singleton
  @Provides
  @StoreDomain
  fun provideEnvironmentDomain(): String = BuildConfig.STORE_DOMAIN

  @Singleton
  @Provides
  @StoreEnvironmentDomain
  fun provideStoreEnvironmentDomain(): String = BuildConfig.STORE_ENV_DOMAIN

  @Singleton
  @Provides
  @AhabDomain
  fun provideAhabDomain(): String = BuildConfig.AHAB_DOMAIN

  @Singleton
  @Provides
  @MMPDomain
  fun provideMMPDomain(): String = BuildConfig.APTOIDE_WEB_SERVICES_MMP_HOST

  @Singleton
  @Provides
  @ApiChainCatappultDomain
  fun provideApiChainCatappultDomain(): String = BuildConfig.API_CHAIN_CATAPPULT_HOST

  @Singleton
  @Provides
  @RewardsDomain
  fun provideRewardsDomain(): String = BuildConfig.REWARDS_HOST

  @Singleton
  @Provides
  @WebServicesDomain
  fun provideWebServicesDomain(): String = BuildConfig.APTOIDE_WEB_SERVICES_HOST

  @Provides
  @Singleton
  fun providesUserAgent(aptoideGetUserAgent: AptoideGetHeaders): GetUserAgent =
    aptoideGetUserAgent

  @Provides
  @Singleton
  fun providesAcceptLanguage(aptoideGetAcceptLanguage: AptoideGetHeaders): GetAcceptLanguage =
    aptoideGetAcceptLanguage

  @Singleton
  @Provides
  @PermissionsDataStore
  fun providePermissionsDataStore(@ApplicationContext appContext: Context): DataStore<Preferences> {
    return appContext.dataStore
  }

  @Provides
  fun provideAppPermissionsManager(
    @PermissionsDataStore dataStore: DataStore<Preferences>,
  ): AppPermissionsManager {
    return AppPermissionsManager(dataStore)
  }

  @Singleton
  @Provides
  @NetworkPreferencesDataStore
  fun provideNetworkPreferencesDataStore(
    @ApplicationContext appContext: Context,
  ): DataStore<Preferences> {
    return appContext.networkPreferencesDataStore
  }

  @Singleton
  @Provides
  @AppLaunchDataStore
  fun provideAppLaunchDataStore(@ApplicationContext appContext: Context): DataStore<Preferences> {
    return appContext.appLaunchDataStore
  }

  @Singleton
  @Provides
  fun provideAppLaunchPreferencesManager(
    @AppLaunchDataStore dataStore: DataStore<Preferences>,
  ): AppLaunchPreferencesManager {
    return AppLaunchPreferencesManager(dataStore)
  }

  @Singleton
  @Provides
  @ThemeDataStore
  fun provideThemeDataStore(@ApplicationContext appContext: Context): DataStore<Preferences> {
    return appContext.themeDataStore
  }

  @Singleton
  @Provides
  fun provideThemePreferencesManager(
    @ThemeDataStore dataStore: DataStore<Preferences>,
  ): ThemePreferencesManager {
    return ThemePreferencesManager(dataStore)
  }

  @Singleton
  @Provides
  fun provideSearchStoreManager(): SearchStoreManager = AppGamesSearchStoreManager()

  @RetrofitBuzz
  @Provides
  @Singleton
  fun provideSearchAutoCompleteRetrofit(@BaseOkHttp okHttpClient: OkHttpClient): Retrofit {
    return Retrofit.Builder()
      .client(okHttpClient)
      .baseUrl(BuildConfig.SEARCH_BUZZ_DOMAIN)
      .addConverterFactory(GsonConverterFactory.create())
      .build()
  }

  @Singleton
  @Provides
  fun provideAutoCompleteSuggestionsRepository(
    @RetrofitBuzz retrofitBuzz: Retrofit,
  ): AutoCompleteSuggestionsRepository {
    return AppGamesAutoCompleteSuggestionsRepository(
      retrofitBuzz.create(AutoCompleteSearchRetrofitService::class.java),
    )
  }

  @Singleton
  @Provides
  @VersionCode
  fun provideVersionCode(): Int = BuildConfig.VERSION_CODE

  @Provides
  @Singleton
  fun providesQLogicInterceptor(
    deviceInfo: DeviceInfo,
  ): QLogicInterceptor {
    return AptoideQLogicInterceptor(
      deviceInfo = deviceInfo,
    )
  }

  @Provides
  @Singleton
  fun providesAABInterceptor(): AABInterceptor {
    return AptoideAABInterceptor()
  }

  @Provides
  @Singleton
  fun providesQueryLangInterceptor(
    @ApplicationContext appContext: Context
  ): QueryLangInterceptor {
    return AptoideQueryLangInterceptor(
      context = appContext
    )
  }

  @Provides
  @Singleton
  fun providesPlayAndEarnIdInterceptor(
    playAndEarnIdProvider: PlayAndEarnIdProvider,
    paEDeviceIdentity: PaEDeviceIdentity,
    paENetworkState: PaENetworkState,
  ): PlayAndEarnIdInterceptor {
    return AptoidePlayAndEarnIdInterceptor(
      guestIdSource = playAndEarnIdProvider,
      deviceIdentity = paEDeviceIdentity,
      networkState = paENetworkState,
      distribution = BuildConfig.FLAVOR_distribution,
    )
  }

  @Qualifier
  @Retention(AnnotationRetention.BINARY)
  annotation class ThemeDataStore

  @Singleton
  @Provides
  @FeatureFlagsDataStore
  fun provideUserFeatureFlagsDataStore(@ApplicationContext appContext: Context): DataStore<Preferences> =
    appContext.userFeatureFlagsDataStore

  @Provides
  @Singleton
  fun provideFeatureFlagsRepository(
    @DeviceApiRetrofit retrofit: Retrofit,
    @VersionCode versionCode: Int,
    configBucketIdStore: ConfigBucketIdStore,
    featureFlagsAnalytics: FeatureFlagsAnalytics,
  ): FeatureFlagsRepository = DeviceApiFeatureFlagsRepository(
    configApi = retrofit.create(ConfigApi::class.java),
    variant = CONFIG_VARIANT,
    versionCode = versionCode,
    bucketId = configBucketIdStore::get,
    featureFlagsAnalytics = featureFlagsAnalytics,
  )

  @Provides
  @Singleton
  fun provideFeatureFlagsDefaults(@ApplicationContext appContext: Context): FeatureFlagsDefaults =
    XmlFeatureFlagsDefaults(context = appContext)

  @Singleton
  @Provides
  @UninstallPackagesFilter
  fun providePackagesToFilter(): List<String> = listOf(
    BuildConfig.APPLICATION_ID,
    walletApp.packageName,
    "cm.aptoide.pt"
  )

  @Singleton
  @Provides
  @PrioritizedPackagesFilter
  fun providePrioritizedPackagesToFilter(): List<String> = listOf(
    BuildConfig.APPLICATION_ID,
  )

  @Singleton
  @Provides
  @IdsDataStore
  fun provideIdsDataStore(@ApplicationContext appContext: Context): DataStore<Preferences> =
    appContext.idsDataStore

  @Singleton
  @Provides
  fun provideIdsManager(@IdsDataStore dataStore: DataStore<Preferences>): LocalIdsRepository =
    AptoideIdsRepository(dataStore)

  @Singleton
  @Provides
  @SubscribedAppsDataStore
  fun provideSubscribedAppsDataStore(@ApplicationContext appContext: Context): DataStore<Preferences> =
    appContext.subscribedAppsDataStore

  @Singleton
  @Provides
  fun provideSubscribedAppsManager(
    @SubscribedAppsDataStore dataStore: DataStore<Preferences>,
  ): SubscribedAppsManager {
    return SubscribedAppsManager(dataStore)
  }

  @Singleton
  @Provides
  fun provideAppComingSoonManager(
    @ApplicationContext appContext: Context,
    subscribedAppsManager: SubscribedAppsManager,
    repository: AppComingSoonPromotionalRepository
  ): AppComingSoonManager {
    return AppComingSoonManager(repository, subscribedAppsManager, appContext)
  }

  @Singleton
  @Provides
  fun provideRTBRepository(
    @RetrofitRTB retrofit: Retrofit,
    deviceInfo: DeviceInfo,
    aptoideIdsRepository: LocalIdsRepository,
    idsRepository: AdvertisingIdsRepository,
    campaignRepository: CampaignRepository,
  ): RTBRepository {
    return AptoideRTBRepository(
      rtbApi = retrofit.create(RTBApi::class.java),
      scope = CoroutineScope(Dispatchers.IO),
      deviceInfo = deviceInfo,
      aptoideIdsRepository = aptoideIdsRepository,
      idsRepository = idsRepository,
      campaignRepository = campaignRepository,
    )
  }

  @Singleton
  @Provides
  fun provideRTBErrorLogger(
    featureFlags: FeatureFlags,
    @RawOkHttp okHttpClient: OkHttpClient
  ): RTBErrorLogger = RTBErrorLogger(
    featureFlags = featureFlags,
    okHttpClient = okHttpClient,
    scope = CoroutineScope(Dispatchers.IO)
  )

  @Singleton
  @Provides
  fun provideInstalledPackagesRTBRepository(
    @RetrofitRTBCollector retrofit: Retrofit,
    installManager: InstallManager,
    aptoideIdsRepository: LocalIdsRepository,
    featureFlags: FeatureFlags,
  ): InstalledPackagesRTBRepository = AptoideInstalledPackagesRTBRepository(
    rtbCollectorApi = retrofit.create(RTBCollectorApi::class.java),
    installManager = installManager,
    aptoideIdsRepository = aptoideIdsRepository,
    featureFlags = featureFlags,
  )
}

@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class PermissionsDataStore

@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class NetworkPreferencesDataStore

@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class AppLaunchDataStore

@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class IdsDataStore

@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class SubscribedAppsDataStore

@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class DefaultTrendingUrl
