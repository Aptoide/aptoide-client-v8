package com.aptoide.android.aptoidegames.newservices.di

import cm.aptoide.pt.feature_editorial.data.ArticleCommentWriter
import dagger.BindsOptionalOf
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

/**
 * Writing under an article, which a build may bind: only where there is an account to sign
 * a comment with. One that binds none, as the Play build, shows what others wrote.
 */
@Module
@InstallIn(SingletonComponent::class)
internal interface CommentWritingBindingsModule {

  @BindsOptionalOf
  fun articleCommentWriter(): ArticleCommentWriter
}
