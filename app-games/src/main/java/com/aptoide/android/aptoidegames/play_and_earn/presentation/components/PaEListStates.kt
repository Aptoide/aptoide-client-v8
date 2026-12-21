package com.aptoide.android.aptoidegames.play_and_earn.presentation.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import cm.aptoide.pt.extensions.PreviewDark
import com.aptoide.android.aptoidegames.design_system.IndeterminateCircularLoading
import com.aptoide.android.aptoidegames.error_views.GenericErrorView
import com.aptoide.android.aptoidegames.error_views.NoConnectionView
import com.aptoide.android.aptoidegames.theme.AptoideTheme
import com.aptoide.android.aptoidegames.theme.Palette

/**
 * AND-1013 (C9): what a Play & Earn list area (the hub's games, a game's Rewards tab) draws when
 * it has no list to draw, so it is never a blank area. The areas sit in scrolling screens, so the
 * messages get a fixed height: the error views lay themselves out by weights.
 */
@Composable
fun PaEListLoading(modifier: Modifier = Modifier) {
  Box(
    modifier = modifier
      .fillMaxWidth()
      .padding(vertical = 44.dp),
    contentAlignment = Alignment.Center,
  ) {
    IndeterminateCircularLoading(color = Palette.Primary)
  }
}

/** The no-connection message, with Retry. */
@Composable
fun PaEListNoConnection(onRetry: () -> Unit, modifier: Modifier = Modifier) {
  NoConnectionView(onRetryClick = onRetry, modifier = modifier.listMessageSize())
}

/** The generic error, with Retry. */
@Composable
fun PaEListError(onRetry: () -> Unit, modifier: Modifier = Modifier) {
  GenericErrorView(onRetryClick = onRetry, modifier = modifier.listMessageSize())
}

/** A list with nothing in it: the caller's [title] and [subtitle], with Retry. */
@Composable
fun PaEListEmpty(
  title: String,
  subtitle: String,
  onRetry: () -> Unit,
  modifier: Modifier = Modifier,
) {
  GenericErrorView(
    onRetryClick = onRetry,
    modifier = modifier.listMessageSize(),
    title = title,
    subtitle = subtitle,
  )
}

private fun Modifier.listMessageSize() = fillMaxWidth().height(LIST_MESSAGE_HEIGHT)

private val LIST_MESSAGE_HEIGHT = 420.dp

@PreviewDark
@Composable
private fun PaEListStatesPreview() {
  AptoideTheme {
    PaEListNoConnection(onRetry = {})
  }
}
