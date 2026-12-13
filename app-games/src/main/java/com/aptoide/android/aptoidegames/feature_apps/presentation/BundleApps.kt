package com.aptoide.android.aptoidegames.feature_apps.presentation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import cm.aptoide.pt.feature_apps.presentation.AppsListUiState
import cm.aptoide.pt.feature_apps.presentation.rememberAppsByTag
import cm.aptoide.pt.feature_home.domain.Bundle
import cm.aptoide.pt.feature_home.domain.BundleContent

/**
 * The apps a row of apps holds, when the home that listed the row said them: null for a row
 * that reads its own, as every row of v7 does.
 */
internal fun Bundle.heldApps(): AppsListUiState.Idle? =
  (content as? BundleContent.Apps)?.let { AppsListUiState.Idle(apps = it.apps) }

/** The apps of a row: the ones it holds, or else the ones read by its tag. */
@Composable
internal fun rememberBundleApps(bundle: Bundle): AppsListUiState {
  val held = remember(bundle.content) { bundle.heldApps() }
  return if (held != null) {
    held
  } else {
    val (uiState, _) = rememberAppsByTag(bundle.tag, bundle.timestamp)
    uiState
  }
}
