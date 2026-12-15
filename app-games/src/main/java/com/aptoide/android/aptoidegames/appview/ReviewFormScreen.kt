package com.aptoide.android.aptoidegames.appview

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.OutlinedTextField
import androidx.compose.material.Text
import androidx.compose.material.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import cm.aptoide.pt.extensions.PreviewDark
import cm.aptoide.pt.extensions.ScreenData
import cm.aptoide.pt.feature_apps.data.randomApp
import cm.aptoide.pt.feature_apps.domain.AppSource.Companion.appendIfRequired
import cm.aptoide.pt.feature_apps.domain.OwnReviewDraft
import cm.aptoide.pt.feature_apps.presentation.AppUiState
import cm.aptoide.pt.feature_apps.presentation.rememberApp
import com.aptoide.android.aptoidegames.AppIconImage
import com.aptoide.android.aptoidegames.BuildConfig
import com.aptoide.android.aptoidegames.R
import com.aptoide.android.aptoidegames.account.DisplayNameDialog
import com.aptoide.android.aptoidegames.account.accountEmailSignInRoute
import com.aptoide.android.aptoidegames.analytics.presentation.withAnalytics
import com.aptoide.android.aptoidegames.design_system.IndeterminateCircularLoading
import com.aptoide.android.aptoidegames.design_system.PrimaryButton
import com.aptoide.android.aptoidegames.design_system.PrimarySmallOutlinedButton
import com.aptoide.android.aptoidegames.design_system.ResizeForKeyboard
import com.aptoide.android.aptoidegames.design_system.announced
import com.aptoide.android.aptoidegames.drawables.icons.getRatingStar
import com.aptoide.android.aptoidegames.theme.AGTypography
import com.aptoide.android.aptoidegames.theme.AptoideTheme
import com.aptoide.android.aptoidegames.theme.Palette
import com.aptoide.android.aptoidegames.toolbar.AppGamesTopBar

private const val PACKAGE_NAME = "packageName"
private const val reviewFormRoute = "appReviewForm/{$PACKAGE_NAME}"
private val REVIEWED_APP_ICON_SIZE = 48.dp

/** A read that failed may do better now; one that answered, or is on its way, is left alone. */
internal fun AppUiState.isWorthAnotherRead() =
  this !is AppUiState.Idle && this !is AppUiState.Loading

fun buildReviewFormRoute(packageName: String) = "appReviewForm/$packageName"

/**
 * The key the form asks for its app under: the one an app view reads it under when it is
 * opened by package name from a list, a link or a notification, so the app already loaded
 * there is the one handed back. An app view opened another way (by a v7 id, by a link name,
 * from an ad row or a rewarded one) has another key, and the form then reads the app once.
 */
internal fun reviewFormAppSource(
  packageName: String,
  marketName: String = BuildConfig.MARKET_NAME,
) = "package_name=$packageName".appendIfRequired(marketName)

/**
 * Where the reader writes a review of an app, or changes the one they wrote. It leaves when
 * the review is sent, and at once where there is nothing to write: nobody signed in, or a
 * build or config without review writing.
 */
fun reviewFormScreen(showSnack: (String) -> Unit) = ScreenData.withAnalytics(
  route = reviewFormRoute,
  screenAnalyticsName = "ReviewForm",
) { arguments, navigate, navigateBack ->
  val packageName = arguments?.getString(PACKAGE_NAME)!!
  val viewModel = rememberReviewForm(packageName)
  val uiState by viewModel.uiState.collectAsState()
  val (appState, reloadApp) = rememberApp(source = reviewFormAppSource(packageName))
  // What was read is kept for as long as the app runs, a failure included: an app that could
  // not be read is asked for again each time the form is entered
  LaunchedEffect(Unit) {
    if (appState.isWorthAnotherRead()) reloadApp()
  }
  val sent = stringResource(R.string.appview_review_form_sent_message)

  LaunchedEffect(uiState) {
    when (uiState) {
      ReviewFormUiState.Sent -> {
        showSnack(sent)
        navigateBack()
      }

      ReviewFormUiState.Closed -> navigateBack()
      else -> Unit
    }
  }

  val editing = uiState as? ReviewFormUiState.Editing
  // The form scrolls in the room above the keyboard, so Send is always within reach
  ResizeForKeyboard()
  Column(modifier = Modifier.fillMaxSize()) {
    AppGamesTopBar(
      navigateBack = navigateBack,
      title = stringResource(
        if (editing?.changes == true) R.string.appview_review_form_edit_title
        else R.string.appview_review_form_title
      ),
    )
    ReviewFormContent(
      uiState = uiState,
      appState = appState,
      onRate = viewModel::rate,
      onWrite = viewModel::write,
      onSend = viewModel::send,
      onRetry = viewModel::load,
      // The form stays under the sign-in, with what was typed, to be sent after it
      onSignIn = { navigate(accountEmailSignInRoute) },
    )
  }
  if (editing?.asksName == true) {
    DisplayNameDialog(
      current = null,
      onSave = viewModel::nameChosen,
      onDismiss = viewModel::nameDismissed,
    )
  }
}

@Composable
internal fun ReviewFormContent(
  uiState: ReviewFormUiState,
  appState: AppUiState,
  onRate: (Int) -> Unit,
  onWrite: (String) -> Unit,
  onSend: () -> Unit,
  onRetry: () -> Unit,
  onSignIn: () -> Unit,
) = when (uiState) {
  ReviewFormUiState.Loading, ReviewFormUiState.Sent, ReviewFormUiState.Closed -> Busy()

  ReviewFormUiState.LoadFailed -> Column(
    modifier = Modifier
      .fillMaxWidth()
      .padding(all = 16.dp),
    verticalArrangement = Arrangement.spacedBy(16.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    Text(
      text = stringResource(R.string.appview_review_form_load_failed_body),
      style = AGTypography.Body,
      color = Palette.White,
    )
    PrimarySmallOutlinedButton(
      onClick = onRetry,
      title = stringResource(R.string.retry_button),
    )
  }

  is ReviewFormUiState.Editing -> Column(
    modifier = Modifier
      .fillMaxSize()
      .verticalScroll(rememberScrollState())
      .padding(all = 16.dp),
    verticalArrangement = Arrangement.spacedBy(16.dp),
  ) {
    ReviewedApp(appState = appState)
    Text(
      text = stringResource(R.string.appview_review_form_rating_label),
      style = AGTypography.InputsL,
      color = Palette.White,
    )
    StarPicker(rating = uiState.rating, enabled = !uiState.busy, onRate = onRate)
    OutlinedTextField(
      modifier = Modifier
        .fillMaxWidth()
        .heightIn(min = 144.dp),
      value = uiState.body,
      onValueChange = onWrite,
      enabled = !uiState.busy,
      label = { Text(text = stringResource(R.string.appview_review_form_body_label)) },
      placeholder = {
        Text(
          text = stringResource(R.string.appview_review_form_body_hint),
          style = AGTypography.DescriptionGames,
          color = Palette.GreyLight,
        )
      },
      shape = RectangleShape,
      textStyle = AGTypography.DescriptionGames.copy(color = Palette.White),
      colors = TextFieldDefaults.outlinedTextFieldColors(
        textColor = Palette.White,
        cursorColor = Palette.White,
        focusedBorderColor = Palette.White,
        unfocusedBorderColor = Palette.White,
        focusedLabelColor = Palette.White,
        unfocusedLabelColor = Palette.GreyLight,
      ),
    )
    val written = uiState.body.codePointCount(0, uiState.body.length)
    val counter = stringResource(
      R.string.appview_review_form_counter_talkback,
      written,
      OwnReviewDraft.MAX_BODY_LENGTH,
    )
    Text(
      modifier = Modifier
        .fillMaxWidth()
        .semantics { contentDescription = counter },
      text = stringResource(
        R.string.appview_review_form_counter,
        written,
        OwnReviewDraft.MAX_BODY_LENGTH,
      ),
      style = AGTypography.Body,
      color = Palette.GreyLight,
      textAlign = TextAlign.End,
    )
    uiState.failure?.let {
      Text(
        modifier = Modifier.announced(),
        text = stringResource(
          when (it) {
            ReviewFormFailure.DAILY_LIMIT ->
              R.string.appview_review_form_failure_daily_limit_body

            ReviewFormFailure.SIGNED_OUT -> R.string.account_failure_signed_out_body
            ReviewFormFailure.NO_CONNECTION -> R.string.account_failure_no_connection_body
            ReviewFormFailure.UNEXPECTED -> R.string.account_failure_unexpected_body
          }
        ),
        style = AGTypography.Body,
        color = Palette.Error,
      )
    }
    if (uiState.busy) {
      Busy()
    } else if (uiState.failure == ReviewFormFailure.SIGNED_OUT) {
      // Sending again would be refused again: the way on is to sign in
      PrimaryButton(
        modifier = Modifier.fillMaxWidth(),
        onClick = onSignIn,
        title = stringResource(R.string.account_sign_in_title),
      )
    } else {
      PrimaryButton(
        modifier = Modifier.fillMaxWidth(),
        onClick = onSend,
        enabled = uiState.canSend,
        title = stringResource(R.string.appview_review_form_send_button),
      )
    }
  }
}

/**
 * The app the review is about. Its room is kept while it is read, so the form under it does
 * not move when it comes; an app that could not be read is left out, and the form is whole
 * without it.
 */
@Composable
private fun ReviewedApp(appState: AppUiState) = when (appState) {
  is AppUiState.Idle -> Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(12.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    // The name stands next to it
    AppIconImage(
      modifier = Modifier.size(REVIEWED_APP_ICON_SIZE),
      data = appState.app.icon,
      contentDescription = null,
    )
    Text(
      modifier = Modifier.weight(1f),
      text = appState.app.name,
      style = AGTypography.DescriptionGames,
      fontWeight = FontWeight.Bold,
      color = Palette.White,
      maxLines = 2,
      overflow = TextOverflow.Ellipsis,
    )
  }

  AppUiState.Loading -> Spacer(modifier = Modifier.height(REVIEWED_APP_ICON_SIZE))
  else -> Unit
}

/** Five stars to tap, each a button of its own: the one tapped and those before it fill. */
@Composable
private fun StarPicker(
  rating: Int,
  enabled: Boolean,
  onRate: (Int) -> Unit,
) = Row(modifier = Modifier.selectableGroup()) {
  repeat(5) { index ->
    val stars = index + 1
    val description =
      pluralStringResource(R.plurals.appview_review_stars_talkback, stars, stars)
    Box(
      modifier = Modifier
        .size(48.dp)
        .clickable(enabled = enabled, role = Role.RadioButton) { onRate(stars) }
        .semantics {
          contentDescription = description
          selected = stars == rating
        },
      contentAlignment = Alignment.Center,
    ) {
      Image(
        imageVector = getRatingStar(if (stars <= rating) Palette.Primary else Palette.Grey),
        contentDescription = null,
        modifier = Modifier.size(32.dp),
      )
    }
  }
}

@Composable
private fun Busy() = Box(
  modifier = Modifier
    .fillMaxWidth()
    .padding(vertical = 16.dp),
  contentAlignment = Alignment.Center,
) {
  IndeterminateCircularLoading(color = Palette.Primary)
}

@PreviewDark
@Composable
private fun ReviewFormPreview() {
  AptoideTheme {
    ReviewFormContent(
      uiState = ReviewFormUiState.Editing(
        rating = 4,
        body = "Fun for a while, then the same levels again.",
        failure = ReviewFormFailure.DAILY_LIMIT,
      ),
      appState = AppUiState.Idle(randomApp),
      onRate = {},
      onWrite = {},
      onSend = {},
      onRetry = {},
      onSignIn = {},
    )
  }
}
