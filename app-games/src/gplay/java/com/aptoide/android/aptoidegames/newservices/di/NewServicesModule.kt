package com.aptoide.android.aptoidegames.newservices.di

import cm.aptoide.pt.aptoide_network.di.BackendOverride
import cm.aptoide.pt.aptoide_network.di.V7Backend
import cm.aptoide.pt.device_api.catalog.CatalogVariant
import cm.aptoide.pt.device_api.di.DeviceApiRetrofit
import cm.aptoide.pt.device_api.generated.api.CategoriesApi
import cm.aptoide.pt.device_api.generated.api.SearchApi
import cm.aptoide.pt.device_api.network.DeviceLocaleProvider
import cm.aptoide.pt.feature_apps.data.AppRepository
import cm.aptoide.pt.feature_apps.data.AppsListRepository
import cm.aptoide.pt.feature_apps.data.deviceapi.DeviceApiAppsDataSource
import cm.aptoide.pt.feature_categories.data.CategoriesRepository
import cm.aptoide.pt.feature_categories.data.deviceapi.DeviceApiCategoriesDataSource
import cm.aptoide.pt.feature_home.data.WidgetsRepository
import cm.aptoide.pt.feature_search.data.deviceapi.DeviceApiSuggestDataSource
import cm.aptoide.pt.feature_search.domain.repository.SearchRepository
import com.aptoide.android.aptoidegames.BuildConfig
import com.aptoide.android.aptoidegames.newservices.PlayAppRepository
import com.aptoide.android.aptoidegames.newservices.PlayAppsListRepository
import com.aptoide.android.aptoidegames.newservices.PlayCategoriesRepository
import com.aptoide.android.aptoidegames.newservices.PlayHomeWidgetsRepository
import com.aptoide.android.aptoidegames.newservices.PlaySearchRepository
import com.aptoide.android.aptoidegames.newservices.selectBackend
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.Dispatchers
import retrofit2.Retrofit
import javax.inject.Provider
import javax.inject.Singleton

/**
 * Backs the repositories of the Play build with the new services, behind the build switch.
 * Shared modules declare what can be replaced, and only this build replaces it.
 */
@Module
@InstallIn(SingletonComponent::class)
internal object NewServicesModule {

  @Provides
  @Singleton
  @BackendOverride
  fun provideAppsListRepository(
    @V7Backend v7: AppsListRepository,
    newServices: Provider<PlayAppsListRepository>,
  ): AppsListRepository = selectBackend(BuildConfig.NEW_SERVICES_ENABLED, v7) {
    newServices.get()
  }

  @Provides
  @Singleton
  @BackendOverride
  fun provideAppRepository(
    @V7Backend v7: AppRepository,
    newServices: Provider<PlayAppRepository>,
  ): AppRepository = selectBackend(BuildConfig.NEW_SERVICES_ENABLED, v7) {
    newServices.get()
  }

  @Provides
  @Singleton
  @BackendOverride
  fun provideWidgetsRepository(
    @V7Backend v7: WidgetsRepository,
    newServices: Provider<PlayHomeWidgetsRepository>,
  ): WidgetsRepository = selectBackend(BuildConfig.NEW_SERVICES_ENABLED, v7) {
    newServices.get()
  }

  @Provides
  @Singleton
  @BackendOverride
  fun provideCategoriesRepository(
    @V7Backend v7: CategoriesRepository,
    newServices: Provider<PlayCategoriesRepository>,
  ): CategoriesRepository = selectBackend(BuildConfig.NEW_SERVICES_ENABLED, v7) {
    newServices.get()
  }

  @Provides
  @Singleton
  @BackendOverride
  fun provideSearchRepository(
    @V7Backend v7: SearchRepository,
    newServices: Provider<PlaySearchRepository>,
  ): SearchRepository = selectBackend(BuildConfig.NEW_SERVICES_ENABLED, v7) {
    newServices.get()
  }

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
}
