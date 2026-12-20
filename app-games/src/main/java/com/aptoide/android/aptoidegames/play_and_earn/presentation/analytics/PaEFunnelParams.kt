package com.aptoide.android.aptoidegames.play_and_earn.presentation.analytics

import com.aptoide.android.aptoidegames.play_and_earn.data.PaEInstallFact
import com.aptoide.android.aptoidegames.play_and_earn.domain.installs.PaEInstallEvents
import com.aptoide.android.aptoidegames.play_and_earn.domain.mmp.PaEMmpClickOutcome
import javax.inject.Inject

/** Nothing is known: no install of this game was started by this app, for this account. */
internal const val FUNNEL_UNKNOWN = "unknown"

/** No MMP click was tried: the install started outside a Play & Earn install view. */
internal const val MMP_CLICK_NOT_SENT = "not_sent"

internal fun PaEInstallFact.Entry.toParam(): String = name.lowercase()

internal fun PaEMmpClickOutcome.toParam(): String = name.lowercase()

/** Where the install started; unknown without one. */
internal fun PaEInstallFact?.entryParam(): String = this?.entry?.toParam() ?: FUNNEL_UNKNOWN

/**
 * What became of the install's MMP click; unknown without an install, and for one from a Play &
 * Earn view whose click has not answered yet (or never did: the app was closed meanwhile).
 */
internal fun PaEInstallFact?.mmpClickParam(): String = when {
  this == null -> FUNNEL_UNKNOWN
  mmpClick != null -> mmpClick.toParam()
  entry == PaEInstallFact.Entry.PAE_VIEW -> FUNNEL_UNKNOWN
  else -> MMP_CLICK_NOT_SENT
}

/** The install tracker's events, as analytics (AND-1000). */
class PaEInstallAnalyticsEvents @Inject constructor(
  private val analytics: PaEAnalytics,
) : PaEInstallEvents {

  override fun installStarted(packageName: String, entry: PaEInstallFact.Entry) =
    analytics.sendPaEInstallStarted(packageName, entry.toParam())

  override fun mmpClick(packageName: String, outcome: PaEMmpClickOutcome) =
    analytics.sendPaEMmpClick(packageName, outcome.toParam())

  override fun installRefused(packageName: String, reason: String) =
    analytics.sendPaEInstallRefused(packageName, reason)

  override fun installFinished(fact: PaEInstallFact) = analytics.sendPaEInstallFinished(
    packageName = fact.packageName,
    entry = fact.entryParam(),
    mmpClick = fact.mmpClickParam(),
  )
}
