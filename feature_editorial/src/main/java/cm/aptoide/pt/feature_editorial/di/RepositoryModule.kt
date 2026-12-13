package cm.aptoide.pt.feature_editorial.di

import cm.aptoide.pt.aptoide_network.di.BackendOverride
import cm.aptoide.pt.aptoide_network.di.RetrofitV7ActionItem
import cm.aptoide.pt.aptoide_network.di.StoreName
import cm.aptoide.pt.aptoide_network.di.V7Backend
import cm.aptoide.pt.feature_apps.data.AppMapper
import cm.aptoide.pt.feature_editorial.data.AptoideEditorialRepository
import cm.aptoide.pt.feature_editorial.data.EditorialRepository
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import retrofit2.Retrofit
import java.util.Optional
import javax.inject.Provider
import javax.inject.Qualifier
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
internal object RepositoryModule {

  @Provides
  @Singleton
  fun providesEditorialRepository(
    @BackendOverride override: Optional<EditorialRepository>,
    @V7Backend v7: Provider<EditorialRepository>,
  ): EditorialRepository = override.orElseGet { v7.get() }

  @Provides
  @Singleton
  @V7Backend
  fun providesV7EditorialRepository(
    mapper: AppMapper,
    @RetrofitV7ActionItem retrofit: Retrofit,
    @StoreName storeName: String,
  ): EditorialRepository = AptoideEditorialRepository(
    mapper = mapper,
    editorialRemoteDataSource = retrofit.create(AptoideEditorialRepository.Retrofit::class.java),
    storeName = storeName
  )
}

@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class DefaultEditorialUrl
