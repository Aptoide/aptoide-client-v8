package cm.aptoide.pt.feature_home.di

import cm.aptoide.pt.aptoide_network.di.V7Backend
import cm.aptoide.pt.aptoide_network.domain.UrlsCacheInitializer
import cm.aptoide.pt.feature_editorial.data.EditorialRepository
import cm.aptoide.pt.feature_home.data.WidgetsRepository
import cm.aptoide.pt.feature_home.domain.AptoideUrlsCacheInitializer
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
internal object UseCaseModule {

  @Provides
  @Singleton
  fun providesUrlsCacheInitializer(
    widgetsRepository: WidgetsRepository,
    // The rows of the v7 home are v7's, whatever a build reads its other articles from
    @V7Backend articlesRepository: EditorialRepository
  ): UrlsCacheInitializer = AptoideUrlsCacheInitializer(
    widgetsRepository = widgetsRepository,
    articlesRepository = articlesRepository
  )
}
