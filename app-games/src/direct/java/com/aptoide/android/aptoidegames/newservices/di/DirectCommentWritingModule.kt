package com.aptoide.android.aptoidegames.newservices.di

import cm.aptoide.pt.feature_account.domain.Authorized
import cm.aptoide.pt.feature_editorial.data.ArticleCommentWriter
import cm.aptoide.pt.feature_editorial.data.deviceapi.DeviceApiEditorialDataSource
import com.aptoide.android.aptoidegames.account.AccountGate
import com.aptoide.android.aptoidegames.newservices.SurfaceBackend
import com.aptoide.android.aptoidegames.newservices.SwitchedCommentWriter
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Provider
import javax.inject.Singleton

/** Writing under an article in the direct builds, Aptoide Games and Vanilla alike. */
@Module
@InstallIn(SingletonComponent::class)
internal object DirectCommentWritingModule {

  @Provides
  @Singleton
  fun provideArticleCommentWriter(
    surfaces: SurfaceBackend,
    gate: AccountGate,
    authorized: Authorized,
    editorial: Provider<DeviceApiEditorialDataSource>,
  ): ArticleCommentWriter = SwitchedCommentWriter(
    surfaces = surfaces,
    gate = gate,
    authorized = authorized,
    editorial = editorial::get,
  )
}
