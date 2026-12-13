package cm.aptoide.pt.feature_editorial.di

import cm.aptoide.pt.aptoide_network.di.BackendOverride
import cm.aptoide.pt.feature_editorial.data.EditorialRepository
import dagger.BindsOptionalOf
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

/**
 * The repository a build may replace. One that binds nothing here keeps the v7
 * implementation - see [RepositoryModule].
 */
@Module
@InstallIn(SingletonComponent::class)
internal interface BackendOverrideModule {

  @BindsOptionalOf
  @BackendOverride
  fun editorialRepository(): EditorialRepository
}
