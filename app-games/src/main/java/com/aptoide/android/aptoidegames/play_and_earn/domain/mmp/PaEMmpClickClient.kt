package com.aptoide.android.aptoidegames.play_and_earn.domain.mmp

import androidx.annotation.Keep

/** What became of the developer's MMP click of an install (AND-1000). */
// Kept by name: PaEInstallFacts stores it.
@Keep
enum class PaEMmpClickOutcome {
  /** The MMP answered the click (2xx, or a redirect). */
  OK,

  /** The MMP answered with an error (4xx, 5xx). */
  HTTP_ERROR,

  /**
   * The link answered with a redirect, and where it led answered with an error. An MMP counts
   * the click before it redirects (to the store page, or to the game's file), so this is
   * mostly a click that counted and a landing page that is gone; not known for sure.
   */
  REDIRECT_ERROR,

  /** The call never got an answer (offline, timeout). */
  NETWORK_ERROR,

  /** The game's campaign has no click link: nothing for an MMP to confirm. */
  NO_LINK,

  /** The link cannot be sent safely (plain http, a placeholder left in its path, not a URL). */
  BAD_LINK,

  /**
   * No signed-in account to credit: the click would be useless. Not answered since AND-985 (the
   * Aptoide-MMP link carries no wallet); kept so the facts stored before still read.
   */
  NO_WALLET,
}

/** Calls an MMP click link, and says what came of it. Never throws. */
fun interface PaEMmpClickClient {
  suspend fun call(url: String): PaEMmpClickOutcome
}
