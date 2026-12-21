package com.aptoide.android.aptoidegames.play_and_earn.presentation.history

import cm.aptoide.pt.play_and_earn.exchange.domain.RedeemType
import cm.aptoide.pt.play_and_earn.sessions.domain.PaEEarned
import cm.aptoide.pt.play_and_earn.sessions.domain.PaEEarnedKind
import cm.aptoide.pt.play_and_earn.sessions.domain.PaERedeemStatus
import cm.aptoide.pt.play_and_earn.sessions.domain.PaERedeemed

/** What an earned row is called (AND-1012). */
sealed interface PaEEarnedTitle {
  /** The first sign-in's reward: the app's own "Welcome bonus", not its mission's title. */
  data object WelcomeBonus : PaEEarnedTitle
  data class Mission(val game: String?, val title: String?) : PaEEarnedTitle
}

fun earnedTitleOf(earned: PaEEarned): PaEEarnedTitle = when (earned.kind) {
  PaEEarnedKind.SIGN_IN_BONUS ->
    PaEEarnedTitle.WelcomeBonus

  PaEEarnedKind.MISSION -> PaEEarnedTitle.Mission(
    game = earned.appName?.takeIf { it.isNotBlank() },
    title = earned.title?.takeIf { it.isNotBlank() },
  )
}

enum class PaERewardName { ROBUX, FREE_FIRE, OTHER }

/** The backend's redeem type (`RedeemType` names); a new one reads as a reward code. */
fun redeemRewardOf(reward: String): PaERewardName =
  when (RedeemType.entries.firstOrNull { it.name == reward }) {
    RedeemType.ROBLOX_ROBUX -> PaERewardName.ROBUX
    RedeemType.FREE_FIRE_DIAMOND -> PaERewardName.FREE_FIRE
    null -> PaERewardName.OTHER
  }

/** "Units returned" is said of a refused redeem whose units came back, and of nothing else. */
fun showsUnitsReturned(redeemed: PaERedeemed): Boolean =
  redeemed.status == PaERedeemStatus.NOT_APPROVED && redeemed.unitsReturned

/** The colour family of a redeem's state chip. */
enum class PaEStatusTone { DONE, WAITING, REFUSED }

fun statusToneOf(status: PaERedeemStatus): PaEStatusTone = when (status) {
  PaERedeemStatus.SENT -> PaEStatusTone.DONE
  PaERedeemStatus.NOT_APPROVED -> PaEStatusTone.REFUSED
  PaERedeemStatus.REQUESTED, PaERedeemStatus.BEING_CHECKED -> PaEStatusTone.WAITING
}
