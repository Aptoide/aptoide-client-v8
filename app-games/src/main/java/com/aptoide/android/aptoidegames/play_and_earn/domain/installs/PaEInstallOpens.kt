package com.aptoide.android.aptoidegames.play_and_earn.domain.installs

import cm.aptoide.pt.wallet.datastore.WalletCoreDataSource
import com.aptoide.android.aptoidegames.play_and_earn.data.PaEInstallFacts
import javax.inject.Inject

/**
 * Keeps the proof that a game was opened from Play & Earn (AND-1005, decision T7): a launch from
 * our Play or Open button, or a play session started for the game. The Rewards tab reads it to
 * tell "waiting on you" from "waiting on the game". No permission is involved: a game opened
 * from the phone's launcher leaves no proof, and the install stage rule allows for that.
 */
class PaEInstallOpens internal constructor(
  private val facts: PaEInstallFacts?,
  private val walletAddress: suspend () -> String?,
) {

  @Inject
  constructor(
    facts: PaEInstallFacts,
    walletCoreDataSource: WalletCoreDataSource,
  ) : this(facts = facts, walletAddress = walletCoreDataSource::getCurrentWalletAddress)

  /** [packageName] was opened now; nothing without an account or an install of ours. */
  suspend fun opened(packageName: String) {
    val owner = walletAddress()?.takeUnless { it.isBlank() } ?: return
    facts?.markOpened(packageName, owner)
  }

  companion object {
    /** Keeps nothing: for the classes built by hand in tests. */
    internal val None = PaEInstallOpens(facts = null, walletAddress = { null })
  }
}
