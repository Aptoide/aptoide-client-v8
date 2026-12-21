package com.aptoide.android.aptoidegames.play_and_earn.domain

import android.os.SystemClock
import cm.aptoide.pt.aptoide_network.play_and_earn.PaERefusal
import cm.aptoide.pt.aptoide_network.play_and_earn.PaERefusalCode
import cm.aptoide.pt.aptoide_network.play_and_earn.PaERefusalEvents
import cm.aptoide.pt.aptoide_network.play_and_earn.PaERefusalReason
import cm.aptoide.pt.aptoide_network.play_and_earn.PaERestrictionInfo
import cm.aptoide.pt.play_and_earn.sessions.data.PaEAccountStatus
import cm.aptoide.pt.play_and_earn.sessions.data.PaEAccountStatusRepository
import cm.aptoide.pt.wallet.datastore.WalletCoreDataSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import timber.log.Timber
import java.time.Duration
import java.time.Instant
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Inject
import javax.inject.Singleton

/** What is known about the signed-in account's standing (AND-951). */
enum class PaEAccountRestrictionState {
  /** Not asked yet, asked and not answered, the backend could not tell, or nobody signed in. */
  UNKNOWN,

  /** The backend restricted the account for fraud: Play & Earn shows the restricted screen. */
  RESTRICTED,
  NOT_RESTRICTED,
}

/**
 * Whether the signed-in account is restricted for fraud (AND-951): the one answer every Play &
 * Earn screen follows (see `PaERestrictedGate`). In memory only.
 *
 * - Asked of the backend ([PaEAccountStatusRepository]) when a Play & Earn screen opens
 *   ([refresh]), at most once every [REFRESH_INTERVAL_MS]: a banned user tapping around does not
 *   hammer the backend, and an account support has un-banned gets in again within the minute.
 *   A clear answer replaces the last, so "not restricted" lifts a restriction. A call that could
 *   not tell changes nothing, and may be tried again after [RETRY_AFTER_FAILURE_MS].
 * - Also learnt from any call the backend refused with [PaERefusalCode.ACCOUNT_RESTRICTED]
 *   (session start, heartbeat, redeem, sign-in bonus, balance, exchange rate), all of which are
 *   told through [PaERefusalEvents]. The backend is then asked at once: its answer about the
 *   current account is the authority (a refusal may still belong to the last account), and
 *   when it cannot tell, the refusal's word stands.
 * - Forgotten when the account changes ([forget]); never asked nor set for a signed-out user.
 * - With the restriction, what the backend says of it ([info], AND-1008): why and until when.
 *   At that end the backend is asked once more on its own, so the hold lifts when the ban ends
 *   even if no screen comes back to the front.
 * - When the account may first redeem ([firstRedeemAt], AND-1011), from the same status answer
 *   and from a redeem refused for that wait.
 */
@Singleton
class PaEAccountRestriction internal constructor(
  private val accountStatus: PaEAccountStatusRepository,
  private val isSignedIn: suspend () -> Boolean,
  refusals: Flow<PaERefusal>,
  private val nowMillis: () -> Long,
  private val scope: CoroutineScope,
  private val wallNow: () -> Instant = Instant::now,
) {

  @Inject
  constructor(
    accountStatus: PaEAccountStatusRepository,
    walletCoreDataSource: WalletCoreDataSource,
  ) : this(
    accountStatus = accountStatus,
    isSignedIn = { walletCoreDataSource.getCurrentWalletAddress() != null },
    refusals = PaERefusalEvents.refusals,
    nowMillis = SystemClock::elapsedRealtime,
    scope = CoroutineScope(
      SupervisorJob() + Dispatchers.Main.immediate + CoroutineExceptionHandler { _, e ->
        Timber.w(e, "Play & Earn account restriction failed")
      }
    ),
  )

  private val _state = MutableStateFlow(PaEAccountRestrictionState.UNKNOWN)
  val state: StateFlow<PaEAccountRestrictionState> = _state.asStateFlow()

  private val _settled = MutableStateFlow(false)

  /**
   * True once something was heard about the current account: a status call ended, whatever it
   * answered, or a refusal said it is restricted. A screen that must not show anything before
   * the answer waits for this, and does not wait for ever when the backend cannot tell.
   */
  val settled: StateFlow<Boolean> = _settled.asStateFlow()

  private val _info = MutableStateFlow<PaERestrictionInfo?>(null)

  /**
   * Why the account is restricted and until when, while it is (AND-1008). Null when not
   * restricted, not known, or when the backend did not say (its switch is off): the hold screen
   * then shows its generic sentence.
   */
  val info: StateFlow<PaERestrictionInfo?> = _info.asStateFlow()

  private val _firstRedeemAt = MutableStateFlow<Instant?>(null)

  /**
   * When the signed-in account may redeem for the first time (AND-1011, plan section 3.5): the
   * status's `first_redeem_at`, or the `retry_at` of a redeem refused for that wait, so the hub
   * and the refusal never disagree in one session. Null when nothing says so: the hub then
   * follows the units alone, and the backend still refuses an early redeem.
   */
  val firstRedeemAt: StateFlow<Instant?> = _firstRedeemAt.asStateFlow()

  // The first-redeem time a refused redeem told; it stands when a status answer has none (an
  // older backend).
  private var refusedFirstRedeemAt: Instant? = null

  // Bumped when the account changes: a refusal handled across that change is not this account's.
  private val accountGeneration = AtomicInteger()

  // The status call whose answer counts: bumped by each new call and by an account change, so
  // an answer that arrives after either is ignored, even if it could not be cancelled.
  // Touched on the main thread only, as is every caller, like the two below.
  private var latestRequest = 0
  private var refreshJob: Job? = null
  private var nextAskAtMillis: Long? = null
  private var endJob: Job? = null

  init {
    scope.launch {
      refusals.collect { refusal ->
        try {
          if (refusal.code == PaERefusalCode.ACCOUNT_RESTRICTED) onAccountRefusal(refusal)
          if (refusal.isFirstRedeemWait()) onFirstRedeemRefusal(refusal.retryAt)
        } catch (e: CancellationException) {
          throw e
        } catch (e: Exception) {
          // One refusal that could not be handled must not stop the next being heard.
          Timber.w(e, "Couldn't handle a Play & Earn account refusal")
        }
      }
    }
  }

  /**
   * A Play & Earn screen opened: asks the backend, unless it was asked within the minute (or,
   * after a call that could not tell, within [RETRY_AFTER_FAILURE_MS]) or is being asked now.
   */
  fun refresh() = ask(force = false)

  /**
   * Something that changes the account's status just happened (AND-1009: the sign-in bonus was
   * collected, which starts the first-redeem wait): asks the backend now, whenever it was asked.
   */
  fun reload() = ask(force = true)

  /**
   * The account changed (sign-in or sign-out): what was known belongs to the last one. The next
   * screen asks about the new account at once.
   */
  fun forget() {
    accountGeneration.incrementAndGet()
    latestRequest++
    refreshJob?.cancel()
    refreshJob = null
    nextAskAtMillis = null
    refusedFirstRedeemAt = null
    _firstRedeemAt.value = null
    setInfo(null)
    _state.value = PaEAccountRestrictionState.UNKNOWN
    _settled.value = false
  }

  /** @param force ask now, whatever was asked before; a call on its way no longer counts. */
  private fun ask(force: Boolean) {
    if (!force) {
      if (refreshJob?.isActive == true) return
      val nextAskAt = nextAskAtMillis
      if (nextAskAt != null && nowMillis() < nextAskAt) return
    }
    refreshJob?.cancel()
    val request = ++latestRequest
    // The minute counts from this call, not from after the wallet read: a screen that rechecks
    // every minute would otherwise land just short of it and skip every other tick (AND-1008).
    val askedAtMillis = nowMillis()
    refreshJob = scope.launch {
      // Signed out: nothing to ask, and nothing counted, so signing in asks at once.
      if (!signedIn() || request != latestRequest) return@launch
      nextAskAtMillis = askedAtMillis + REFRESH_INTERVAL_MS
      val answer = accountStatus.getStatus()
      if (request != latestRequest) return@launch
      when (answer.status) {
        PaEAccountStatus.RESTRICTED -> {
          setInfo(answer.restriction)
          _state.value = PaEAccountRestrictionState.RESTRICTED
          _firstRedeemAt.value = answer.firstRedeemAt ?: refusedFirstRedeemAt
        }

        PaEAccountStatus.NOT_RESTRICTED -> {
          setInfo(null)
          _state.value = PaEAccountRestrictionState.NOT_RESTRICTED
          _firstRedeemAt.value = answer.firstRedeemAt ?: refusedFirstRedeemAt
        }

        // What was known stays known; the next screen may try again soon.
        PaEAccountStatus.UNKNOWN -> nextAskAtMillis = nowMillis() + RETRY_AFTER_FAILURE_MS
      }
      _settled.value = true
    }
  }

  private suspend fun onAccountRefusal(refusal: PaERefusal) {
    val generation = accountGeneration.get()
    if (!signedIn() || generation != accountGeneration.get()) return
    // A refusal that does not say why keeps what is known; the status asked below decides.
    refusal.restriction?.let(::setInfo)
    _state.value = PaEAccountRestrictionState.RESTRICTED
    _settled.value = true
    ask(force = true)
  }

  private suspend fun onFirstRedeemRefusal(retryAt: Instant?) {
    if (retryAt == null) return
    val generation = accountGeneration.get()
    if (!signedIn() || generation != accountGeneration.get()) return
    refusedFirstRedeemAt = retryAt
    _firstRedeemAt.value = retryAt
  }

  private fun PaERefusal.isFirstRedeemWait() =
    code == PaERefusalCode.REDEEM_LIMIT && reason == PaERefusalReason.FIRST_REDEEM_WAIT

  /**
   * Keeps [newInfo] and, when it ends at a time still to come, asks the backend again just
   * after that time. One wait at a time: a new answer, a lift or an account change replaces it.
   * An end already past asks nothing: the screens' own recheck (every minute while the hold is
   * shown) takes over, so a phone clock or a backend still holding the ban never makes a loop.
   */
  private fun setInfo(newInfo: PaERestrictionInfo?) {
    _info.value = newInfo
    endJob?.cancel()
    endJob = null
    val endsAt = newInfo?.endsAt?.takeUnless { newInfo.permanent } ?: return
    // An end too far away to count in milliseconds is as good as none: no wait.
    val waitMillis = try {
      Duration.between(wallNow(), endsAt).toMillis()
    } catch (e: ArithmeticException) {
      return
    }
    if (waitMillis < 0 || waitMillis > Long.MAX_VALUE - END_MARGIN_MS) return
    endJob = scope.launch {
      delay(waitMillis + END_MARGIN_MS)
      ask(force = true)
    }
  }

  // A wallet that cannot be read is no one signed in: nothing is asked nor restricted.
  private suspend fun signedIn(): Boolean = try {
    isSignedIn()
  } catch (e: CancellationException) {
    throw e
  } catch (e: Exception) {
    Timber.w(e, "Couldn't read whether someone is signed in")
    false
  }

  companion object {
    const val REFRESH_INTERVAL_MS = 60_000L
    const val RETRY_AFTER_FAILURE_MS = 10_000L

    /** Asked this long after a restriction's end: the backend lifts a ban once past its end. */
    const val END_MARGIN_MS = 1_000L
  }
}
