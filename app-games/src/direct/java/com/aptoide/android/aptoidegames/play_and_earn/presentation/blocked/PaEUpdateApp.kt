package com.aptoide.android.aptoidegames.play_and_earn.presentation.blocked

import androidx.compose.runtime.Composable
import cm.aptoide.pt.feature_apps.domain.AppSource
import com.aptoide.android.aptoidegames.BuildConfig
import com.aptoide.android.aptoidegames.appview.buildAppViewRoute

/**
 * "Update now" on a refusal for an app too old (AND-1007): this app's own page in the store,
 * whose button updates it, as the Updates list does. Google Play builds open Play instead.
 */
@Composable
fun rememberPaEUpdateApp(navigate: (String) -> Unit): () -> Unit = {
  navigate(buildAppViewRoute(AppSource.of(appId = null, packageName = BuildConfig.APPLICATION_ID)))
}
