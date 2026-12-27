package com.aptoide.android.aptoidegames.play_and_earn.presentation.sign_in

import cm.aptoide.pt.test.gherkin.scenario
import com.aptoide.android.aptoidegames.R
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import java.math.BigDecimal
import java.util.Locale

// AND-1035: the titles a guest reads before signing in, in each arm of the money test.
internal class PaESignInTitleTest {

  private val phoneLocale = Locale.getDefault()

  @BeforeEach
  fun `use an English phone`() = Locale.setDefault(Locale.US)

  @AfterEach
  fun `restore the locale`() = Locale.setDefault(phoneLocale)

  @Test
  fun `The sign-in title names the reward in the money arm only`() = scenario {
    m Given "a reward of five dollars"
    val reward = BigDecimal("5.00")

    m When "the title is made in each arm"
    val units = paESignInTitle(arm = "units", reward = reward)
    val money = paESignInTitle(arm = "money", reward = reward)

    m Then "it is today's title, or the one with the amount"
    assertEquals(PaESignInTitle(R.string.play_and_earn_level_up_rewards_title), units)
    assertEquals(PaESignInTitle(R.string.play_and_earn_sign_in_earn_amount_title, "$5"), money)
  }

  @Test
  fun `A game's sign-in title names what the game pays in the money arm only`() = scenario {
    m Given "a game that pays up to 3.50 dollars"
    val amount = BigDecimal("3.50")

    m When "the title is made in each arm"
    val units = paEInstallSignInTitle(arm = "units", gameAmount = amount)
    val money = paEInstallSignInTitle(arm = "money", gameAmount = amount)

    m Then "it is today's title, or the one with the game's amount"
    assertEquals(PaESignInTitle(R.string.play_and_earn_install_sign_in_title), units)
    assertEquals(
      PaESignInTitle(R.string.play_and_earn_install_sign_in_earn_up_to_title, "$3.50"),
      money
    )
  }

  @Test
  fun `A game whose amount is not known keeps today's title in both arms`() = scenario {
    m Given "no amount, and amounts that would read as no money"
    val amounts = listOf(null, BigDecimal.ZERO, BigDecimal("0.004"))

    m When "the title is made in each arm"
    val titles = amounts.flatMap { amount ->
      listOf("units", "money").map { paEInstallSignInTitle(arm = it, gameAmount = amount) }
    }

    m Then "it is today's title"
    val today = PaESignInTitle(R.string.play_and_earn_install_sign_in_title)
    assertEquals(List(titles.size) { today }, titles)
  }
}
