package com.aptoide.android.aptoidegames.installer.presentation

import cm.aptoide.pt.download_view.presentation.DownloadUiState
import cm.aptoide.pt.feature_apps.domain.NotInstallableException
import cm.aptoide.pt.feature_apps.presentation.AppUiState
import cm.aptoide.pt.feature_apps.presentation.toAppUiState

/**
 * Whether the app view has something to say about an install stopped by this: the new
 * services refuse the app (not in the catalog, removed, not served in this country, for
 * older users), or list no files this device can install it from. Trying again cannot change
 * any of those. A connection or a server that failed is not one of them: trying again can
 * work, and the app view would have nothing to add.
 *
 * The refusals of the catalog are the ones the app view itself turns into a screen, so they
 * are asked of [toAppUiState] instead of being listed a second time.
 */
fun Throwable?.isExplainedByAppView(): Boolean =
  this is NotInstallableException || this?.toAppUiState() is AppUiState.Unavailable

/**
 * The click to run instead of trying this failed install again, or null to keep the retry.
 * A list only learns that its app is refused when its install is tapped; the row then sends
 * the user to the app view, where the reason is told, if it has one to open.
 *
 * [alreadyDiverted] is a row that sends its installs to the app view before the tap - see
 * [appViewDiversion]. It never starts an install, so it is left as it is.
 */
fun DownloadUiState?.refusalDiversion(
  onNavigateToAppView: (() -> Unit)?,
  alreadyDiverted: Boolean,
): (() -> Unit)? = onNavigateToAppView?.takeIf {
  !alreadyDiverted && (this as? DownloadUiState.Error)?.cause.isExplainedByAppView()
}

/**
 * What a row remembers of a tap on its own button, so that the app view opens by itself only
 * for the tap that was refused. A row that is shown again - the user came back from the app
 * view, or scrolled away and back - starts with nothing remembered: its install is still
 * refused, and the app view is then opened from its button.
 *
 * A tap is not kept for ever. One that changed nothing - the user dismissed the dialog it
 * opened - would otherwise still be waiting when another row of the same app, which shares
 * this one's install state, is refused later, and both rows would open the app view.
 */
class RowTap(private val now: () -> Long = { System.nanoTime() / NANOS_PER_MILLI }) {
  private var tappedAt: Long? = null

  /** The row's button started, or tried again, an install. */
  fun tapped() {
    tappedAt = now()
  }

  /**
   * Called when the state of the install changes, with what [refusalDiversion] says of the
   * new one: the first change after a tap is its answer. Returns the app view to open now,
   * which is only ever for a recent tap that ended refused, and forgets the tap either way.
   */
  fun answeredBy(refusal: (() -> Unit)?): (() -> Unit)? {
    val waiting = tappedAt?.let { now() - it <= ANSWER_WINDOW_MILLIS } == true
    tappedAt = null
    return refusal.takeIf { waiting }
  }

  private companion object {
    // Longer than any read of an app's files takes to fail or to answer
    const val ANSWER_WINDOW_MILLIS = 60_000L
    const val NANOS_PER_MILLI = 1_000_000L
  }
}
