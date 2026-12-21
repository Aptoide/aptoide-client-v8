package com.aptoide.android.aptoidegames.feature_apps.presentation

import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.lazy.LazyListItemInfo
import androidx.compose.foundation.lazy.LazyListLayoutInfo
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned

/**
 * What a list that reports its items as seen is given: its [listState], and the [modifier] it
 * must carry, by which it knows whether it is on screen itself. A list that takes the state
 * and not the modifier never reports anything.
 */
class ImpressionTracking internal constructor(
  val listState: LazyListState,
  val modifier: Modifier,
)

/**
 * Creates and remembers the [ImpressionTracking] of a list: [onItemVisible] is called exactly
 * once per item index, when the item is among the list's visible items while the list itself
 * is on screen.
 *
 * The list's own visible items are not enough: a row inside the home has them as soon as the
 * home lays it out, which it does ahead of time, below the fold. So the list itself must also
 * be on screen ([listIsOnScreen]). An item counts the moment both hold: there is no minimum
 * time on screen.
 *
 * The list must carry [ImpressionTracking.modifier]: without it nothing is ever reported.
 *
 * The set of already-seen indices is persisted via [rememberSaveable], so impressions
 * are not re-sent on recomposition or when navigating back to the screen.
 */
@Composable
fun rememberImpressionTracking(
  onItemVisible: (Int) -> Unit = {},
): ImpressionTracking = rememberImpressionTracking(
  itemCounts = { _, _ -> true },
  onItemVisible = onItemVisible,
)

/**
 * The same, for a list whose visible items do not all count: an item is reported only when
 * [itemCounts] says so of it in the list's layout (a column of several ads that only peeks at
 * the end, for one).
 */
@Composable
internal fun rememberImpressionTracking(
  itemCounts: (layout: LazyListLayoutInfo, item: LazyListItemInfo) -> Boolean,
  onItemVisible: (Int) -> Unit,
): ImpressionTracking {
  val lazyListState = rememberLazyListState()
  val impressionsSent = rememberSaveable(
    saver = listSaver(
      save = { it.toList() },
      restore = { it.toMutableSet() }
    )
  ) { mutableSetOf<Int>() }
  val report by rememberUpdatedState(onItemVisible)
  val counts by rememberUpdatedState(itemCounts)
  var listOnScreen by remember { mutableStateOf(false) }
  LaunchedEffect(lazyListState) {
    snapshotFlow {
      val layout = lazyListState.layoutInfo
      listOnScreen to layout.visibleItemsInfo.filter { counts(layout, it) }.map { it.index }
    }.collect { (onScreen, visibleIndices) ->
      itemsToReport(onScreen, visibleIndices, impressionsSent).forEach { index ->
        impressionsSent.add(index)
        report(index)
      }
    }
  }
  val modifier = remember(lazyListState) {
    Modifier.onGloballyPositioned { coordinates ->
      val visible = coordinates.boundsInWindow()
      listOnScreen = coordinates.isAttached && listIsOnScreen(
        sideways = lazyListState.layoutInfo.orientation == Orientation.Horizontal,
        width = coordinates.size.width,
        height = coordinates.size.height,
        visibleWidth = visible.width,
        visibleHeight = visible.height,
      )
    }
  }
  return remember(modifier) { ImpressionTracking(lazyListState, modifier) }
}

/**
 * Whether a list shows enough for its visible items to count as seen. Of the side its items
 * do not scroll along (the height of a [sideways] row, the width of a list that runs down the
 * screen) at least half must be inside the window; of the other, any part. A list with no
 * size is not on screen.
 */
internal fun listIsOnScreen(
  sideways: Boolean,
  width: Int,
  height: Int,
  visibleWidth: Float,
  visibleHeight: Float,
): Boolean {
  if (width <= 0 || height <= 0 || visibleWidth <= 0f || visibleHeight <= 0f) return false
  return if (sideways) visibleHeight * 2 >= height else visibleWidth * 2 >= width
}

/**
 * The items to report as seen now: the [visible] ones not [sent] yet, and none while the list
 * is not on screen.
 */
internal fun itemsToReport(listOnScreen: Boolean, visible: List<Int>, sent: Set<Int>): List<Int> =
  if (listOnScreen) visible.filter { it !in sent } else emptyList()
