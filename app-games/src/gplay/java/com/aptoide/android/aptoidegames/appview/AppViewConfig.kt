package com.aptoide.android.aptoidegames.appview

import com.aptoide.android.aptoidegames.BuildConfig

// The new services return the apps related to one; shown once the Play build reads them
internal val APPVIEW_SHOWS_RELATED_APPS: Boolean = BuildConfig.NEW_SERVICES_ENABLED

// The Play build routes an app by the source it was opened with, v7 ids to v7
internal const val APPVIEW_OPENS_BY_PACKAGE: Boolean = false
