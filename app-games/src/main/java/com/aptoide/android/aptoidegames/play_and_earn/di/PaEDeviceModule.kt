package com.aptoide.android.aptoidegames.play_and_earn.di

import com.aptoide.android.aptoidegames.play_and_earn.domain.DeviceRiskReporter
import com.aptoide.android.aptoidegames.play_and_earn.domain.integrity.PaEIntegrityTokens
import com.aptoide.android.aptoidegames.play_and_earn.domain.integrity.PlayIntegrityTokens
import com.aptoide.android.aptoidegames.play_and_earn.domain.risk.PaEDeviceReport
import com.aptoide.android.aptoidegames.play_and_earn.domain.risk.PaERiskReporter
import com.aptoide.android.aptoidegames.play_and_earn.domain.sessions.NetworkStatePaEVpnCheck
import com.aptoide.android.aptoidegames.play_and_earn.domain.sessions.PaEVpnCheck
import com.aptoide.android.aptoidegames.play_and_earn.presentation.analytics.PaEDeviceRiskReporter
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
interface PaEDeviceModule {

  @Binds
  fun bindDeviceRiskReporter(reporter: PaEDeviceRiskReporter): DeviceRiskReporter

  @Binds
  fun bindDeviceReport(reporter: PaERiskReporter): PaEDeviceReport

  @Binds
  fun bindIntegrityTokens(tokens: PlayIntegrityTokens): PaEIntegrityTokens

  @Binds
  fun bindVpnCheck(check: NetworkStatePaEVpnCheck): PaEVpnCheck
}
