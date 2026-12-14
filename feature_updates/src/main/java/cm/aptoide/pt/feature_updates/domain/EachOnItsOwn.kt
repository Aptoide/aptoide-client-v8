package cm.aptoide.pt.feature_updates.domain

import kotlinx.coroutines.CancellationException
import timber.log.Timber

/**
 * Runs [action] on each of these in turn. One it fails on costs only itself: the updates
 * installed without the user asking go one after the other, the store's own among them, and
 * one that cannot be installed - a file the installer refuses, a version that is not newer,
 * a download already under way - must not cost the ones after it theirs.
 */
internal suspend fun <T> Iterable<T>.eachOnItsOwn(action: suspend (T) -> Unit) {
  forEach {
    try {
      action(it)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Timber.w(e)
    }
  }
}
