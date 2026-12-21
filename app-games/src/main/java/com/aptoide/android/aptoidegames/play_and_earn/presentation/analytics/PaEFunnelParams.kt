package com.aptoide.android.aptoidegames.play_and_earn.presentation.analytics

import cm.aptoide.pt.aptoide_network.play_and_earn.PaERefusalCode
import cm.aptoide.pt.aptoide_network.play_and_earn.toPaERefusal
import cm.aptoide.pt.campaigns.domain.PaETracking
import cm.aptoide.pt.play_and_earn.events.data.EventAlreadySubmittedException
import cm.aptoide.pt.play_and_earn.events.data.EventException
import cm.aptoide.pt.play_and_earn.events.data.EventForbiddenException
import com.aptoide.android.aptoidegames.play_and_earn.data.PaEInstallFact
import com.aptoide.android.aptoidegames.play_and_earn.domain.installs.PaEInstallEvents
import com.aptoide.android.aptoidegames.play_and_earn.domain.mmp.PaEMmpClickOutcome
import com.aptoide.android.aptoidegames.play_and_earn.domain.rewards.PaEBonusEvents
import retrofit2.HttpException
import java.io.IOException
import java.security.MessageDigest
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

// ------------------------------------------------------------------------------ AND-1003

/*
 * The value lists of the revamp's events (plan section 4.2). Every parameter value comes from a
 * fixed list, so nothing a user typed, no wallet and no server message can reach the analytics:
 * a value outside its list cannot compile.
 */

/** A value of a fixed list; sent as its lowercase name. */
interface PaEParamValue {
  val name: String
  val param: String get() = name.lowercase()
}

/** Where a Google sign-in started: the hub (C7), an install, the sign-in bonus, the account. */
enum class PaESignInSource : PaEParamValue { HUB, INSTALL, REWARD, ACCOUNT }

enum class PaESignInResult : PaEParamValue { SUCCESS, CANCELLED, FAILED }

/** Where a sign-in that did not succeed stopped. */
enum class PaESignInReason : PaEParamValue {
  PICKER, CONSENT, NO_ACCOUNT, CREDENTIAL, AUTHORIZATION, BACKEND, NETWORK
}

enum class PaEBonusResult : PaEParamValue { COLLECTED, ALREADY, REFUSED, FAILED }

/** How the user reached the hub. */
enum class PaEHubEntry : PaEParamValue { NAV, HOME_TAB, CHIP, LINK }

/** What keeps the hub's redeem from being enabled. */
enum class PaERedeemBlockedBy : PaEParamValue { NONE, UNITS, FIRST_REDEEM }

enum class PaEHistoryResult : PaEParamValue { OK, EMPTY, ERROR }

/** What the game page suggests next. */
enum class PaEAppViewHint : PaEParamValue { INSTALL, OPEN, NONE }

/**
 * The stage of an install on the Rewards tab (C2). [legacyState] is the `state` the 1.23.4
 * reports read for it, sent unchanged beside the stage so the baseline stays comparable: the
 * waiting and not-confirmed stages were all "paused".
 */
enum class PaEStageParam(val legacyState: String) : PaEParamValue {
  WAITING_USER(LEGACY_STATE_PAUSED),
  WAITING_GAME(LEGACY_STATE_PAUSED),
  CONFIRMED(LEGACY_STATE_MISSIONS),
  NOT_CONFIRMED(LEGACY_STATE_PAUSED),
  ALREADY_INSTALLED(LEGACY_STATE_NOT_ELIGIBLE),
  NOT_ELIGIBLE(LEGACY_STATE_NOT_ELIGIBLE),
  MISSIONS(LEGACY_STATE_MISSIONS),
}

// The same words as STATE_PAUSED, STATE_NOT_ELIGIBLE and STATE_MISSIONS of PaERewardsShown.kt.
private const val LEGACY_STATE_PAUSED = "paused"
private const val LEGACY_STATE_NOT_ELIGIBLE = "not_eligible"
private const val LEGACY_STATE_MISSIONS = "missions"

enum class PaEStateAction : PaEParamValue { OPEN, CHECK_NOW, PLAY, OTHER_GAMES }

enum class PaEStateCheckResult : PaEParamValue { CONFIRMED, WAITING, NOT_ELIGIBLE, ERROR }

/**
 * The screens that can be blocked; HUB_BALANCE is the hub's balance card (AND-1026), INSTALL the
 * snack of the day's install limit (AND-1024).
 */
enum class PaEBlockedSurface : PaEParamValue { REWARDS_TAB, REDEEM, BONUS, HUB_BALANCE, INSTALL }

/**
 * SEE_HISTORY: the link on a redeem being checked (AND-1025). WHY: the link from an install the
 * game did not accept to why (AND-1026). Both links, never a big button.
 */
enum class PaEBlockedAction : PaEParamValue {
  TRY_AGAIN,
  OTHER_GAMES,
  UPDATE,
  KEEP_EARNING,
  SEE_HISTORY,
  WHY,
}

enum class PaEBlockedRetryResult : PaEParamValue { CLEARED, STILL_BLOCKED, ERROR }

internal const val CODE_NONE = "none"
internal const val CODE_OTHER = "other"
internal const val CODE_HTTP = "http"
internal const val CODE_NETWORK = "network"

/** The tracking service gave up on a session the backend kept failing (AND-1024). */
internal const val CODE_SESSION_LOST = "session_lost"

/** Refused with no code, or one this app does not know (AND-1009). */
internal const val CODE_UNKNOWN = "unknown"

private val REFUSAL_CODES = PaERefusalCode.entries.map { it.name }.toSet()

/** The public reasons of a restriction (plan section 3.7, B1). Never the backend's rule names. */
private val RESTRICTION_REASONS = setOf(
  "MULTIPLE_ACCOUNTS", "MULTIPLE_DEVICES", "COUNTRY_CHANGES", "ANONYMOUS_NETWORK", "MANUAL",
)

/** A backend refusal code: lowercase when known, `other` when not, `none` without one. */
fun paeCodeParam(raw: String?): String = knownOrOther(raw, REFUSAL_CODES)

/** What a blocked view offers (AND-1024): its button, or `none`. Links are not offers. */
fun paeActionOfferedParam(action: PaEBlockedAction?): String = when (action) {
  PaEBlockedAction.TRY_AGAIN,
  PaEBlockedAction.OTHER_GAMES,
  PaEBlockedAction.UPDATE,
  PaEBlockedAction.KEEP_EARNING -> action.param

  PaEBlockedAction.SEE_HISTORY,
  PaEBlockedAction.WHY,
  null -> CODE_NONE
}

/** Why the tracking service stopped (AND-1024): the refusal's code, or the session was lost. */
fun paeSessionRefusedCodeParam(code: PaERefusalCode?): String =
  code?.let { paeCodeParam(it.name) } ?: CODE_SESSION_LOST

/**
 * A request's result code as sent: one of the words [paeErrorCode] or `none` gives; anything
 * else, which only a wrong caller could pass, is `other`. So no caller can send free text.
 */
fun paeResultCodeParam(code: String): String =
  if (code in RESULT_CODES) code else CODE_OTHER

private val RESULT_CODES = REFUSAL_CODES.map { it.lowercase() }.toSet() +
  setOf(CODE_NONE, CODE_OTHER, CODE_HTTP, CODE_NETWORK, CODE_UNKNOWN)

/** A restriction's public reason: lowercase when known, `other` when not, `none` without one. */
fun paeRestrictionReasonParam(raw: String?): String = knownOrOther(raw, RESTRICTION_REASONS)

private fun knownOrOther(raw: String?, known: Set<String>): String {
  val code = raw?.trim()?.uppercase()?.takeUnless { it.isEmpty() } ?: return CODE_NONE
  return if (code in known) code.lowercase() else CODE_OTHER
}

/**
 * How a request failed, as a word of the list: its refusal code, `http` for any other HTTP
 * answer, `network` when it did not reach the backend, `other` for the rest. Never the error's
 * message, which can hold addresses or a server's text.
 */
fun paeErrorCode(error: Throwable): String {
  error.toPaERefusal()?.let { return paeCodeParam(it.code.name) }
  return when {
    error.hasCause<IOException>() -> CODE_NETWORK
    error.hasCause<HttpException>() || error.hasCause<EventException>() -> CODE_HTTP
    else -> CODE_OTHER
  }
}

private inline fun <reified T : Throwable> Throwable.hasCause(): Boolean =
  generateSequence(this) { it.cause?.takeIf { cause -> cause !== it } }.take(8).any { it is T }

/** A count as a bucket: `0`, `1_5`, `6_20`, `21_plus`. A negative count reads as 0. */
fun countBucket(count: Int): String = when {
  count <= 0 -> "0"
  count <= 5 -> "1_5"
  count <= 20 -> "6_20"
  else -> "21_plus"
}

/** Whole hours, at most 999, so a clock set far ahead does not make a new value per hour. */
internal fun waitHoursParam(hours: Int): Int = hours.coerceIn(0, MAX_WAIT_HOURS)

private const val MAX_WAIT_HOURS = 999

internal fun Boolean.yesNo(): String = if (this) "yes" else "no"

/** The sign-in bonus claims, as analytics (AND-1003): one result per request sent. */
class PaEBonusAnalyticsEvents @Inject constructor(
  private val analytics: PaEAnalytics,
) : PaEBonusEvents {

  override fun bonusEnded(error: Throwable?) {
    val (result, code) = when {
      error == null -> PaEBonusResult.COLLECTED to CODE_NONE
      error is EventAlreadySubmittedException -> PaEBonusResult.ALREADY to CODE_NONE
      error.toPaERefusal() != null -> PaEBonusResult.REFUSED to paeErrorCode(error)
      error is EventForbiddenException -> PaEBonusResult.REFUSED to CODE_UNKNOWN
      else -> PaEBonusResult.FAILED to paeErrorCode(error)
    }
    analytics.sendPaEBonusResult(result, code)
  }

  // Which refusal is remembered is not kept: refused, with no code this app can name.
  override fun bonusRefusedOnPhone() =
    analytics.sendPaEBonusResult(PaEBonusResult.REFUSED, CODE_UNKNOWN, local = true)
}

// ------------------------------------------------------------------------------ AND-1023

// The mission funnel's value lists: list seen, install click, progress, completed, credited.

/** Where a funnel step learnt of a mission: a play session's heartbeat, or a missions sync. */
enum class PaEFunnelSource : PaEParamValue { SESSION, SYNC }

/** The surfaces that list Play & Earn games. */
enum class PaEListSurface : PaEParamValue { HOME_BUNDLE, HOME_HEADER, HUB, REWARDS_TAB }

/** Where an install of a Play & Earn game was tapped: the game page or a list's card. */
enum class PaEInstallClickEntry : PaEParamValue { APPVIEW, LIST }

/** The progress milestones told, in percent: only these, to keep the volume low. */
internal val PAE_MILESTONES = listOf(25, 50, 75)

/**
 * A mission as an opaque id: the first 12 hex digits of the SHA-256 of its title. The title is
 * the backend's text and never sent; its hash is stable, and the backend can compute it too.
 */
internal fun paeMissionId(title: String): String = paeShortHash(title)

/** The first 12 hex digits of the SHA-256 of [value]. */
internal fun paeShortHash(value: String): String =
  MessageDigest.getInstance("SHA-256")
    .digest(value.toByteArray(Charsets.UTF_8))
    .take(6)
    .joinToString("") { "%02x".format(it) }

/** Who tracks the game: `aptoide`, `mmp`, or `unknown` when this app does not know yet. */
internal fun PaETracking?.trackingParam(): String = this?.name?.lowercase() ?: FUNNEL_UNKNOWN
