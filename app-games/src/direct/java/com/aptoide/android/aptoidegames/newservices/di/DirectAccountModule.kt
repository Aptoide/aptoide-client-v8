package com.aptoide.android.aptoidegames.newservices.di

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.preferencesDataStore
import cm.aptoide.pt.aptoide_network.data.network.UserAgentInterceptor
import cm.aptoide.pt.device_api.auth.generated.api.UserApi
import cm.aptoide.pt.feature_account.data.AesGcmSessionCipher
import cm.aptoide.pt.feature_account.data.AuthServiceAccount
import cm.aptoide.pt.feature_account.data.AuthServiceTokens
import cm.aptoide.pt.feature_account.data.DataStoreDisplayNames
import cm.aptoide.pt.feature_account.data.EncryptedSessionStore
import cm.aptoide.pt.feature_account.data.KeystoreSessionKey
import cm.aptoide.pt.feature_account.data.SessionManager
import cm.aptoide.pt.feature_account.domain.Account
import cm.aptoide.pt.feature_account.domain.Authorized
import cm.aptoide.pt.feature_account.domain.BearerSource
import cm.aptoide.pt.feature_account.domain.DisplayNames
import com.aptoide.android.aptoidegames.BuildConfig
import com.aptoide.android.aptoidegames.newservices.SurfaceBackend
import com.aptoide.android.aptoidegames.newservices.SwitchedAccount
import com.aptoide.android.aptoidegames.newservices.SwitchedBearerSource
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Provider
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory

/**
 * Where the session and the display name are kept. Its name is in the data extraction rules
 * of the direct builds, which keep it out of a transfer to another device: renaming it here
 * takes it out of them.
 */
private val Context.accountDataStore: DataStore<Preferences> by preferencesDataStore(
  name = "aptoide_account",
  // A file that cannot be parsed is started over: it then holds no session and no name
  corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
)

/**
 * The Aptoide account of the direct builds, Aptoide Games and Vanilla alike: the auth
 * service, the session of this device and the calls that carry its token. The Play build
 * binds none of it, so nothing of the account can be reached there.
 *
 * Everything here is made when first asked for and not before. The app runs a second
 * process, and a store opened by both would be written by both.
 */
@Module
@InstallIn(SingletonComponent::class)
internal object DirectAccountModule {

  // Its own client. It does not try a failed connection again by itself, nor follow a
  // redirect: either would send a second time a body that holds a code or a refresh token,
  // and a refresh token the service sees twice ends the session. No route of the service
  // redirects. And it never logs a body or a header: they carry the address, the code and
  // the tokens
  @Provides
  @Singleton
  fun provideAuthApi(userAgentInterceptor: UserAgentInterceptor): UserApi = Retrofit.Builder()
    .client(
      OkHttpClient.Builder()
        .retryOnConnectionFailure(false)
        .followRedirects(false)
        .followSslRedirects(false)
        .addInterceptor(userAgentInterceptor)
        .addInterceptor(
          HttpLoggingInterceptor().apply {
            level = if (BuildConfig.DEBUG) {
              HttpLoggingInterceptor.Level.BASIC
            } else {
              HttpLoggingInterceptor.Level.NONE
            }
          }
        )
        .build()
    )
    .baseUrl(BuildConfig.AUTH_API_DOMAIN)
    .addConverterFactory(GsonConverterFactory.create())
    .build()
    .create(UserApi::class.java)

  @Provides
  @Singleton
  fun provideAuthServiceTokens(api: UserApi): AuthServiceTokens = AuthServiceTokens(
    api = api,
    clock = System::currentTimeMillis,
    lifetimeSeconds = BuildConfig.ACCOUNT_TOKEN_TTL.takeIf { it > 0 },
  )

  // A renewal runs in a scope of the application, so that the screen that asked for it can
  // go away without leaving the device with a pair of tokens that is already spent
  @Provides
  @Singleton
  fun provideSessionManager(
    @ApplicationContext context: Context,
    tokens: AuthServiceTokens,
  ): SessionManager = SessionManager(
    store = EncryptedSessionStore(
      dataStore = context.accountDataStore,
      cipher = AesGcmSessionCipher(
        key = KeystoreSessionKey::get,
        freshKey = KeystoreSessionKey::fresh,
      ),
    ),
    renewal = tokens,
    clock = System::currentTimeMillis,
    scope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
  )

  @Provides
  @Singleton
  fun provideBearerSource(
    surfaces: SurfaceBackend,
    sessions: Provider<SessionManager>,
  ): BearerSource = SwitchedBearerSource(surfaces = surfaces, session = sessions::get)

  @Provides
  @Singleton
  fun provideAuthorized(source: BearerSource): Authorized = Authorized(source)

  @Provides
  @Singleton
  fun provideDisplayNames(@ApplicationContext context: Context): DisplayNames =
    DataStoreDisplayNames(context.accountDataStore)

  @Provides
  @Singleton
  fun provideAuthServiceAccount(
    api: UserApi,
    tokens: AuthServiceTokens,
    sessions: SessionManager,
    authorized: Authorized,
    names: DisplayNames,
  ): AuthServiceAccount = AuthServiceAccount(
    api = api,
    tokens = tokens,
    sessions = sessions,
    authorized = authorized,
    names = names,
  )

  // What the app is given: the account as the remote config has it, on or off
  @Provides
  @Singleton
  fun provideAccount(
    surfaces: SurfaceBackend,
    account: Provider<AuthServiceAccount>,
  ): Account = SwitchedAccount(surfaces = surfaces, account = account::get)
}
