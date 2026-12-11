package com.aptoide.android.aptoidegames.appview

// The direct builds have no related apps of their own on the app view
internal val APPVIEW_SHOWS_RELATED_APPS: Boolean = false

// A card of a v7 list opens its app by package while the app view reads the new services,
// which know no v7 id
internal const val APPVIEW_OPENS_BY_PACKAGE: Boolean = true
