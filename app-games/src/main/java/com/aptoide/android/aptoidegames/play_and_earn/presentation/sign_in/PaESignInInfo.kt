package com.aptoide.android.aptoidegames.play_and_earn.presentation.sign_in

import cm.aptoide.pt.campaigns.domain.PaEApp
import cm.aptoide.pt.play_and_earn.exchange.domain.ExchangeRate
import com.aptoide.android.aptoidegames.play_and_earn.domain.PaEPendingInstallHolder.PendingInstall
import com.aptoide.android.aptoidegames.play_and_earn.presentation.app_view.paeMoneyShown
import com.aptoide.android.aptoidegames.play_and_earn.presentation.rewards.hub.paEGuestBonus
import com.aptoide.android.aptoidegames.play_and_earn.presentation.units.PaEUnitsPerMoney
import com.aptoide.android.aptoidegames.play_and_earn.presentation.units.PaEValue
import com.aptoide.android.aptoidegames.play_and_earn.presentation.units.unitsPerMoney
import com.aptoide.android.aptoidegames.play_and_earn.presentation.units.unitsToMoney
import java.math.BigDecimal

/** The three sign-in screens (AND-1039): they differ in their sentence and in what they name. */
internal enum class PaESignInVariant {
  /** From Settings and from the Play button of a game's page. */
  START,

  /** Before the install of a game that pays: it names the game. */
  INSTALL,

  /** From the welcome bonus: it names the bonus. */
  BONUS,
}

/**
 * A game of the sign-in screen's row.
 *
 * @property name the game's name, for a screen reader: the row shows icons only.
 * @property amount what the game pays at most, in money; null when not known: no badge.
 */
internal data class PaESignInGame(
  val packageName: String,
  val name: String,
  val icon: String?,
  val amount: BigDecimal?,
)

/** The sentence above the Google button. */
internal sealed interface PaESignInBody {
  /** The Rewards screen's sentence, with the rate when there is one. */
  data class Rewards(val unitsPerMoney: PaEUnitsPerMoney?) : PaESignInBody

  /** "To earn rewards with {game}…"; the general one without a name. */
  data class Install(val appName: String?) : PaESignInBody

  /** "Sign in so we know where to send your {bonus}.", as today. */
  data object Bonus : PaESignInBody
}

/**
 * What the `prizes` arm of the sign-in screen test shows (AND-1039).
 *
 * @property games the games of the row: the one being installed first, then the list's.
 * @property showGamesRow whether the row has a place on the screen: while it has a game, or
 *   the list is still loading. The rate is not waited for by name: it cannot be told apart
 *   from no rate, and it is kept for the process, so it is rarely the last to arrive. False
 *   once the list ended with no game to show.
 * @property bonus the welcome bonus chip; null for no chip.
 */
internal data class PaESignInInfo(
  val games: List<PaESignInGame>,
  val showGamesRow: Boolean,
  val bonus: PaEValue?,
  val body: PaESignInBody,
)

/**
 * The `prizes` sign-in screen of [variant].
 *
 * No money is shown without a [rate], so the list's games, which pay in units, are shown only
 * with one. The game being installed is shown either way: its amount, when known, was worked
 * out where the install was asked for.
 *
 * @param apps the games that pay, in the order to show them; null while they load, empty when
 *   there is none or they could not be read.
 * @param pending the install the guest asked for: shown on [PaESignInVariant.INSTALL] only.
 * @param bonusUnits the welcome bonus on offer; null when there is none (not loaded, claimed
 *   or refused).
 */
internal fun paESignInInfo(
  variant: PaESignInVariant,
  apps: List<PaEApp>?,
  pending: PendingInstall?,
  bonusUnits: Int?,
  rate: ExchangeRate?,
): PaESignInInfo {
  val installing = pending?.takeIf { variant == PaESignInVariant.INSTALL }
  val first = installing?.let {
    PaESignInGame(it.packageName, it.appName, it.icon, paeMoneyShown(it.rewardAmount))
  }
  val listed = apps.orEmpty().mapNotNull { app ->
    paeMoneyShown(unitsToMoney(app.totalPrizes.toLong(), rate))
      ?.let { PaESignInGame(app.packageName, app.name, app.icon, it) }
  }
  val games = (listOfNotNull(first) + listed).distinctBy { it.packageName }.take(MAX_GAMES)

  return PaESignInInfo(
    games = games,
    showGamesRow = games.isNotEmpty() || apps == null,
    // The bonus screen's sentence names the amount; a bonus of nothing is no bonus.
    bonus = paEGuestBonus(bonusUnits?.takeIf { it > 0 }, rate)
      .takeIf { variant != PaESignInVariant.BONUS },
    body = when (variant) {
      PaESignInVariant.START -> PaESignInBody.Rewards(unitsPerMoney(rate))
      PaESignInVariant.INSTALL -> PaESignInBody.Install(installing?.appName)
      PaESignInVariant.BONUS -> PaESignInBody.Bonus
    },
  )
}

private const val MAX_GAMES = 4
