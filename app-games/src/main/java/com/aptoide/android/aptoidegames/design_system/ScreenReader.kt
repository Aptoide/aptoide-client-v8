package com.aptoide.android.aptoidegames.design_system

import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics

/** A title of a screen or of a part of it: a screen reader can go from one to the next. */
fun Modifier.asHeading(): Modifier = semantics { heading() }

/**
 * A text that says what came of something the reader did. A screen reader reads it out when
 * it appears or changes, after what it was saying and without moving from where it is.
 */
fun Modifier.announced(): Modifier = semantics { liveRegion = LiveRegionMode.Polite }
