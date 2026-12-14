package com.aptoide.android.aptoidegames.newservices.di

import cm.aptoide.pt.feature_apps.data.ReviewsRepository
import dagger.BindsOptionalOf
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

/**
 * The reviews of apps, which a build may bind. One that binds none, as the Play build, shows
 * its apps without them.
 */
@Module
@InstallIn(SingletonComponent::class)
internal interface ReviewsBindingsModule {

  @BindsOptionalOf
  fun reviewsRepository(): ReviewsRepository
}
