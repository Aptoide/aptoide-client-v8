package com.aptoide.android.aptoidegames.apkfy.di

import cm.aptoide.pt.aptoide_network.di.StoreName
import cm.aptoide.pt.device_api.catalog.CatalogVariant
import cm.aptoide.pt.device_api.di.DeviceApiRetrofit
import cm.aptoide.pt.device_api.generated.api.AppsApi
import cm.aptoide.pt.device_api.network.DeviceLocaleProvider
import cm.aptoide.pt.device_api.network.DeviceProfile
import cm.aptoide.pt.device_api.network.DeviceProfileProvider
import cm.aptoide.pt.feature_apkfy.domain.ApkfyCatalogFallback
import cm.aptoide.pt.feature_apps.data.deviceapi.DeviceApiAppsDataSource
import cm.aptoide.pt.feature_campaigns.CampaignRepository
import com.aptoide.android.aptoidegames.newservices.di.deviceApiCampaigns
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.Dispatchers
import retrofit2.Retrofit
import javax.inject.Singleton

/**
 * Aptoide Games off Google Play resolves apkfy titles v7 does not know in the device API, so
 * the cohort titles Aptoide never distributed can still be shown and installed. Vanilla and
 * the Play build bind no fallback and keep resolving through v7 alone.
 */
@Module
@InstallIn(SingletonComponent::class)
internal object ApkfyFallbackModule {

  @Provides
  @Singleton
  fun provideApkfyCatalogFallback(
    @DeviceApiRetrofit retrofit: Retrofit,
    @StoreName storeName: String,
    campaignRepository: CampaignRepository,
    deviceProfileProvider: DeviceProfileProvider,
    localeProvider: DeviceLocaleProvider,
  ): ApkfyCatalogFallback = apkfyCatalogFallback(
    api = retrofit.create(AppsApi::class.java),
    storeName = storeName,
    campaignRepository = deviceApiCampaigns(campaignRepository),
    deviceProfile = deviceProfileProvider::get,
    locale = localeProvider::get,
  )
}

/**
 * The fallback reads the apps Google certifies, whatever catalog the rest of the build reads:
 * those titles are not in the one curated for Aptoide Games. Hence a data source of its own.
 */
internal fun apkfyCatalogFallback(
  api: AppsApi,
  storeName: String,
  campaignRepository: CampaignRepository?,
  deviceProfile: () -> DeviceProfile,
  locale: () -> String?,
): ApkfyCatalogFallback {
  val googleCertified = DeviceApiAppsDataSource(
    api = api,
    variant = CatalogVariant.GoogleCertified,
    storeName = storeName,
    campaignRepository = campaignRepository,
    deviceProfile = deviceProfile,
    locale = locale,
    dispatcher = Dispatchers.IO,
  )
  return ApkfyCatalogFallback(googleCertified::detail)
}
