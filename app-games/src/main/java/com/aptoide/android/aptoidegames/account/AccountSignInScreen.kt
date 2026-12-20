package com.aptoide.android.aptoidegames.account

import android.util.Patterns
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import cm.aptoide.pt.extensions.PreviewDark
import cm.aptoide.pt.extensions.ScreenData
import com.aptoide.android.aptoidegames.R
import com.aptoide.android.aptoidegames.UrlActivity
import com.aptoide.android.aptoidegames.analytics.presentation.withAnalytics
import com.aptoide.android.aptoidegames.design_system.CodeTextField
import com.aptoide.android.aptoidegames.design_system.EmailTextField
import com.aptoide.android.aptoidegames.design_system.IndeterminateCircularLoading
import com.aptoide.android.aptoidegames.design_system.PrimaryButton
import com.aptoide.android.aptoidegames.design_system.PrimaryTextButton
import com.aptoide.android.aptoidegames.design_system.announced
import com.aptoide.android.aptoidegames.design_system.asHeading
import com.aptoide.android.aptoidegames.error_views.GenericErrorView
import com.aptoide.android.aptoidegames.play_and_earn.presentation.analytics.PaESignInSource
import com.aptoide.android.aptoidegames.play_and_earn.presentation.analytics.rememberPaEAnalytics
import com.aptoide.android.aptoidegames.play_and_earn.presentation.sign_in.GoogleSignInEventHandler
import com.aptoide.android.aptoidegames.play_and_earn.presentation.sign_in.GoogleSignInUiState
import com.aptoide.android.aptoidegames.play_and_earn.presentation.sign_in.GoogleSignInViewModel
import com.aptoide.android.aptoidegames.play_and_earn.presentation.sign_in.signInErrorMessage
import com.aptoide.android.aptoidegames.terms_and_conditions.ppUrl
import com.aptoide.android.aptoidegames.terms_and_conditions.tcUrl
import com.aptoide.android.aptoidegames.theme.AGTypography
import com.aptoide.android.aptoidegames.theme.AptoideTheme
import com.aptoide.android.aptoidegames.theme.Palette
import com.aptoide.android.aptoidegames.toolbar.AppGamesTopBar

/**
 * The one sign-in screen, where there is a choice to make: by email, into the Aptoide
 * account, or by Google, into the wallet of Play & Earn. Opened from Settings by whoever is
 * signed in to neither, in a build that shows Play & Earn.
 */
const val accountSignInRoute = "accountSignIn"

/** The same screen without the choice: by email alone. */
const val accountEmailSignInRoute = "accountEmailSignIn"

fun accountSignInScreen() = ScreenData.withAnalytics(
  route = accountSignInRoute,
  screenAnalyticsName = "AccountSignIn",
) { _, _, navigateBack ->
  AccountSignInScreen(offersGoogle = true, navigateBack = navigateBack)
}

fun accountEmailSignInScreen() = ScreenData.withAnalytics(
  route = accountEmailSignInRoute,
  screenAnalyticsName = "AccountEmailSignIn",
) { _, _, navigateBack ->
  AccountSignInScreen(offersGoogle = false, navigateBack = navigateBack)
}

@Composable
private fun AccountSignInScreen(
  offersGoogle: Boolean,
  navigateBack: () -> Unit,
) {
  val context = LocalContext.current
  val viewModel = hiltViewModel<AccountSignInViewModel>()
  val uiState by viewModel.uiState.collectAsState()
  // The choice is made once; a rotation or a return to the screen does not ask again
  var byEmail by rememberSaveable { mutableStateOf(!offersGoogle) }

  LaunchedEffect(uiState) {
    if (uiState == AccountSignInUiState.Done) navigateBack()
  }
  // Back goes a step at a time: from the code to the address, from the address to the choice
  // where there was one, and from there out. The system's back does what the arrow does
  val onCodeStep = uiState is AccountSignInUiState.Code
  val onIdleEmailStep = (uiState as? AccountSignInUiState.Email)?.busy == false
  val backToChoice = offersGoogle && byEmail && onIdleEmailStep
  val back = {
    when {
      onCodeStep -> viewModel.changeEmail()
      backToChoice -> byEmail = false
      else -> navigateBack()
    }
  }
  BackHandler(enabled = onCodeStep || backToChoice, onBack = back)

  Column(modifier = Modifier.fillMaxSize()) {
    AppGamesTopBar(
      navigateBack = back,
      title = stringResource(R.string.account_sign_in_title),
    )
    if (byEmail) {
      AccountEmailSignInContent(
        uiState = uiState,
        onRequestCode = viewModel::requestCode,
        onSubmitCode = viewModel::submitCode,
        onResendCode = viewModel::resendCode,
        onChangeEmail = viewModel::changeEmail,
        onTermsClick = { UrlActivity.open(context, tcUrl) },
        onPrivacyClick = { UrlActivity.open(context, ppUrl) },
      )
    } else {
      // The wallet signs in as it always has: its own view model, its own events
      val googleViewModel = hiltViewModel<GoogleSignInViewModel>()
      val googleState by googleViewModel.uiState.collectAsState()
      val playAndEarnAnalytics = rememberPaEAnalytics()
      GoogleSignInEventHandler(onSuccess = navigateBack)
      when (val state = googleState) {
        is GoogleSignInUiState.Error -> GenericErrorView(
          onRetryClick = googleViewModel::reset,
          // AND-1009: what failed, in one sentence.
          title = stringResource(signInErrorMessage(state.reason)),
          subtitle = null,
        )
        is GoogleSignInUiState.HandleAuthorization -> AccountBusy()
        GoogleSignInUiState.Idle,
        GoogleSignInUiState.Success -> AccountSignInChoice(
          onEmailClick = { byEmail = true },
          onGoogleClick = {
            playAndEarnAnalytics.sendPaEGoogleLoginClick(PaESignInSource.ACCOUNT)
            googleViewModel.signIn(context, PaESignInSource.ACCOUNT)
          },
        )
      }
    }
  }
}

@Composable
private fun AccountSignInChoice(
  onEmailClick: () -> Unit,
  onGoogleClick: () -> Unit,
) {
  Column(
    modifier = Modifier
      .fillMaxSize()
      .verticalScroll(rememberScrollState())
      .padding(horizontal = 24.dp, vertical = 32.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(24.dp),
  ) {
    Text(
      text = stringResource(R.string.account_sign_in_play_and_earn_body),
      style = AGTypography.SubHeadingS,
      color = Palette.White,
      textAlign = TextAlign.Center,
    )
    PrimaryButton(
      onClick = onEmailClick,
      modifier = Modifier.fillMaxWidth(),
      title = stringResource(R.string.account_sign_in_email_button),
    )
    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Image(
        painter = painterResource(R.drawable.google_sign_in_button),
        contentDescription = stringResource(R.string.account_sign_in_google_talkback),
        modifier = Modifier.clickable(role = Role.Button, onClick = onGoogleClick),
        contentScale = ContentScale.Fit,
      )
      Text(
        text = stringResource(R.string.account_sign_in_google_body),
        style = AGTypography.Body,
        color = Palette.GreyLight,
        textAlign = TextAlign.Center,
      )
    }
  }
}

@Composable
internal fun AccountEmailSignInContent(
  uiState: AccountSignInUiState,
  onRequestCode: (email: String) -> Unit,
  onSubmitCode: (code: String) -> Unit,
  onResendCode: () -> Unit,
  onChangeEmail: () -> Unit,
  onTermsClick: () -> Unit,
  onPrivacyClick: () -> Unit,
) {
  // Kept across the two steps, so that going back to the address finds it as it was typed
  var email by rememberSaveable { mutableStateOf("") }

  Column(
    modifier = Modifier
      .fillMaxSize()
      .verticalScroll(rememberScrollState())
      .padding(horizontal = 24.dp, vertical = 32.dp),
    verticalArrangement = Arrangement.spacedBy(16.dp),
  ) {
    when (uiState) {
      is AccountSignInUiState.Email -> EmailStep(
        email = email,
        step = uiState,
        onEmailChange = { email = it },
        onRequestCode = { onRequestCode(email) },
        onTermsClick = onTermsClick,
        onPrivacyClick = onPrivacyClick,
      )

      is AccountSignInUiState.Code -> CodeStep(
        step = uiState,
        onSubmitCode = onSubmitCode,
        onResendCode = onResendCode,
        onChangeEmail = onChangeEmail,
      )

      AccountSignInUiState.Done -> AccountBusy()
    }
  }
}

@Composable
private fun EmailStep(
  email: String,
  step: AccountSignInUiState.Email,
  onEmailChange: (String) -> Unit,
  onRequestCode: () -> Unit,
  onTermsClick: () -> Unit,
  onPrivacyClick: () -> Unit,
) {
  Text(
    modifier = Modifier.asHeading(),
    text = stringResource(R.string.account_sign_in_email_title),
    style = AGTypography.Title,
    color = Palette.White,
  )
  Text(
    text = stringResource(R.string.account_sign_in_email_body),
    style = AGTypography.SubHeadingS,
    color = Palette.White,
  )
  EmailTextField(
    value = email,
    isError = step.failure == AccountSignInFailure.INVALID_EMAIL,
    onValueChange = onEmailChange,
    label = stringResource(R.string.account_sign_in_email_label),
  )
  step.failure?.let { AccountFailureText(text = stringResource(it.text)) }
  if (step.busy) {
    AccountBusy()
  } else {
    PrimaryButton(
      onClick = onRequestCode,
      modifier = Modifier.fillMaxWidth(),
      enabled = email.looksLikeAnEmail(),
      title = stringResource(R.string.account_sign_in_email_send_button),
    )
  }
  Text(
    text = legalText(onTermsClick = onTermsClick, onPrivacyClick = onPrivacyClick),
    style = AGTypography.Body,
    color = Palette.GreyLight,
  )
}

@Composable
private fun CodeStep(
  step: AccountSignInUiState.Code,
  onSubmitCode: (String) -> Unit,
  onResendCode: () -> Unit,
  onChangeEmail: () -> Unit,
) {
  var code by rememberSaveable { mutableStateOf("") }
  // The code as it was when something was last asked of it. A failure is about that one:
  // once another is typed over it, it says nothing of what is there
  var asked by rememberSaveable { mutableStateOf("") }
  val failure = step.failure.takeIf { code == asked }

  Text(
    modifier = Modifier.asHeading(),
    text = stringResource(R.string.account_sign_in_code_title),
    style = AGTypography.Title,
    color = Palette.White,
  )
  Text(
    text = stringResource(R.string.account_sign_in_code_body, step.email),
    style = AGTypography.SubHeadingS,
    color = Palette.White,
  )
  CodeTextField(
    value = code,
    label = stringResource(R.string.account_sign_in_code_label),
    isError = failure == AccountSignInFailure.WRONG_OR_EXPIRED_CODE,
    onValueChange = { code = it },
    enabled = !step.busy,
  )
  failure?.let { AccountFailureText(text = stringResource(it.text)) }
  if (step.busy) {
    AccountBusy()
  } else {
    PrimaryButton(
      onClick = {
        asked = code
        onSubmitCode(code)
      },
      modifier = Modifier.fillMaxWidth(),
      enabled = code.length == CODE_LENGTH,
      title = stringResource(R.string.account_sign_in_code_confirm_button),
    )
    if (step.resendIn > 0) {
      Text(
        text = stringResource(R.string.account_sign_in_code_resend_wait_body, step.resendIn),
        style = AGTypography.Body,
        color = Palette.GreyLight,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth(),
      )
    } else {
      PrimaryTextButton(
        onClick = {
          asked = code
          onResendCode()
        },
        text = stringResource(R.string.account_sign_in_code_resend_button),
      )
    }
    PrimaryTextButton(
      onClick = onChangeEmail,
      text = stringResource(R.string.account_sign_in_code_change_email_button),
    )
  }
}

@Composable
internal fun AccountFailureText(text: String) = Text(
  modifier = Modifier.announced(),
  text = text,
  style = AGTypography.Body,
  color = Palette.Error,
)

@Composable
internal fun AccountBusy() = Column(
  modifier = Modifier
    .fillMaxWidth()
    .padding(vertical = 8.dp),
  horizontalAlignment = Alignment.CenterHorizontally,
) {
  IndeterminateCircularLoading(color = Palette.Primary)
}

/** The terms someone accepts by signing in, each a link to its page. */
@Composable
private fun legalText(
  onTermsClick: () -> Unit,
  onPrivacyClick: () -> Unit,
): AnnotatedString {
  val terms = stringResource(R.string.overflow_menu_terms_conditions)
  val privacy = stringResource(R.string.overflow_menu_privacy_policy)
  val text = stringResource(R.string.account_sign_in_legal_body, terms, privacy)
  val link = TextLinkStyles(
    style = SpanStyle(color = Palette.Primary, textDecoration = TextDecoration.Underline)
  )
  return buildAnnotatedString {
    append(text)
    listOf(terms to onTermsClick, privacy to onPrivacyClick).forEach { (label, onClick) ->
      val start = text.indexOf(label)
      if (start >= 0) {
        addLink(
          LinkAnnotation.Clickable(tag = label, styles = link) { onClick() },
          start,
          start + label.length,
        )
      }
    }
  }
}

internal val AccountSignInFailure.text: Int
  get() = when (this) {
    AccountSignInFailure.INVALID_EMAIL -> R.string.account_failure_invalid_email_body
    AccountSignInFailure.TOO_MANY_REQUESTS -> R.string.account_failure_too_many_requests_body
    AccountSignInFailure.DELIVERY_FAILED -> R.string.account_failure_delivery_failed_body
    AccountSignInFailure.WRONG_OR_EXPIRED_CODE -> R.string.account_failure_wrong_code_body
    AccountSignInFailure.NO_CONNECTION -> R.string.account_failure_no_connection_body
    AccountSignInFailure.UNEXPECTED -> R.string.account_failure_unexpected_body
  }

// Only to keep the button off until there is something to send: the service decides what
// an address is
private fun String.looksLikeAnEmail(): Boolean =
  isNotBlank() && Patterns.EMAIL_ADDRESS.matcher(trim()).matches()

internal const val CODE_LENGTH = 6

@PreviewDark
@Composable
private fun AccountSignInChoicePreview() {
  AptoideTheme {
    AccountSignInChoice(onEmailClick = {}, onGoogleClick = {})
  }
}

@PreviewDark
@Composable
private fun AccountEmailStepPreview() {
  AptoideTheme {
    AccountEmailSignInContent(
      uiState = AccountSignInUiState.Email(failure = AccountSignInFailure.INVALID_EMAIL),
      onRequestCode = {},
      onSubmitCode = {},
      onResendCode = {},
      onChangeEmail = {},
      onTermsClick = {},
      onPrivacyClick = {},
    )
  }
}

@PreviewDark
@Composable
private fun AccountCodeStepPreview() {
  AptoideTheme {
    AccountEmailSignInContent(
      uiState = AccountSignInUiState.Code(email = "someone@example.com", resendIn = 12),
      onRequestCode = {},
      onSubmitCode = {},
      onResendCode = {},
      onChangeEmail = {},
      onTermsClick = {},
      onPrivacyClick = {},
    )
  }
}
