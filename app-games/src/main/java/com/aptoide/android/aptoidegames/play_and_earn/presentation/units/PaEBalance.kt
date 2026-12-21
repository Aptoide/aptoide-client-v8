package com.aptoide.android.aptoidegames.play_and_earn.presentation.units

import cm.aptoide.pt.aptoide_network.play_and_earn.PaERefusalCode
import cm.aptoide.pt.aptoide_network.play_and_earn.toPaERefusal
import com.aptoide.android.aptoidegames.play_and_earn.domain.sessions.PaEVpnCheck
import com.aptoide.android.aptoidegames.play_and_earn.domain.sessions.PaEVpnCheckResult
import retrofit2.HttpException
import kotlin.coroutines.cancellation.CancellationException

/** The signed-in user's units balance, as the hub and the top bar chip read it (AND-1011). */
sealed interface PaEBalance {
  /** Nobody signed in. */
  data object Guest : PaEBalance

  data object Loading : PaEBalance

  /** The balance could not be read; it can be asked again. */
  data object Failed : PaEBalance

  /** The backend refused to give the balance, for [code] (AND-1026). */
  data class Refused(val code: PaERefusalCode) : PaEBalance

  data class Loaded(val units: Long) : PaEBalance
}

/**
 * Why a balance request was refused, if it was (AND-1007, AND-1026): the Play & Earn code, or
 * [PaERefusalCode.VPN_NOT_ALLOWED] when the wallet service refused it (403, no code of ours)
 * while the phone reports a VPN. That service answers a VPN with a plain 403; if the VPN was not
 * the reason, Try again with it off asks again and shows the real error. Null for any other
 * failure.
 */
suspend fun Throwable.paeBalanceRefusalCode(vpnCheck: PaEVpnCheck): PaERefusalCode? {
  toPaERefusal()?.let { return it.code }
  if ((this as? HttpException)?.code() != 403) return null
  return PaERefusalCode.VPN_NOT_ALLOWED.takeIf { vpnCheck.stillOn() }
}

/** Whether the phone reports a VPN; a failed check is a no. Cancellation is not swallowed. */
private suspend fun PaEVpnCheck.stillOn(): Boolean = try {
  check() == PaEVpnCheckResult.STILL_ON
} catch (e: CancellationException) {
  throw e
} catch (e: Exception) {
  false
}
