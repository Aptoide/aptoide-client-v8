package com.aptoide.android.aptoidegames.newservices

import cm.aptoide.pt.feature_apps.data.deviceapi.DeviceApiAppsDataSource.Companion.SORT_ALPHA
import cm.aptoide.pt.feature_apps.data.deviceapi.DeviceApiAppsDataSource.Companion.SORT_DOWNLOADS
import cm.aptoide.pt.feature_apps.data.deviceapi.DeviceApiAppsDataSource.Companion.SORT_LATEST
import cm.aptoide.pt.feature_apps.data.deviceapi.DeviceApiAppsDataSource.Companion.SORT_TRENDING

/** The sort of the new services closest to a sort named the v7 way, downloads if none is. */
internal fun String.toNewServicesSort(): String = when {
  contains("trending", ignoreCase = true) -> SORT_TRENDING
  contains("download", ignoreCase = true) -> SORT_DOWNLOADS
  contains("alpha", ignoreCase = true) -> SORT_ALPHA
  contains("latest", ignoreCase = true) ||
    contains("updated", ignoreCase = true) ||
    contains("added", ignoreCase = true) -> SORT_LATEST

  else -> SORT_DOWNLOADS
}
