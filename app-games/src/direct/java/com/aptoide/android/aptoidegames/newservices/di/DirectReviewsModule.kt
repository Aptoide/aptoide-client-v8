package com.aptoide.android.aptoidegames.newservices.di

import cm.aptoide.pt.device_api.catalog.CatalogVariant
import cm.aptoide.pt.device_api.di.DeviceApiRetrofit
import cm.aptoide.pt.device_api.generated.api.AppsApi
import cm.aptoide.pt.device_api.network.DeviceLocaleProvider
import cm.aptoide.pt.feature_account.domain.Authorized
import cm.aptoide.pt.feature_apps.data.OwnReviewsRepository
import cm.aptoide.pt.feature_apps.data.ReviewsRepository
import cm.aptoide.pt.feature_apps.data.deviceapi.DeviceApiReviewsDataSource
import com.aptoide.android.aptoidegames.account.AccountGate
import com.aptoide.android.aptoidegames.newservices.SurfaceBackend
import com.aptoide.android.aptoidegames.newservices.SwitchedOwnReviews
import com.aptoide.android.aptoidegames.newservices.SwitchedReviewsRepository
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.Dispatchers
import retrofit2.Retrofit
import java.time.ZoneId
import javax.inject.Provider
import javax.inject.Singleton

/** The reviews of apps in the direct builds, Aptoide Games and Vanilla alike. */
@Module
@InstallIn(SingletonComponent::class)
internal object DirectReviewsModule {

  @Provides
  @Singleton
  fun provideDeviceApiReviewsDataSource(
    @DeviceApiRetrofit retrofit: Retrofit,
    variant: CatalogVariant,
    localeProvider: DeviceLocaleProvider,
  ): DeviceApiReviewsDataSource = DeviceApiReviewsDataSource(
    api = retrofit.create(AppsApi::class.java),
    variant = variant,
    locale = localeProvider::get,
    zone = ZoneId::systemDefault,
    dispatcher = Dispatchers.IO,
  )

  @Provides
  @Singleton
  fun provideReviewsRepository(
    surfaces: SurfaceBackend,
    reviews: Provider<DeviceApiReviewsDataSource>,
  ): ReviewsRepository = SwitchedReviewsRepository(surfaces, reviews::get)

  @Provides
  @Singleton
  fun provideOwnReviewsRepository(
    surfaces: SurfaceBackend,
    gate: AccountGate,
    authorized: Authorized,
    reviews: Provider<DeviceApiReviewsDataSource>,
  ): OwnReviewsRepository = SwitchedOwnReviews(
    surfaces = surfaces,
    gate = gate,
    authorized = authorized,
    reviews = reviews::get,
  )
}
