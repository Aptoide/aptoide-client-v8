package com.aptoide.android.aptoidegames.newservices.di

import cm.aptoide.pt.aptoide_network.di.BackendOverride
import cm.aptoide.pt.feature_apps.data.AppRepository
import cm.aptoide.pt.feature_apps.data.AppsListRepository
import cm.aptoide.pt.feature_categories.data.CategoriesRepository
import cm.aptoide.pt.feature_editorial.data.EditorialRepository
import cm.aptoide.pt.feature_home.data.HomeSource
import cm.aptoide.pt.feature_search.domain.repository.SearchRepository
import cm.aptoide.pt.feature_updates.data.UpdatesRepository
import com.aptoide.android.aptoidegames.newservices.SwitchedAppRepository
import com.aptoide.android.aptoidegames.newservices.SwitchedAppsListRepository
import com.aptoide.android.aptoidegames.newservices.SwitchedCategoriesRepository
import com.aptoide.android.aptoidegames.newservices.SwitchedEditorialRepository
import com.aptoide.android.aptoidegames.newservices.SwitchedHomeSource
import com.aptoide.android.aptoidegames.newservices.SwitchedSearchRepository
import com.aptoide.android.aptoidegames.newservices.SwitchedUpdatesRepository
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * Backs the repositories of the direct builds, Aptoide Games and Vanilla alike, with the ones
 * that read the new services or v7 as the remote config says, surface by surface. Shared
 * modules declare what can be replaced; the Play build replaces it its own way.
 */
@Module
@InstallIn(SingletonComponent::class)
internal object DirectNewServicesModule {

  @Provides
  @Singleton
  @BackendOverride
  fun provideAppRepository(switched: SwitchedAppRepository): AppRepository = switched

  @Provides
  @Singleton
  @BackendOverride
  fun provideSearchRepository(switched: SwitchedSearchRepository): SearchRepository = switched

  @Provides
  @Singleton
  @BackendOverride
  fun provideAppsListRepository(switched: SwitchedAppsListRepository): AppsListRepository =
    switched

  @Provides
  @Singleton
  @BackendOverride
  fun provideCategoriesRepository(
    switched: SwitchedCategoriesRepository,
  ): CategoriesRepository = switched

  @Provides
  @Singleton
  @BackendOverride
  fun provideUpdatesRepository(switched: SwitchedUpdatesRepository): UpdatesRepository =
    switched

  @Provides
  @Singleton
  @BackendOverride
  fun provideEditorialRepository(
    switched: SwitchedEditorialRepository,
  ): EditorialRepository = switched

  @Provides
  @Singleton
  @BackendOverride
  fun provideHomeSource(switched: SwitchedHomeSource): HomeSource = switched
}
