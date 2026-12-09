package com.aptoide.android.aptoidegames.error_views

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import cm.aptoide.pt.extensions.PreviewDark
import cm.aptoide.pt.feature_apps.presentation.AppUnavailable
import com.aptoide.android.aptoidegames.R
import com.aptoide.android.aptoidegames.home.translateOrKeep
import com.aptoide.android.aptoidegames.theme.AptoideTheme

/**
 * An app that is not to be had, with the reason the service gave. Trying again would get
 * the same answer, so the one way out is back to where the user came from.
 */
@Composable
fun AppUnavailableView(
  reason: AppUnavailable,
  onBackClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  GenericErrorView(
    onRetryClick = onBackClick,
    modifier = modifier,
    title = when (reason) {
      is AppUnavailable.Removed -> stringResource(R.string.appview_unavailable_removed_title)
      AppUnavailable.Country -> stringResource(R.string.appview_unavailable_country_title)
      is AppUnavailable.AgeRestricted -> reason.age
        ?.let { stringResource(R.string.appview_unavailable_age_title, it) }
        ?: stringResource(R.string.appview_unavailable_age_unknown_title)

      AppUnavailable.NotFound -> stringResource(R.string.appview_unavailable_not_found_title)
    },
    // The reason is the service's own words, in the language asked for when it has them
    subtitle = (reason as? AppUnavailable.Removed)?.reason
      ?.takeIf { it.isNotBlank() }
      ?.translateOrKeep(LocalContext.current)
      ?.take(REASON_MAX_LENGTH),
    actionTitle = stringResource(R.string.go_back_button),
  )
}

// A reason is a sentence or two; whatever else the service sends, the screen stays a screen
private const val REASON_MAX_LENGTH = 300

@PreviewDark
@Composable
private fun AppUnavailableRemovedPreview() {
  AptoideTheme {
    AppUnavailableView(
      reason = AppUnavailable.Removed("Removed at the request of its developer."),
      onBackClick = {},
    )
  }
}

@PreviewDark
@Composable
private fun AppUnavailableAgePreview() {
  AptoideTheme {
    AppUnavailableView(reason = AppUnavailable.AgeRestricted(18), onBackClick = {})
  }
}
