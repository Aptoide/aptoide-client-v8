package com.aptoide.android.aptoidegames.play_and_earn.presentation.blocked

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.core.net.toUri
import com.aptoide.android.aptoidegames.BuildConfig
import timber.log.Timber

/**
 * "Update now" on a refusal for an app too old (AND-1007): Google Play updates this build, so
 * the button opens this app's page on Play (its app when there is one, else the web page).
 */
@Composable
fun rememberPaEUpdateApp(@Suppress("UNUSED_PARAMETER") navigate: (String) -> Unit): () -> Unit {
  val context = LocalContext.current
  return { context.openOwnPlayPage() }
}

private fun Context.openOwnPlayPage() {
  val id = BuildConfig.APPLICATION_ID
  val pages = listOf(
    "market://details?id=$id",
    "https://play.google.com/store/apps/details?id=$id",
  )
  for (page in pages) {
    try {
      val intent = Intent(Intent.ACTION_VIEW, page.toUri())
      startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
      return
    } catch (e: ActivityNotFoundException) {
      Timber.d("No app opens $page")
    }
  }
}
