package com.aptoide.android.aptoidegames.play_and_earn.domain.risk

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import cm.aptoide.pt.extensions.getSignatureSha256
import cm.aptoide.pt.play_and_earn.sessions.data.PaERiskSignalsRepository
import cm.aptoide.pt.wallet.datastore.WalletCoreDataSource
import com.aptoide.android.aptoidegames.device_info.DeviceSecurityChecker
import com.aptoide.android.aptoidegames.device_info.checks.DeviceCheckReport
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import timber.log.Timber
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The phone's device report, sent before what the backend judges with it (AND-960): a session
 * start, an install click, a redeem and the sign-in bonus.
 */
fun interface PaEDeviceReport {

  /**
   * Makes sure the backend has this phone's report, waiting a moment for it at most. It never
   * throws and never fails: what comes next goes on whatever became of the report.
   */
  suspend fun sendBeforeAction()

  companion object {
    /** Sends nothing. */
    val None = PaEDeviceReport {}
  }
}

/**
 * Sends what [DeviceSecurityChecker] found, each check by name, and the certificate this app is
 * signed with, to the backend, which decides with it; this call is never told what. Not to be
 * confused with `PaEDeviceRiskReporter`, which only sends the fired checks to analytics.
 *
 * The backend reads the latest report as a session starts, so the caller waits for it, but only
 * for [WAIT_MILLIS]: a slow report goes on in the background and the caller's action goes
 * ahead. The backend keeps a report per account, so all of this is per signed-in account. The
 * same report is not sent again within [RESEND_AFTER_MILLIS] (the backend starts calling a
 * report missing at 10 minutes); one that changed is sent at once, and one that failed again
 * after [RETRY_AFTER_MILLIS], so a backend that is down does not slow every action.
 */
@Singleton
class PaERiskReporter internal constructor(
  private val runChecks: suspend () -> DeviceCheckReport,
  private val repository: PaERiskSignalsRepository,
  private val walletAddress: suspend () -> String?,
  private val appSignature: () -> String?,
  private val nowMillis: () -> Long,
  private val scope: CoroutineScope,
) : PaEDeviceReport {

  @Inject
  constructor(
    deviceSecurityChecker: DeviceSecurityChecker,
    repository: PaERiskSignalsRepository,
    walletCoreDataSource: WalletCoreDataSource,
    @ApplicationContext context: Context,
  ) : this(
    // With what the RootBeer library finds: that part only runs for this report.
    runChecks = { deviceSecurityChecker.runChecks(withRootLibrary = true) },
    repository = repository,
    walletAddress = walletCoreDataSource::getCurrentWalletAddress,
    appSignature = { context.ownSignatureSha256() },
    // Not the wall clock: the user can change that one.
    nowMillis = SystemClock::elapsedRealtime,
    // Outlives the caller: a report it stopped waiting for still has to arrive.
    scope = CoroutineScope(
      SupervisorJob() + Dispatchers.IO + CoroutineExceptionHandler { _, e ->
        Timber.w(e, "Play & Earn device report failed")
      }
    ),
  )

  private val mutex = Mutex()
  private var inFlight: Sending? = null
  private var last: Sent? = null

  override suspend fun sendBeforeAction() = contained {
    // The backend keeps a report per account: signed out, there is nobody to send it for.
    val owner = walletAddress()?.takeUnless { it.isBlank() } ?: return@contained
    val now = nowMillis()
    val sending = mutex.withLock {
      inFlight?.takeIf { it.owner == owner && it.job.isActive }
        ?: Sending(owner, now, scope.async { contained { send(owner) } }).also { inFlight = it }
    }
    // A report that has been on its way for this long is stuck: nothing waits for it again.
    if (now - sending.startedAtMillis >= STUCK_AFTER_MILLIS) return@contained
    withTimeoutOrNull(WAIT_MILLIS) { sending.job.join() }
  }

  private suspend fun contained(block: suspend () -> Unit) {
    // The action this report comes before goes on whatever happens here.
    try {
      block()
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Timber.w(e, "Play & Earn device report failed")
    }
  }

  private suspend fun send(owner: String) {
    val previous = mutex.withLock { last }?.takeIf { it.owner == owner }
    // The backend or the network is failing: the actions that follow do not each wait for it.
    if (previous?.received == false && previous.isWithin(RETRY_AFTER_MILLIS)) return

    val checks = runChecks().results.associate { result ->
      result.name to result.outcome.name.lowercase(Locale.US)
    }
    // No check ran: nothing to say.
    if (checks.isEmpty()) return
    val report = Report(checks, runCatching(appSignature).getOrNull())
    if (previous?.received == true && previous.report == report &&
      previous.isWithin(RESEND_AFTER_MILLIS)
    ) {
      return
    }
    val received = try {
      repository.send(report.checks, report.appSignature).isSuccess
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Timber.w(e, "Play & Earn device report failed")
      false
    }
    mutex.withLock { last = Sent(owner, report, received, nowMillis()) }
  }

  private fun Sent.isWithin(millis: Long): Boolean = nowMillis() - atMillis in 0 until millis

  private class Sending(val owner: String, val startedAtMillis: Long, val job: Deferred<Unit>)

  private data class Report(val checks: Map<String, String>, val appSignature: String?)

  /** The last report tried for [owner]: [received] or not, and when it was answered. */
  private class Sent(
    val owner: String,
    val report: Report,
    val received: Boolean,
    val atMillis: Long,
  )

  internal companion object {
    const val WAIT_MILLIS = 3_000L
    const val RESEND_AFTER_MILLIS = 5 * 60_000L
    const val RETRY_AFTER_MILLIS = 30_000L
    const val STUCK_AFTER_MILLIS = 30_000L
  }
}

private fun Context.ownSignatureSha256(): String? {
  val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
    PackageManager.GET_SIGNING_CERTIFICATES
  } else {
    @Suppress("DEPRECATION")
    PackageManager.GET_SIGNATURES
  }
  return packageManager.getPackageInfo(packageName, flags).getSignatureSha256()
}
