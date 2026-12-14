package com.aptoide.android.aptoidegames.paging

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import cm.aptoide.pt.feature_apps.presentation.AppsListUiState
import cm.aptoide.pt.feature_editorial.presentation.ArticleListUiState
import com.aptoide.android.aptoidegames.R
import com.aptoide.android.aptoidegames.design_system.IndeterminateCircularLoading
import com.aptoide.android.aptoidegames.design_system.PrimarySmallOutlinedButton
import com.aptoide.android.aptoidegames.theme.Palette

/**
 * Whether a list of [totalItems] rows, the last one on screen being [lastVisibleIndex], is
 * close enough to its end to ask for the rows after it: with [ROWS_AHEAD] or fewer left
 * below the screen, so that they are there before the user reaches them.
 */
internal fun nearsItsEnd(lastVisibleIndex: Int?, totalItems: Int): Boolean =
  lastVisibleIndex != null && totalItems - 1 - lastVisibleIndex <= ROWS_AHEAD

private const val ROWS_AHEAD = 5

/**
 * Whether a list asks by itself for the rows after the ones it shows. Not after a read of
 * them failed: then it shows a way to ask again, and leaves it to the user.
 */
internal fun asksForMore(
  nearsItsEnd: Boolean,
  hasMore: Boolean,
  loadingMore: Boolean,
  loadMoreFailed: Boolean,
): Boolean = nearsItsEnd && hasMore && !loadingMore && !loadMoreFailed

/** [asksForMore] for a list of apps. One that does not page never has more, so never asks. */
internal fun AppsListUiState.Idle.asksForMore(nearsItsEnd: Boolean): Boolean =
  asksForMore(nearsItsEnd, hasMore, loadingMore, loadMoreFailed)

/** [asksForMore] for a list of articles. */
internal fun ArticleListUiState.Idle.asksForMore(nearsItsEnd: Boolean): Boolean =
  asksForMore(nearsItsEnd, hasMore, loadingMore, loadMoreFailed)

/** What a list that pages shows under its last row. */
internal enum class MoreRow { LOADING, RETRY }

/** The row under a list: none at rest, and none once there is nothing more to read. */
internal fun moreRow(loadingMore: Boolean, loadMoreFailed: Boolean): MoreRow? = when {
  loadingMore -> MoreRow.LOADING
  loadMoreFailed -> MoreRow.RETRY
  else -> null
}

/** Whether the list of [listState] [nearsItsEnd], as it is scrolled and as it grows. */
@Composable
internal fun rememberNearsItsEnd(listState: LazyListState): State<Boolean> =
  remember(listState) {
    derivedStateOf {
      val layout = listState.layoutInfo
      nearsItsEnd(layout.visibleItemsInfo.lastOrNull()?.index, layout.totalItemsCount)
    }
  }

/**
 * The [row] under the last row of a list that pages: a spinner while more is on its way, a
 * way to [ask again][onRetry] after it failed to come.
 */
internal fun LazyListScope.moreRowItem(
  row: MoreRow?,
  onRetry: () -> Unit,
) {
  if (row == null) return
  item(key = "more-rows") {
    Box(
      modifier = Modifier
        .fillMaxWidth()
        .padding(vertical = 16.dp),
      contentAlignment = Alignment.Center,
    ) {
      when (row) {
        MoreRow.LOADING -> IndeterminateCircularLoading(size = 32.dp, color = Palette.Primary)
        MoreRow.RETRY -> PrimarySmallOutlinedButton(
          onClick = onRetry,
          title = stringResource(R.string.retry_button),
        )
      }
    }
  }
}
