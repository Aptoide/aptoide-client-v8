package com.aptoide.android.aptoidegames.account

import cm.aptoide.pt.test.gherkin.scenario
import com.aptoide.android.aptoidegames.play_and_earn.domain.UserInfo
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

/**
 * What the top of Settings shows about who is signed in. Two sign-ins live there: the wallet
 * of Play & Earn, by Google, and the Aptoide account, by email.
 */
internal class SettingsAccountSectionTest {

  private val wallet = UserInfo(name = "Maria", email = "maria@gmail.example")
  private val signedIn = AccountUiState.SignedIn("maria@example.com")

  @Test
  fun `Where there is no account, Settings is what it was`() = scenario {
    m Given "no Aptoide account here, with and without a wallet and Play & Earn"

    m When "the section is decided for each"
    val sections = listOf(
      settingsAccountSection(null, AccountUiState.Unavailable, showsPlayAndEarn = false),
      settingsAccountSection(null, AccountUiState.Unavailable, showsPlayAndEarn = true),
      settingsAccountSection(wallet, AccountUiState.Unavailable, showsPlayAndEarn = true),
    )

    // The Play build, and every build while the key is off, must draw exactly today's screen
    m Then "nothing, the Play & Earn card to its own sign-in, and the wallet with a sign out"
    assertEquals(
      listOf(
        SettingsAccountSection(),
        SettingsAccountSection(invite = SettingsInvite.PLAY_AND_EARN),
        SettingsAccountSection(wallet = wallet, canSignOut = true),
      ),
      sections,
    )
  }

  @Test
  fun `For someone with a wallet, Play & Earn being shown or not changes nothing`() = scenario {
    m Given "a wallet signed in, under each state of the account"
    val accounts = listOf(AccountUiState.Unavailable, AccountUiState.SignedOut, signedIn)

    m When "the section is decided with Play & Earn hidden, and with it shown"
    val hidden = accounts.map { settingsAccountSection(wallet, it, showsPlayAndEarn = false) }
    val shown = accounts.map { settingsAccountSection(wallet, it, showsPlayAndEarn = true) }

    // The card of Play & Earn is for whoever has no wallet yet
    m Then "they are the same: the wallet, the email offer or the address, and never a card"
    assertEquals(shown, hidden)
    assertEquals(
      listOf(
        SettingsAccountSection(wallet = wallet, canSignOut = true),
        SettingsAccountSection(wallet = wallet, offersEmailSignIn = true, canSignOut = true),
        SettingsAccountSection(
          wallet = wallet,
          accountEmail = "maria@example.com",
          managesAccount = true,
          canSignOut = true,
        ),
      ),
      hidden,
    )
  }

  @Test
  fun `Signed out of both, one card leads to the one sign-in screen`() = scenario {
    m Given "an account that is there, and nobody signed in to anything"

    m When "the section is decided where Play & Earn is shown, and where it is not"
    val withPlayAndEarn =
      settingsAccountSection(null, AccountUiState.SignedOut, showsPlayAndEarn = true)
    val without = settingsAccountSection(null, AccountUiState.SignedOut, showsPlayAndEarn = false)

    m Then "the first keeps the Play & Earn card, the second has a plain one"
    m And "both lead to the sign-in screen of the account, and there is nobody to sign out"
    assertEquals(
      SettingsAccountSection(invite = SettingsInvite.PLAY_AND_EARN, inviteOpensAccount = true),
      withPlayAndEarn,
    )
    assertEquals(
      SettingsAccountSection(invite = SettingsInvite.SIGN_IN, inviteOpensAccount = true),
      without,
    )
  }

  @Test
  fun `With the wallet alone, the email sign-in is offered beside it`() = scenario {
    m Given "someone signed in to the wallet and not to the account"

    m When "the section is decided"
    val section = settingsAccountSection(wallet, AccountUiState.SignedOut, showsPlayAndEarn = true)

    m Then "the wallet is shown, with a way to sign in by email and a sign out"
    assertEquals(
      SettingsAccountSection(wallet = wallet, offersEmailSignIn = true, canSignOut = true),
      section,
    )
  }

  @Test
  fun `With the account alone, its address is shown, and Play & Earn still invites`() = scenario {
    m Given "someone signed in to the account and not to the wallet"

    m When "the section is decided where Play & Earn is shown, and where it is not"
    val withPlayAndEarn = settingsAccountSection(null, signedIn, showsPlayAndEarn = true)
    val without = settingsAccountSection(null, signedIn, showsPlayAndEarn = false)

    m Then "both show the address, what an account can do and a sign out"
    m And "the first keeps the Play & Earn card, to the sign-in of the wallet"
    assertEquals(
      SettingsAccountSection(
        accountEmail = "maria@example.com",
        invite = SettingsInvite.PLAY_AND_EARN,
        managesAccount = true,
        canSignOut = true,
      ),
      withPlayAndEarn,
    )
    assertEquals(
      SettingsAccountSection(
        accountEmail = "maria@example.com",
        managesAccount = true,
        canSignOut = true,
      ),
      without,
    )
  }

  @Test
  fun `With both, the wallet and the address of the account are shown`() = scenario {
    m Given "someone signed in to both"

    m When "the section is decided"
    val section = settingsAccountSection(wallet, signedIn, showsPlayAndEarn = true)

    m Then "the wallet, the address, what an account can do and one sign out for both"
    assertEquals(
      SettingsAccountSection(
        wallet = wallet,
        accountEmail = "maria@example.com",
        managesAccount = true,
        canSignOut = true,
      ),
      section,
    )
  }
}
