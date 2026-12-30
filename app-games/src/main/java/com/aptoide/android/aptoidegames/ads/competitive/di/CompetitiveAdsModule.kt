package com.aptoide.android.aptoidegames.ads.competitive.di

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.preferencesDataStore
import com.aptoide.android.aptoidegames.BuildConfig
import com.aptoide.android.aptoidegames.ads.COMPETITIVE_ADS_AVAILABLE
import com.aptoide.android.aptoidegames.ads.competitive.CompetitiveAdAnalytics
import com.aptoide.android.aptoidegames.ads.competitive.data.CompetitiveAdsApi
import com.aptoide.android.aptoidegames.ads.competitive.data.CompetitiveAdsRepository
import com.aptoide.android.aptoidegames.ads.competitive.data.StoredCompetitiveAds
import com.aptoide.android.aptoidegames.ads.competitive.data.newUlid
import com.aptoide.android.aptoidegames.analytics.GenericAnalytics
import com.aptoide.android.aptoidegames.feature_flags.CONFIG_VARIANT
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.io.IOException
import java.time.Duration
import javax.inject.Singleton
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory

private val Context.competitiveAdsDataStore: DataStore<Preferences> by preferencesDataStore(
  name = "competitiveAds",
  corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
)

@Module
@InstallIn(SingletonComponent::class)
internal object CompetitiveAdsModule {

  @Provides
  @Singleton
  fun provideCompetitiveAdAnalytics(genericAnalytics: GenericAnalytics): CompetitiveAdAnalytics =
    CompetitiveAdAnalytics(genericAnalytics, BuildConfig.VERSION_CODE)

  @Provides
  @Singleton
  fun provideCompetitiveAdsRepository(
    @ApplicationContext context: Context,
    analytics: CompetitiveAdAnalytics,
  ): CompetitiveAdsRepository = CompetitiveAdsRepository(
    api = competitiveAdsApi(
      host = BuildConfig.STUDIO_LIVEOPS_HOST.takeIf { COMPETITIVE_ADS_AVAILABLE }.orEmpty(),
      storeClient = "$CONFIG_VARIANT/${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
      allowsCleartext = BuildConfig.DEBUG,
    ),
    store = StoredCompetitiveAds(context.competitiveAdsDataStore),
    analytics = analytics,
    storeName = CONFIG_VARIANT,
    storeBuild = BuildConfig.VERSION_CODE,
    clock = System::currentTimeMillis,
    newBatchId = { newUlid(System.currentTimeMillis()) },
  )
}

/**
 * The live-ops server at [host], or null for a build that has none: a blank host turns the
 * feature off, as does one that is not HTTPS. A debug build [may][allowsCleartext] read the
 * rules from the machine it was built on.
 *
 * The client is built here and shares nothing with the store's others, whose interceptors tell
 * who the user is, what phone it is and which account is signed in. This server is told the
 * [store and its version][storeClient], and follows no redirect to anywhere else. An answer
 * over the size the contract allows, an error included, fails before it is read whole.
 */
internal fun competitiveAdsApi(
  host: String,
  storeClient: String,
  allowsCleartext: Boolean,
): CompetitiveAdsApi? {
  val url = host.trim().toHttpUrlOrNull()?.takeIf { it.isHttps || allowsCleartext } ?: return null
  val client = OkHttpClient.Builder()
    .callTimeout(TIMEOUT)
    .connectTimeout(TIMEOUT)
    .readTimeout(TIMEOUT)
    .writeTimeout(TIMEOUT)
    .followRedirects(false)
    .addInterceptor { chain ->
      val response = chain.proceed(
        chain.request().newBuilder().header("X-Store-Client", storeClient).build()
      )
      if (response.peekBody(MAX_BYTES + 1).contentLength() > MAX_BYTES) {
        response.close()
        throw IOException("The answer has over $MAX_BYTES bytes")
      }
      response
    }
    .build()
  return Retrofit.Builder()
    .client(client)
    .baseUrl(url)
    .addConverterFactory(GsonConverterFactory.create())
    .build()
    .create(CompetitiveAdsApi::class.java)
}

private val TIMEOUT = Duration.ofSeconds(5)
private const val MAX_BYTES = 64L * 1024
