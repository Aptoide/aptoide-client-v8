package com.aptoide.android.aptoidegames.play_and_earn.domain.sessions

import com.aptoide.android.aptoidegames.device_info.PaENetworkState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject

/** What the phone says about a VPN right now (AND-1007). */
enum class PaEVpnCheckResult {
  OFF,
  STILL_ON,

  /** The phone could not say: neither on nor off, so nothing is sent on its word. */
  UNKNOWN,
}

/**
 * Asks the phone, not the backend, whether a VPN is on (AND-1007, T8): the same reading the
 * `X-PaE-Vpn` header carries on every Play & Earn call, from which the backend's
 * VPN_NOT_ALLOWED comes. No backend request can re-check a refusal without a side effect, so
 * "Try again" asks here first and sends nothing while the VPN is still on.
 */
fun interface PaEVpnCheck {
  suspend fun check(): PaEVpnCheckResult
}

class NetworkStatePaEVpnCheck @Inject constructor(
  private val networkState: PaENetworkState,
) : PaEVpnCheck {

  // Two system calls: cheap, but not for the main thread.
  override suspend fun check(): PaEVpnCheckResult = withContext(Dispatchers.Default) {
    when (networkState.read().vpnActive) {
      false -> PaEVpnCheckResult.OFF
      true -> PaEVpnCheckResult.STILL_ON
      null -> PaEVpnCheckResult.UNKNOWN
    }
  }
}
