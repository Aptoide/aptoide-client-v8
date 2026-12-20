package com.aptoide.android.aptoidegames.play_and_earn.presentation.analytics

import com.aptoide.android.aptoidegames.analytics.AnalyticsSender
import com.aptoide.android.aptoidegames.analytics.GenericAnalytics

/** Play & Earn analytics that keep every event they are sent, in order. */
internal class RecordingPaEAnalytics {
  val logged = mutableListOf<Pair<String, Map<String, Any?>?>>()

  val analytics = PaEAnalytics(
    GenericAnalytics(object : AnalyticsSender {
      override fun logEvent(name: String, params: Map<String, Any?>?) {
        logged += name to params
      }
    })
  )

  fun named(name: String) = logged.filter { it.first == name }.map { it.second }
}

/** Play & Earn analytics that send nowhere, for tests about something else. */
internal fun silentPaEAnalytics() = RecordingPaEAnalytics().analytics
