package com.aptoide.android.aptoidegames.account

import com.aptoide.android.aptoidegames.play_and_earn.domain.UserInfo

/** The card that invites whoever is signed out. */
internal enum class SettingsInvite {
  /** The card of Play & Earn, as Settings always had it. */
  PLAY_AND_EARN,

  /** A plain card to sign in, where Play & Earn is not shown. */
  SIGN_IN,
}

/**
 * What the top of Settings shows about who is signed in.
 *
 * @property wallet the wallet of Play & Earn that is signed in, by Google.
 * @property accountEmail the address of the Aptoide account that is signed in.
 * @property invite the card shown to whoever could still sign in to something.
 * @property inviteOpensAccount whether that card leads to the sign-in screen of the account,
 *   and not to the one of the wallet.
 * @property offersEmailSignIn whether a way to sign in by email is shown beside the wallet.
 * @property managesAccount whether the display name and the deletion of the account are
 *   offered.
 * @property canSignOut whether there is anything to sign out of. One sign out ends both.
 */
internal data class SettingsAccountSection(
  val wallet: UserInfo? = null,
  val accountEmail: String? = null,
  val invite: SettingsInvite? = null,
  val inviteOpensAccount: Boolean = false,
  val offersEmailSignIn: Boolean = false,
  val managesAccount: Boolean = false,
  val canSignOut: Boolean = false,
)

/**
 * Decides the top of Settings from the two sign-ins that live there. Where there is no
 * Aptoide account ([AccountUiState.Unavailable]) the answer is what Settings showed before
 * there was one.
 */
internal fun settingsAccountSection(
  wallet: UserInfo?,
  account: AccountUiState,
  showsPlayAndEarn: Boolean,
): SettingsAccountSection {
  val playAndEarnInvite = SettingsInvite.PLAY_AND_EARN.takeIf { wallet == null && showsPlayAndEarn }
  return when (account) {
    AccountUiState.Unavailable -> SettingsAccountSection(
      wallet = wallet,
      invite = playAndEarnInvite,
      canSignOut = wallet != null,
    )

    AccountUiState.SignedOut -> SettingsAccountSection(
      wallet = wallet,
      invite = playAndEarnInvite ?: SettingsInvite.SIGN_IN.takeIf { wallet == null },
      inviteOpensAccount = wallet == null,
      offersEmailSignIn = wallet != null,
      canSignOut = wallet != null,
    )

    is AccountUiState.SignedIn -> SettingsAccountSection(
      wallet = wallet,
      accountEmail = account.email,
      invite = playAndEarnInvite,
      managesAccount = true,
      canSignOut = true,
    )
  }
}
