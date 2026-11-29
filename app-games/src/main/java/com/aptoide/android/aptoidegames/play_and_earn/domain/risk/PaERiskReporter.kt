package com.aptoide.android.aptoidegames.play_and_earn.domain.risk

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import cm.aptoide.pt.extensions.getSignatureSha256
import cm.aptoide.pt.play_and_earn.sessions.data.PaERiskSignalsRepository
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
 * signed with. The backend decides with it; this call is never told what.
 *
 * The backend reads the latest report as a session starts, so the caller waits for it, but only
 * for [WAIT_MILLIS]: a slow report goes on in the background and the caller's action goes
 * ahead. The same report is not sent again within [RESEND_AFTER_MILLIS] (the backend starts
 * calling a report missing at 10 minutes); a report that changed or failed is.
 */
@Singleton
class PaERiskReporter internal constructor(
  private val runChecks: suspend () -> DeviceCheckReport,
  private val repository: PaERiskSignalsRepository,
  private val appSignature: () -> String?,
  private val nowMillis: () -> Long,
  private val scope: CoroutineScope,
) : PaEDeviceReport {

  @Inject
  constructor(
    deviceSecurityChecker: DeviceSecurityChecker,
    repository: PaERiskSignalsRepository,
    @ApplicationContext context: Context,
  ) : this(
    runChecks = deviceSecurityChecker::runChecks,
    repository = repository,
    appSignature = { context.ownSignatureSha256() },
    // Not the wall clock: the user can change that one.
    nowMillis = android.os.SystemClock::elapsedRealtime,
    // Outlives the caller: a report it stopped waiting for still has to arrive.
    scope = CoroutineScope(
      SupervisorJob() + Dispatchers.IO + CoroutineExceptionHandler { _, e ->
        Timber.w(e, "Play & Earn device report failed")
      }
    ),
  )

  private val mutex = Mutex()
  private var inFlight: Deferred<Unit>? = null
  private var received: Received? = null

  override suspend fun sendBeforeAction() {
    contained {
      val sending = mutex.withLock {
        inFlight?.takeIf { it.isActive } ?: scope.async { contained { send() } }.also { inFlight = it }
      }
      withTimeoutOrNull(WAIT_MILLIS) { sending.join() }
    }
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

  private suspend fun send() {
    val checks = runChecks().results.associate { result ->
      result.name to result.outcome.name.lowercase(Locale.US)
    }
    // Every check switched off: nothing to say.
    if (checks.isEmpty()) return
    val report = Report(checks, runCatching(appSignature).getOrNull())
    val last = mutex.withLock { received }
    val now = nowMillis()
    val sinceLast = last?.takeIf { it.report == report }?.let { now - it.atMillis }
    if (sinceLast != null && sinceLast in 0 until RESEND_AFTER_MILLIS) return
    if (repository.send(report.checks, report.appSignature).isSuccess) {
      mutex.withLock { received = Received(report, now) }
    }
  }

  private data class Report(val checks: Map<String, String>, val appSignature: String?)

  private data class Received(val report: Report, val atMillis: Long)

  internal companion object {
    const val WAIT_MILLIS = 3_000L
    const val RESEND_AFTER_MILLIS = 5 * 60_000L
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
