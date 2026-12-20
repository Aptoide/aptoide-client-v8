package com.aptoide.android.aptoidegames.newservices.di

import cm.aptoide.pt.aptoide_network.data.network.AcceptLanguageInterceptor
import cm.aptoide.pt.aptoide_network.data.network.UserAgentInterceptor
import cm.aptoide.pt.aptoide_network.di.StoreName
import cm.aptoide.pt.device_api.catalog.CatalogVariant
import cm.aptoide.pt.device_api.di.DeviceApiDomain
import cm.aptoide.pt.device_api.di.DeviceApiOkHttp
import cm.aptoide.pt.device_api.di.DeviceApiRetrofit
import cm.aptoide.pt.device_api.editorial.generated.api.EditorialsApi
import cm.aptoide.pt.device_api.generated.api.AppsApi
import cm.aptoide.pt.device_api.generated.api.CardsApi
import cm.aptoide.pt.device_api.generated.api.CategoriesApi
import cm.aptoide.pt.device_api.generated.api.CollectionsApi
import cm.aptoide.pt.device_api.generated.api.HomeApi
import cm.aptoide.pt.device_api.generated.api.SearchApi
import cm.aptoide.pt.device_api.generated.api.UnamesApi
import cm.aptoide.pt.device_api.network.DeviceLocaleProvider
import cm.aptoide.pt.device_api.network.DeviceProfile
import cm.aptoide.pt.device_api.network.DeviceProfileProvider
import cm.aptoide.pt.feature_apps.data.deviceapi.DeviceApiAppsDataSource
import cm.aptoide.pt.feature_apps.data.deviceapi.DeviceApiCollectionsDataSource
import cm.aptoide.pt.feature_apps.data.deviceapi.DeviceApiUnamesDataSource
import cm.aptoide.pt.feature_campaigns.CampaignRepository
import cm.aptoide.pt.feature_categories.data.deviceapi.DeviceApiCategoriesDataSource
import cm.aptoide.pt.feature_editorial.data.deviceapi.DeviceApiEditorialDataSource
import cm.aptoide.pt.feature_home.data.deviceapi.DeviceApiHomeDataSource
import cm.aptoide.pt.feature_search.data.deviceapi.DeviceApiSuggestDataSource
import cm.aptoide.pt.feature_updates.data.deviceapi.DeviceApiAppUpdateDao
import cm.aptoide.pt.feature_updates.data.deviceapi.DeviceApiUpdatesRepository
import com.aptoide.android.aptoidegames.BuildConfig
import com.aptoide.android.aptoidegames.home.NAMED_ROW_LAYOUTS
import com.aptoide.android.aptoidegames.newservices.CATALOG_VARIANT
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory

@Module
@InstallIn(SingletonComponent::class)
internal object DeviceApiNetworkModule {

  @Provides
  @DeviceApiDomain
  fun provideDeviceApiDomain(): String = BuildConfig.DEVICE_API_DOMAIN

  // The catalog of this build: each brand and distribution defines its own, in its source set
  @Provides
  fun provideCatalogVariant(): CatalogVariant = CATALOG_VARIANT

  // One client for everything on the device API host, so the catalog reads and the inline
  // install configuration share a connection pool. It carries none of the v7 query
  // parameters - the device API takes the device profile explicitly.
  @DeviceApiOkHttp
  @Provides
  @Singleton
  fun provideDeviceApiOkHttpClient(
    userAgentInterceptor: UserAgentInterceptor,
    acceptLanguageInterceptor: AcceptLanguageInterceptor,
  ): OkHttpClient = OkHttpClient.Builder()
    .addInterceptor(userAgentInterceptor)
    .addInterceptor(
      HttpLoggingInterceptor().apply {
        // The writes carry the token of the session, which no log may hold
        redactHeader("authorization")
        level = if (BuildConfig.DEBUG) {
          HttpLoggingInterceptor.Level.BODY
        } else {
          HttpLoggingInterceptor.Level.NONE
        }
      }
    )
    .addInterceptor(acceptLanguageInterceptor)
    .build()

  @DeviceApiRetrofit
  @Provides
  @Singleton
  fun provideDeviceApiRetrofit(
    @DeviceApiOkHttp okHttpClient: OkHttpClient,
    @DeviceApiDomain domain: String,
  ): Retrofit = Retrofit.Builder()
    .client(okHttpClient)
    .baseUrl(domain)
    .addConverterFactory(GsonConverterFactory.create())
    .build()

  // The apps of the catalog of this build, with the attribution calls each distribution makes
  // for them (deviceApiCampaigns, in its source set), as are the apps of every source below:
  // see the builders at the end
  @Provides
  @Singleton
  fun provideDeviceApiAppsDataSource(
    @DeviceApiRetrofit retrofit: Retrofit,
    variant: CatalogVariant,
    @StoreName storeName: String,
    campaignRepository: CampaignRepository,
    deviceProfileProvider: DeviceProfileProvider,
    localeProvider: DeviceLocaleProvider,
  ): DeviceApiAppsDataSource = deviceApiAppsDataSource(
    retrofit = retrofit,
    variant = variant,
    storeName = storeName,
    campaignRepository = campaignRepository,
    deviceProfile = deviceProfileProvider::get,
    locale = localeProvider::get,
  )

  // The collections a curator keeps for the catalog of this build
  @Provides
  @Singleton
  fun provideDeviceApiCollectionsDataSource(
    @DeviceApiRetrofit retrofit: Retrofit,
    variant: CatalogVariant,
    @StoreName storeName: String,
    campaignRepository: CampaignRepository,
    localeProvider: DeviceLocaleProvider,
  ): DeviceApiCollectionsDataSource = deviceApiCollectionsDataSource(
    retrofit = retrofit,
    variant = variant,
    storeName = storeName,
    campaignRepository = campaignRepository,
    locale = localeProvider::get,
  )

  // The categories of the catalog of this build
  @Provides
  @Singleton
  fun provideDeviceApiCategoriesDataSource(
    @DeviceApiRetrofit retrofit: Retrofit,
    variant: CatalogVariant,
    localeProvider: DeviceLocaleProvider,
  ): DeviceApiCategoriesDataSource = DeviceApiCategoriesDataSource(
    api = retrofit.create(CategoriesApi::class.java),
    variant = variant,
    locale = localeProvider::get,
    dispatcher = Dispatchers.IO,
  )

  // The articles written for the catalog of this build
  @Provides
  @Singleton
  fun provideDeviceApiEditorialDataSource(
    @DeviceApiRetrofit retrofit: Retrofit,
    @DeviceApiOkHttp okHttpClient: OkHttpClient,
    variant: CatalogVariant,
    @StoreName storeName: String,
    localeProvider: DeviceLocaleProvider,
  ): DeviceApiEditorialDataSource = DeviceApiEditorialDataSource(
    api = retrofit.create(EditorialsApi::class.java),
    variant = variant,
    storeName = storeName,
    locale = localeProvider::get,
    dispatcher = Dispatchers.IO,
    // A comment is posted once. Left to itself the client sends a request again when its
    // connection fails, also after the service took it: two comments, and no way to delete
    // one. Same pool and interceptors, so the token is kept out of the log here too
    writes = retrofit.newBuilder()
      .client(okHttpClient.newBuilder().retryOnConnectionFailure(false).build())
      .build()
      .create(EditorialsApi::class.java),
  )

  // The home of the catalog of this build, and its promo cards
  @Provides
  @Singleton
  fun provideDeviceApiHomeDataSource(
    @DeviceApiRetrofit retrofit: Retrofit,
    variant: CatalogVariant,
    @StoreName storeName: String,
    campaignRepository: CampaignRepository,
    localeProvider: DeviceLocaleProvider,
  ): DeviceApiHomeDataSource = deviceApiHomeDataSource(
    retrofit = retrofit,
    variant = variant,
    storeName = storeName,
    campaignRepository = campaignRepository,
    locale = localeProvider::get,
  )

  // What the catalog of this build suggests for what is being typed
  @Provides
  @Singleton
  fun provideDeviceApiSuggestDataSource(
    @DeviceApiRetrofit retrofit: Retrofit,
    variant: CatalogVariant,
  ): DeviceApiSuggestDataSource = DeviceApiSuggestDataSource(
    api = retrofit.create(SearchApi::class.java),
    variant = variant,
    dispatcher = Dispatchers.IO,
  )

  // The updates the catalog of this build has for the apps installed on this device
  @Provides
  @Singleton
  fun provideDeviceApiUpdatesRepository(
    @DeviceApiRetrofit retrofit: Retrofit,
    dao: DeviceApiAppUpdateDao,
    variant: CatalogVariant,
    @StoreName storeName: String,
    campaignRepository: CampaignRepository,
    deviceProfileProvider: DeviceProfileProvider,
  ): DeviceApiUpdatesRepository = deviceApiUpdatesRepository(
    retrofit = retrofit,
    dao = dao,
    variant = variant,
    storeName = storeName,
    campaignRepository = campaignRepository,
    deviceProfile = deviceProfileProvider::get,
  )

  // The names apps go by in the links of the site, the same in every catalog
  @Provides
  @Singleton
  fun provideDeviceApiUnamesDataSource(
    @DeviceApiRetrofit retrofit: Retrofit,
  ): DeviceApiUnamesDataSource = DeviceApiUnamesDataSource(
    api = retrofit.create(UnamesApi::class.java),
    dispatcher = Dispatchers.IO,
  )
}

// The sources whose apps carry attribution calls are built here, out of the module, so that
// what each distribution passes them (deviceApiCampaigns) is what a test of the build sees

internal fun deviceApiAppsDataSource(
  retrofit: Retrofit,
  variant: CatalogVariant,
  storeName: String,
  campaignRepository: CampaignRepository,
  deviceProfile: () -> DeviceProfile,
  locale: () -> String?,
) = DeviceApiAppsDataSource(
  api = retrofit.create(AppsApi::class.java),
  variant = variant,
  storeName = storeName,
  campaignRepository = deviceApiCampaigns(campaignRepository),
  deviceProfile = deviceProfile,
  locale = locale,
  dispatcher = Dispatchers.IO,
)

internal fun deviceApiCollectionsDataSource(
  retrofit: Retrofit,
  variant: CatalogVariant,
  storeName: String,
  campaignRepository: CampaignRepository,
  locale: () -> String?,
) = DeviceApiCollectionsDataSource(
  api = retrofit.create(CollectionsApi::class.java),
  variant = variant,
  storeName = storeName,
  campaignRepository = deviceApiCampaigns(campaignRepository),
  locale = locale,
  dispatcher = Dispatchers.IO,
)

internal fun deviceApiHomeDataSource(
  retrofit: Retrofit,
  variant: CatalogVariant,
  storeName: String,
  campaignRepository: CampaignRepository,
  locale: () -> String?,
) = DeviceApiHomeDataSource(
  home = retrofit.create(HomeApi::class.java),
  cards = retrofit.create(CardsApi::class.java),
  variant = variant,
  storeName = storeName,
  campaignRepository = deviceApiCampaigns(campaignRepository),
  locale = locale,
  dispatcher = Dispatchers.IO,
  // The rows the home of v7 of this brand draws its own way are drawn the same
  layouts = NAMED_ROW_LAYOUTS,
)

internal fun deviceApiUpdatesRepository(
  retrofit: Retrofit,
  dao: DeviceApiAppUpdateDao,
  variant: CatalogVariant,
  storeName: String,
  campaignRepository: CampaignRepository,
  deviceProfile: () -> DeviceProfile,
) = DeviceApiUpdatesRepository(
  api = retrofit.create(AppsApi::class.java),
  dao = dao,
  variant = variant,
  storeName = storeName,
  campaignRepository = deviceApiCampaigns(campaignRepository),
  deviceProfile = deviceProfile,
  dispatcher = Dispatchers.IO,
)
