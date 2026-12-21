package cm.aptoide.pt.play_and_earn.sessions.di

import cm.aptoide.pt.aptoide_network.data.network.PlayAndEarnIdInterceptor
import cm.aptoide.pt.aptoide_network.di.RawOkHttp
import cm.aptoide.pt.aptoide_network.di.RewardsDomain
import cm.aptoide.pt.environment_info.DeviceIdProvider
import cm.aptoide.pt.exception_handler.ExceptionHandler
import cm.aptoide.pt.play_and_earn.sessions.data.AccountStatusApi
import cm.aptoide.pt.play_and_earn.sessions.data.DefaultPaEAccountStatusRepository
import cm.aptoide.pt.play_and_earn.sessions.data.DefaultPaEHistoryRepository
import cm.aptoide.pt.play_and_earn.sessions.data.DefaultPaEInstallsRepository
import cm.aptoide.pt.play_and_earn.sessions.data.DefaultPaERiskSignalsRepository
import cm.aptoide.pt.play_and_earn.sessions.data.DefaultPaESessionsRepository
import cm.aptoide.pt.play_and_earn.sessions.data.InstallsApi
import cm.aptoide.pt.play_and_earn.sessions.data.PaEAccountStatusRepository
import cm.aptoide.pt.play_and_earn.sessions.data.PaEHistoryApi
import cm.aptoide.pt.play_and_earn.sessions.data.PaEHistoryRepository
import cm.aptoide.pt.play_and_earn.sessions.data.PaEInstallsRepository
import cm.aptoide.pt.play_and_earn.sessions.data.PaERiskSignalsRepository
import cm.aptoide.pt.play_and_earn.sessions.data.PaESessionsRepository
import cm.aptoide.pt.play_and_earn.sessions.data.RiskSignalsApi
import cm.aptoide.pt.play_and_earn.sessions.data.SessionsApi
import cm.aptoide.pt.wallet.authorization.data.WalletAuthInterceptor
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.Dispatchers
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import javax.inject.Qualifier
import javax.inject.Singleton

@Qualifier
@Retention(AnnotationRetention.BINARY)
internal annotation class PaESessionsRetrofit

@Module
@InstallIn(SingletonComponent::class)
internal object RepositoryModule {

  // The sessions, the account status (AND-951), the installs (AND-954) and the device report
  // (AND-960) share one
  // authenticated client: the same rewards host, the same wallet JWT and Play & Earn id.
  @Provides
  @Singleton
  @PaESessionsRetrofit
  fun providePaESessionsRetrofit(
    @RawOkHttp okHttpClient: OkHttpClient,
    @RewardsDomain apiChainCatappultDomain: String,
    walletAuthInterceptor: WalletAuthInterceptor,
    playAndEarnIdInterceptor: PlayAndEarnIdInterceptor
  ): Retrofit {
    val client = okHttpClient.newBuilder()
      .addInterceptor(walletAuthInterceptor)
      .addInterceptor(playAndEarnIdInterceptor)
      .build()

    return Retrofit.Builder()
      .client(client)
      .baseUrl(apiChainCatappultDomain)
      .addConverterFactory(GsonConverterFactory.create())
      .build()
  }

  @Provides
  @Singleton
  fun providePaESessionsApi(@PaESessionsRetrofit retrofit: Retrofit): SessionsApi =
    retrofit.create(SessionsApi::class.java)

  @Provides
  @Singleton
  fun provideAccountStatusApi(@PaESessionsRetrofit retrofit: Retrofit): AccountStatusApi =
    retrofit.create(AccountStatusApi::class.java)

  @Provides
  @Singleton
  fun providePaEHistoryApi(@PaESessionsRetrofit retrofit: Retrofit): PaEHistoryApi =
    retrofit.create(PaEHistoryApi::class.java)

  @Provides
  @Singleton
  fun providePaEHistoryRepository(historyApi: PaEHistoryApi): PaEHistoryRepository =
    DefaultPaEHistoryRepository(api = historyApi, dispatcher = Dispatchers.IO)

  @Provides
  @Singleton
  fun provideInstallsApi(@PaESessionsRetrofit retrofit: Retrofit): InstallsApi =
    retrofit.create(InstallsApi::class.java)

  @Provides
  @Singleton
  fun provideRiskSignalsApi(@PaESessionsRetrofit retrofit: Retrofit): RiskSignalsApi =
    retrofit.create(RiskSignalsApi::class.java)

  @Provides
  @Singleton
  fun providePaERiskSignalsRepository(
    riskSignalsApi: RiskSignalsApi,
    exceptionHandler: ExceptionHandler,
  ): PaERiskSignalsRepository = DefaultPaERiskSignalsRepository(
    api = riskSignalsApi,
    dispatcher = Dispatchers.IO,
    exceptionHandler = exceptionHandler,
  )

  @Provides
  @Singleton
  fun providePaEInstallsRepository(
    installsApi: InstallsApi,
    exceptionHandler: ExceptionHandler,
  ): PaEInstallsRepository = DefaultPaEInstallsRepository(
    api = installsApi,
    dispatcher = Dispatchers.IO,
    exceptionHandler = exceptionHandler,
  )

  @Provides
  @Singleton
  fun providePaEAccountStatusRepository(
    accountStatusApi: AccountStatusApi,
  ): PaEAccountStatusRepository = DefaultPaEAccountStatusRepository(
    api = accountStatusApi,
    dispatcher = Dispatchers.IO,
  )

  @Provides
  @Singleton
  fun providePaESessionsRepository(
    sessionsApi: SessionsApi,
    deviceIdProvider: DeviceIdProvider,
    exceptionHandler: ExceptionHandler
  ): PaESessionsRepository = DefaultPaESessionsRepository(
    sessionsApi = sessionsApi,
    deviceIdProvider = deviceIdProvider,
    dispatcher = Dispatchers.IO,
    exceptionHandler = exceptionHandler
  )
}
