package com.aptoide.android.aptoidegames.home

import androidx.lifecycle.ViewModel
import cm.aptoide.pt.install_manager.InstallManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import javax.inject.Inject

/**
 * The packages on the phone as they were when a visit to a screen began.
 *
 * A screen that hides installed apps asks with the same [of] visit for as long as the user
 * stays, so an app installed from the screen does not vanish from under the user's finger.
 * A new visit reads the phone again. A phone that cannot be read counts as having nothing,
 * so that nothing is hidden by mistake.
 */
internal class InstalledSnapshot(private val read: suspend () -> Set<String>) {
  private val mutex = Mutex()

  @Volatile
  private var taken: Pair<String, Set<String>>? = null

  /** What [visit] was already told, without reading the phone: null when it was not yet. */
  fun known(visit: String): Set<String>? = taken?.takeIf { it.first == visit }?.second

  suspend fun of(visit: String): Set<String> = known(visit) ?: mutex.withLock {
    known(visit) ?: readOrNothing().also { taken = visit to it }
  }

  private suspend fun readOrNothing(): Set<String> = try {
    read()
  } catch (e: CancellationException) {
    throw e
  } catch (_: Exception) {
    emptySet()
  }
}

@HiltViewModel
internal class InstalledSnapshotProvider @Inject constructor(
  installManager: InstallManager,
) : ViewModel() {
  // Asking for the installed apps reads every package of the phone: once, off the main thread
  val snapshot = InstalledSnapshot {
    withContext(Dispatchers.IO) {
      installManager.installedApps.mapTo(HashSet()) { it.packageName }
    }
  }
}
