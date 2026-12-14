package cm.aptoide.pt.feature_updates.di

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStore
import androidx.room.Room
import cm.aptoide.pt.aptoide_network.di.BackendOverride
import cm.aptoide.pt.aptoide_network.di.RetrofitV7
import cm.aptoide.pt.aptoide_network.di.V7Backend
import cm.aptoide.pt.feature_apps.data.AppsListMapper
import cm.aptoide.pt.feature_updates.data.AptoideUpdatesRepository
import cm.aptoide.pt.feature_updates.data.StoreNameProvider
import cm.aptoide.pt.feature_updates.data.UpdatesRepository
import cm.aptoide.pt.feature_updates.data.database.AppUpdateDao
import cm.aptoide.pt.feature_updates.data.database.UpdatesDatabase
import cm.aptoide.pt.feature_updates.data.deviceapi.DeviceApiAppUpdateDao
import cm.aptoide.pt.feature_updates.data.deviceapi.DeviceApiUpdatesDatabase
import cm.aptoide.pt.feature_updates.data.network.UpdatesApi
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.Dispatchers
import retrofit2.Retrofit
import java.util.Optional
import javax.inject.Provider
import javax.inject.Qualifier
import javax.inject.Singleton

val Context.updatesPreferencesDataStore: DataStore<Preferences> by preferencesDataStore(
  name = "updatesPreferences"
)

@Module
@InstallIn(SingletonComponent::class)
internal object RepositoryModule {

  @Provides
  @Singleton
  fun providesUpdatesRepository(
    @BackendOverride override: Optional<UpdatesRepository>,
    @V7Backend v7: Provider<UpdatesRepository>,
  ): UpdatesRepository = override.orElseGet { v7.get() }

  @Provides
  @Singleton
  @V7Backend
  fun providesV7UpdatesRepository(
    @RetrofitV7 retrofitV7: Retrofit,
    storeNameProvider: StoreNameProvider,
    appUpdateDao: AppUpdateDao,
    mapper: AppsListMapper,
  ): UpdatesRepository = AptoideUpdatesRepository(
    appUpdateDao = appUpdateDao,
    updatesApi = retrofitV7.create(UpdatesApi::class.java),
    storeNameProvider = storeNameProvider,
    mapper = mapper,
    dispatcher = Dispatchers.IO,
  )

  @Singleton
  @Provides
  fun provideAppUpdateDao(database: UpdatesDatabase): AppUpdateDao = database.appUpdateDao()

  @Singleton
  @Provides
  fun provideUpdatesDatabase(@ApplicationContext appContext: Context): UpdatesDatabase = Room
    .databaseBuilder(appContext, UpdatesDatabase::class.java, "aptoide_updates.db")
    .build()

  // Opened only by a build that reads its updates from the new services
  @Singleton
  @Provides
  fun provideDeviceApiAppUpdateDao(database: DeviceApiUpdatesDatabase): DeviceApiAppUpdateDao =
    database.appUpdateDao()

  @Singleton
  @Provides
  fun provideDeviceApiUpdatesDatabase(
    @ApplicationContext appContext: Context,
  ): DeviceApiUpdatesDatabase = Room
    .databaseBuilder(
      appContext,
      DeviceApiUpdatesDatabase::class.java,
      DeviceApiUpdatesDatabase.FILE_NAME,
    )
    // Nothing here that the next check does not bring back
    .fallbackToDestructiveMigration(dropAllTables = true)
    .build()

  @Singleton
  @Provides
  @UpdatesPreferencesDataStore
  fun provideUpdatesPreferencesDataStore(
    @ApplicationContext appContext: Context,
  ): DataStore<Preferences> {
    return appContext.updatesPreferencesDataStore
  }
}

@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class PrioritizedPackagesFilter

@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class UpdatesPreferencesDataStore
