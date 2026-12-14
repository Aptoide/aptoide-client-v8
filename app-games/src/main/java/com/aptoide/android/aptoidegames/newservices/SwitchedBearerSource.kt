package com.aptoide.android.aptoidegames.newservices

import cm.aptoide.pt.feature_account.domain.BearerSource

/**
 * The token of the session while the remote config has the account on, and none otherwise.
 *
 * Off means that nothing of the account happens. A device that signed in before keeps what
 * it stored, unread: no request carries a token and none is renewed, and turning the key
 * back on finds the session as it was left.
 *
 * @param session the session of this device, asked for only once the account is known to be
 *   on: reaching it opens its store, and makes the key that seals it.
 */
internal class SwitchedBearerSource(
  private val surfaces: SurfaceBackend,
  private val session: () -> BearerSource,
) : BearerSource {

  override suspend fun token(): String? = on()?.token()

  override suspend fun renewed(rejected: String): String? = on()?.renewed(rejected)

  private suspend fun on(): BearerSource? =
    if (surfaces.readsV1(Surface.ACCOUNT)) session() else null
}
