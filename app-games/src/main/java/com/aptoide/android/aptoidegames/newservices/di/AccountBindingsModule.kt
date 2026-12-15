package com.aptoide.android.aptoidegames.newservices.di

import cm.aptoide.pt.feature_account.domain.Account
import cm.aptoide.pt.feature_account.domain.Authorized
import cm.aptoide.pt.feature_account.domain.DisplayNames
import dagger.BindsOptionalOf
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

/**
 * The Aptoide account is bound in the direct source set alone. Every other build resolves
 * each of these to nothing, which the screens read as "there is no account here".
 */
@Module
@InstallIn(SingletonComponent::class)
internal interface AccountBindingsModule {

  @BindsOptionalOf
  fun account(): Account

  @BindsOptionalOf
  fun displayNames(): DisplayNames

  @BindsOptionalOf
  fun authorized(): Authorized
}
