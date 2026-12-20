package com.aptoide.android.aptoidegames.play_and_earn.domain.installs

import cm.aptoide.pt.aptoide_network.play_and_earn.PaERefusalCode
import cm.aptoide.pt.aptoide_network.play_and_earn.toPaERefusal
import cm.aptoide.pt.campaigns.domain.GetAvailablePaEPackagesUseCase
import cm.aptoide.pt.play_and_earn.sessions.data.PaEInstallsRepository
import cm.aptoide.pt.wallet.datastore.WalletCoreDataSource
import com.aptoide.android.aptoidegames.play_and_earn.PlayAndEarnManager
import com.aptoide.android.aptoidegames.play_and_earn.data.PaEInstallFacts
import com.aptoide.android.aptoidegames.play_and_earn.data.PaEPendingInstall
import com.aptoide.android.aptoidegames.play_and_earn.data.PaEPendingInstall.Click
import com.aptoide.android.aptoidegames.play_and_earn.data.PaEPendingInstalls
import com.aptoide.android.aptoidegames.play_and_earn.domain.mmp.PaEMmpClickOutcome
import com.aptoide.android.aptoidegames.play_and_earn.domain.mmp.PaEMmpClickSender
import com.aptoide.android.aptoidegames.play_and_earn.domain.risk.PaEDeviceReport
import dagger.Lazy
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import retrofit2.HttpException
import timber.log.Timber
import java.time.Instant
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/** The day's Play & Earn install limit was reached; installs count again at [retryAt]. */
data class PaEInstallLimit(val retryAt: Instant?)

/**
 * Tells the Play & Earn backend when an install of a Play & Earn game starts (the click) and
 * when it finished (the report) (AND-954), so it can count the day's installs and tell a first
 * install from another account installing the same game on this phone.
 *
 * One click id per install, kept in [PaEPendingInstalls] from the moment the click is tried:
 * the backend click carries it, and so does the MMP click, sent through Aptoide-MMP (AND-985),
 * when the install starts from a Play & Earn install view. Neither waits for the other, and neither holds the install.
 *
 * Nothing is sent while Play & Earn is not available to the user (region, device, remote flag);
 * the installs on record wait, and expire on their own. A start is told for a signed-in user, a
 * game that is not on the phone (not an update, a migration or a retry of an installed game),
 * and a Play & Earn game. The report goes out when the game is on the phone: as its install
 * finishes, or at the next app start, and only for the account that started it. Its click goes
 * again first when it never reached the backend, as the backend stores no report without one.
 *
 * Each install is also told to the analytics (AND-1000): where it started, what became of its
 * MMP click, and when it finished, kept in [PaEInstallFacts]. That changes nothing above, and
 * goes whatever the user's tracking switch says, as the install analytics always did.
 */
@Singleton
class PaEInstallTracker internal constructor(
  private val repository: PaEInstallsRepository,
  private val pendingInstalls: PaEPendingInstalls,
  private val walletAddress: suspend () -> String?,
  private val isPaEAvailable: suspend () -> Boolean,
  private val isTrackingAllowed: suspend () -> Boolean,
  private val isPaEGame: suspend (packageName: String) -> Boolean,
  private val installedGames: PaEInstalledGames,
  private val mmpClick: suspend (
    packageName: String,
    clickId: String,
    position: Int?,
  ) -> PaEMmpClickOutcome,
  private val scope: CoroutineScope,
  private val deviceReport: PaEDeviceReport,
  private val facts: PaEInstallFacts,
  private val events: PaEInstallEvents,
  private val nowMillis: () -> Long = { System.currentTimeMillis() },
) {

  @Inject
  constructor(
    repository: PaEInstallsRepository,
    pendingInstalls: PaEPendingInstalls,
    walletCoreDataSource: WalletCoreDataSource,
    playAndEarnManager: Lazy<PlayAndEarnManager>,
    getAvailablePaEPackages: GetAvailablePaEPackagesUseCase,
    installedGames: AndroidPaEInstalledGames,
    mmpClickSender: PaEMmpClickSender,
    deviceReport: PaEDeviceReport,
    facts: PaEInstallFacts,
    events: PaEInstallEvents,
  ) : this(
    repository = repository,
    pendingInstalls = pendingInstalls,
    walletAddress = walletCoreDataSource::getCurrentWalletAddress,
    isPaEAvailable = { playAndEarnManager.get().shouldShowPlayAndEarn() },
    // The user's own "Play & Earn tracking" switch in Settings, on unless they turned it off.
    // Not the remote switch of usage tracking: that one is off by default, and would stop the
    // install calls for everybody.
    isTrackingAllowed = { playAndEarnManager.get().isUsageTrackingOptedIn().first() },
    // The games of the last campaigns read; none read yet, none known.
    isPaEGame = { getAvailablePaEPackages().getOrNull()?.contains(it) == true },
    installedGames = installedGames,
    mmpClick = mmpClickSender::sendNow,
    // Outlives the screen: the user may leave right after tapping Install. Whatever fails here
    // fails alone, and never takes the app down.
    scope = CoroutineScope(
      SupervisorJob() + Dispatchers.IO + CoroutineExceptionHandler { _, e ->
        Timber.w(e, "Play & Earn install clicks failed")
      }
    ),
    deviceReport = deviceReport,
    facts = facts,
    events = events,
  )

  private val _installLimitReached = MutableSharedFlow<PaEInstallLimit>(
    extraBufferCapacity = 1,
    onBufferOverflow = BufferOverflow.DROP_OLDEST,
  )

  /** Each click the day's limit refused, as the user starts that install. */
  val installLimitReached: SharedFlow<PaEInstallLimit> = _installLimitReached.asSharedFlow()

  /** Guards [clicksInFlight] and the creation of the pending installs. */
  private val startMutex = Mutex()
  private val clicksInFlight = mutableSetOf<String>()

  /** One reporting pass at a time: a report is never sent twice at once. */
  private val reportMutex = Mutex()

  /**
   * The games whose install a Play & Earn view just started (AND-1000). The install manager
   * tells the same start, and may run first: this is how its start knows where the install
   * came from. Spent by that start, and good for [TAP_MILLIS] only: a tap whose install never
   * started (the user backed out of it) says nothing of a later one.
   */
  private val paeViewTaps = ConcurrentHashMap<String, Long>()

  /**
   * An install started from a Play & Earn install view: the MMP click goes too, with the
   * [position] of the game in the list it started on, when there is one.
   */
  fun onPaEViewInstallStarted(packageName: String, position: Int? = null) {
    paeViewTapped(packageName)
    scope.launch {
      contained("install start") { start(packageName, fromPaEView = true, position = position) }
    }
  }

  /** An install started anywhere (the install manager queued it, or Google Play took it). */
  fun onInstallStarted(packageName: String) {
    scope.launch { contained("install start") { start(packageName, fromPaEView = false) } }
  }

  /**
   * Reports what is due, and alongside it each game as its install finishes. Never returns.
   * @param packagesInstalled the packages being installed on the phone, as they are. Read into
   * a buffer of its own, so a slow backend never holds whoever else listens to it.
   */
  suspend fun initialize(packagesInstalled: Flow<String>) = coroutineScope {
    // Alongside, not before: a game installed meanwhile is not missed.
    launch { contained("pending reports") { reportPending() } }
    launch { contained("install finished events") { tellFinished() } }
    packagesInstalled
      .buffer(Channel.UNLIMITED)
      .catch { Timber.w(it, "Play & Earn install reports stopped listening") }
      .collect { packageName ->
        contained("install finished event") { tellFinished(packageName) }
        contained("report") {
          // Most packages are not Play & Earn installs: a read, and nothing else.
          if (pendingInstalls.isPending(packageName)) reportPending(packageName)
        }
      }
  }

  private fun newUntrackedClickId(): String = UUID.randomUUID().toString()

  /** The installs whose report failed since the app started. Only touched under [reportMutex]. */
  private val failedReports = mutableSetOf<String>()

  internal fun paeViewTapped(packageName: String) {
    paeViewTaps[packageName] = nowMillis()
  }

  internal suspend fun start(
    packageName: String,
    fromPaEView: Boolean,
    position: Int? = null,
  ) {
    // The install manager's start spends the view's tap, whatever comes of this start: the
    // next install of this game, from another screen, is not the view's.
    val tapped = !fromPaEView &&
      paeViewTaps.remove(packageName)?.let { nowMillis() - it in 0..TAP_MILLIS } == true
    val owner = walletAddress()?.takeUnless { it.isBlank() } ?: return
    if (!isPaEAvailable()) return
    // An update, a migration or a retry of an installed game: not a new install.
    if (installedGames.isInstalled(packageName)) return
    // The install views only show Play & Earn games.
    if (!fromPaEView && !isPaEGame(packageName)) return
    contained("install start event") { tellStart(packageName, owner, fromPaEView || tapped) }
    if (!isTrackingAllowed()) {
      // The user switched Play & Earn tracking off (AND-954): our backend is told nothing of
      // their installs. The MMP's click still goes, with an id of its own, so the MMP still
      // credits the install to Aptoide. Since AND-985 the link has no wallet, so the backend
      // can't tell whose install that id is: those postbacks name nobody.
      if (fromPaEView) {
        contained("MMP click") {
          sendMmpClick(packageName, owner, newUntrackedClickId(), position)
        }
      }
      return
    }

    val (install, sendClick) = startMutex.withLock {
      val install = pendingInstalls.startOrReuse(packageName, owner)
      install to (install.click == Click.NOT_SENT && clicksInFlight.add(install.clickId))
    }
    coroutineScope {
      if (fromPaEView) {
        launch {
          contained("MMP click") { sendMmpClick(packageName, owner, install.clickId, position) }
        }
      }
      if (sendClick) {
        launch {
          contained("click") {
            // AND-960: the phone's report is with the backend before the click is.
            deviceReport.sendBeforeAction()
            // A game installed before the answer came (a very fast install) is reported now.
            val click = sendClick(install, tellLimit = true)
            if (click == Click.RECORDED) reportPending(packageName)
          }
        }
      }
    }
  }

  private suspend fun tellStart(packageName: String, owner: String, fromPaEView: Boolean) {
    val start = facts.started(packageName, owner, fromPaEView)
    if (start.isNew) events.installStarted(packageName, start.fact.entry)
  }

  /**
   * Tells the analytics of the installs that finished: every one, or [packageName]'s only. Apart
   * from the reports, which a user with tracking switched off has none of.
   */
  internal suspend fun tellFinished(packageName: String? = null) {
    val owner = walletAddress()?.takeUnless { it.isBlank() } ?: return
    val open = when (packageName) {
      null -> facts.open(owner)
      else -> listOfNotNull(facts.get(packageName, owner)?.takeIf { it.finishedAt == null })
    }
    open.filter { installedGames.isInstalled(it.packageName) }.forEach { fact ->
      facts.finished(fact.packageName, owner)?.let { events.installFinished(it) }
    }
  }

  private suspend fun sendMmpClick(
    packageName: String,
    owner: String,
    clickId: String,
    position: Int?,
  ) {
    val outcome = mmpClick(packageName, clickId, position)
    contained("MMP click event") {
      facts.setMmpClick(packageName, owner, outcome)
      events.mmpClick(packageName, outcome)
    }
  }

  /**
   * Reports the finished installs: every one, or [packageName]'s only. One that is not on the
   * phone is left for later; one that fails is tried again at the next app start; one another
   * account started is dropped.
   */
  internal suspend fun reportPending(packageName: String? = null) = reportMutex.withLock {
    val owner = walletAddress()?.takeUnless { it.isBlank() } ?: return@withLock
    // Hidden, or the user switched Play & Earn tracking off: nothing is said of their installs.
    // What waits is kept, and expires on its own.
    if (!isPaEAvailable() || !isTrackingAllowed()) return@withLock
    pendingInstalls.all()
      .filter { packageName == null || it.packageName == packageName }
      .forEach { install ->
        if (install.owner == owner) {
          // One that failed waits for the next start: a single install is several package
          // events, and each would send it again.
          if (packageName == null || install.clickId !in failedReports) report(install)
        } else {
          pendingInstalls.remove(install.clickId)
        }
      }
  }

  private suspend fun report(install: PaEPendingInstall) {
    val evidence = installedGames.evidence(install.packageName) ?: return
    contained("install finished event") {
      facts.finished(install.packageName, install.owner)?.let { events.installFinished(it) }
    }
    when (install.click) {
      // Not on record: a report would only be flagged. Its install is over.
      Click.REFUSED -> return pendingInstalls.remove(install.clickId)
      Click.NOT_SENT -> {
        // Already on its way from the start: its answer reports it.
        if (!startMutex.withLock { clicksInFlight.add(install.clickId) }) return
        when (sendClick(install, tellLimit = false)) {
          Click.RECORDED -> Unit
          // Not on record: never reported, and its install is over.
          Click.REFUSED -> return pendingInstalls.remove(install.clickId)
          // Still unreachable: tried again at the next start.
          Click.NOT_SENT -> return Unit.also { failedReports += install.clickId }
        }
      }

      Click.RECORDED -> Unit
    }
    val result = repository.report(
      packageName = install.packageName,
      clickId = install.clickId,
      installer = evidence.installer,
      signature = evidence.signature,
    )
    val error = result.exceptionOrNull()
    // A refused or rejected report would be refused again.
    if (error == null || error.isFinal()) {
      pendingInstalls.remove(install.clickId)
    } else {
      failedReports += install.clickId
    }
  }

  /** @return what became of the click, as it is now saved. */
  private suspend fun sendClick(install: PaEPendingInstall, tellLimit: Boolean): Click = try {
    val result = repository.click(install.packageName, install.clickId)
    val error = result.exceptionOrNull()
    when {
      error == null -> {
        // Not eligible needs nothing here: the game's missions already say so.
        pendingInstalls.setClick(install.clickId, Click.RECORDED)
        Click.RECORDED
      }

      error.isFinal() -> {
        pendingInstalls.setClick(install.clickId, Click.REFUSED)
        val refusal = error.toPaERefusal()
        contained("install refused event") {
          events.installRefused(
            packageName = install.packageName,
            reason = refusal?.code?.name?.lowercase() ?: REFUSED_OTHER,
          )
        }
        if (tellLimit && refusal?.code == PaERefusalCode.INSTALL_LIMIT) {
          _installLimitReached.tryEmit(PaEInstallLimit(refusal.retryAt))
        }
        Click.REFUSED
      }

      // Offline or 5xx: the click goes again before the report.
      else -> Click.NOT_SENT
    }
  } finally {
    startMutex.withLock { clicksInFlight.remove(install.clickId) }
  }

  private suspend fun contained(what: String, block: suspend () -> Unit) {
    // The install goes on whatever happens here.
    try {
      block()
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Timber.w(e, "Play & Earn $what failed")
    }
  }
}

/** How long a tap on a Play & Earn install view waits for the install manager's start. */
private const val TAP_MILLIS = 60_000L

/** The reason told for a click the backend rejected with no refusal code. */
private const val REFUSED_OTHER = "other"

/** A refusal, or a request the backend rejected as malformed: sending it again changes nothing. */
private fun Throwable.isFinal(): Boolean =
  toPaERefusal() != null || (this as? HttpException)?.code() == HTTP_UNPROCESSABLE

private const val HTTP_UNPROCESSABLE = 422
