package com.aptoide.android.aptoidegames.play_and_earn.domain.installs

import com.aptoide.android.aptoidegames.play_and_earn.data.PaEInstallFact
import com.aptoide.android.aptoidegames.play_and_earn.domain.mmp.PaEMmpClickOutcome

/**
 * What [PaEInstallTracker] tells the analytics of a Play & Earn install (AND-1000): where it
 * started, what became of the developer's MMP click, and when the game was on the phone. With
 * these, an install the MMP never confirms can be told apart by its cause.
 */
interface PaEInstallEvents {
  /** A new install started, once per install. */
  fun installStarted(packageName: String, entry: PaEInstallFact.Entry)

  /** The MMP click of an install was tried. */
  fun mmpClick(packageName: String, outcome: PaEMmpClickOutcome)

  /** The backend refused to count the install; [reason] is its refusal code, in lower case. */
  fun installRefused(packageName: String, reason: String)

  /** The game is on the phone, once per install. */
  fun installFinished(fact: PaEInstallFact)
}
