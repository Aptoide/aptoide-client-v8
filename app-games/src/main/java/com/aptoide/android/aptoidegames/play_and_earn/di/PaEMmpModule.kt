package com.aptoide.android.aptoidegames.play_and_earn.di

import cm.aptoide.pt.aptoide_network.di.SimpleOkHttp
import com.aptoide.android.aptoidegames.play_and_earn.data.OkHttpPaEMmpClickClient
import com.aptoide.android.aptoidegames.play_and_earn.domain.installs.PaEInstallEvents
import com.aptoide.android.aptoidegames.play_and_earn.domain.mmp.MissionsPaEMmpClickUrlSource
import com.aptoide.android.aptoidegames.play_and_earn.domain.mmp.PaEMmpClickClient
import com.aptoide.android.aptoidegames.play_and_earn.domain.mmp.PaEMmpClickUrlSource
import com.aptoide.android.aptoidegames.play_and_earn.presentation.analytics.PaEBonusAnalyticsEvents
import com.aptoide.android.aptoidegames.play_and_earn.presentation.analytics.PaEInstallAnalyticsEvents
import com.aptoide.android.aptoidegames.play_and_earn.presentation.rewards.PaEBonusEvents
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
interface PaEMmpModule {

  // Each campaign's own link, as Aptoide Connect set it, from /missions.
  @Binds
  fun bindPaEMmpClickUrlSource(source: MissionsPaEMmpClickUrlSource): PaEMmpClickUrlSource

  // AND-1000: the install tracker's events go to the analytics.
  @Binds
  fun bindPaEInstallEvents(events: PaEInstallAnalyticsEvents): PaEInstallEvents

  // AND-1003: so do the sign-in bonus claims.
  @Binds
  fun bindPaEBonusEvents(events: PaEBonusAnalyticsEvents): PaEBonusEvents

  companion object {

    /**
     * The plain client without its HTTP logging: the click URL carries the click id and the
     * advertising id, and that logger prints full URLs in release builds too.
     */
    @Provides
    @Singleton
    fun providePaEMmpClickClient(
      @SimpleOkHttp okHttpClient: OkHttpClient,
    ): PaEMmpClickClient = OkHttpPaEMmpClickClient(
      okHttpClient.newBuilder()
        .apply { interceptors().removeAll { it is HttpLoggingInterceptor } }
        .followSslRedirects(false)
        .build()
    )
  }
}
