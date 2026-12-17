package com.aptoide.android.aptoidegames.play_and_earn.presentation.app_view

import androidx.compose.runtime.Composable
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import cm.aptoide.pt.aptoide_network.play_and_earn.PaERefusalCode
import cm.aptoide.pt.campaigns.domain.PaEAttribution
import cm.aptoide.pt.campaigns.domain.PaEAttributionStatus
import cm.aptoide.pt.extensions.runPreviewable
import cm.aptoide.pt.wallet.datastore.WalletCoreDataSource
import com.aptoide.android.aptoidegames.play_and_earn.data.PaEInstallFacts
import com.aptoide.android.aptoidegames.play_and_earn.presentation.analytics.PaEAnalytics
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

/**
 * Tells the analytics what the game's Rewards tab shows (AND-1000), with what this app knows of
 * the game's install, and the first time it sees that install confirmed by the MMP. Analytics
 * only: it decides nothing of what the tab shows.
 */
class PaERewardsFunnel internal constructor(
  private val facts: PaEInstallFacts,
  private val walletAddress: suspend () -> String?,
  private val nowMillis: () -> Long,
  private val stateShown: (packageName: String, shown: PaERewardsShown) -> Unit,
  private val installConfirmed: (packageName: String, shown: PaERewardsShown) -> Unit,
) {

  @Inject
  constructor(
    facts: PaEInstallFacts,
    walletCoreDataSource: WalletCoreDataSource,
    analytics: PaEAnalytics,
  ) : this(
    facts = facts,
    walletAddress = walletCoreDataSource::getCurrentWalletAddress,
    nowMillis = { System.currentTimeMillis() },
    stateShown = analytics::sendPaERewardsStateShown,
    installConfirmed = analytics::sendPaEInstallConfirmed,
  )

  suspend fun shown(
    packageName: String,
    attribution: PaEAttribution?,
    isInstalled: Boolean,
    refusal: PaERefusalCode?,
  ) {
    val owner = walletAddress()?.takeUnless { it.isBlank() }
    val fact = owner?.let { facts.get(packageName, it) }
    val shown = paeRewardsShown(attribution, isInstalled, refusal, fact, nowMillis())
    stateShown(packageName, shown)
    if (owner != null && isInstalled && attribution?.status in CONFIRMED) {
      facts.confirmed(packageName, owner)?.let { installConfirmed(packageName, shown) }
    }
  }

  private companion object {
    val CONFIRMED = setOf(PaEAttributionStatus.ACTIVE, PaEAttributionStatus.COMPLETED)
  }
}

@HiltViewModel
class PaERewardsFunnelViewModel @Inject constructor(
  val funnel: PaERewardsFunnel,
) : ViewModel()

/** Null in previews: nothing is told from them. */
@Composable
fun rememberPaERewardsFunnel(): PaERewardsFunnel? = runPreviewable(
  preview = { null },
  real = { hiltViewModel<PaERewardsFunnelViewModel>().funnel },
)
