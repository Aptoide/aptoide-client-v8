package com.aptoide.android.aptoidegames.play_and_earn.presentation.unit_exchange_flow

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.OutlinedTextField
import androidx.compose.material.Text
import androidx.compose.material.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavType
import androidx.navigation.navArgument
import cm.aptoide.pt.extensions.PreviewDark
import cm.aptoide.pt.extensions.ScreenData
import cm.aptoide.pt.extensions.toAnnotatedString
import com.aptoide.android.aptoidegames.R
import com.aptoide.android.aptoidegames.analytics.presentation.withAnalytics
import com.aptoide.android.aptoidegames.design_system.AccentButton
import com.aptoide.android.aptoidegames.design_system.IndeterminateCircularLoading
import com.aptoide.android.aptoidegames.drawables.icons.getError
import com.aptoide.android.aptoidegames.error_views.ErrorView
import com.aptoide.android.aptoidegames.error_views.GenericErrorView
import com.aptoide.android.aptoidegames.play_and_earn.presentation.analytics.rememberPaEAnalytics
import com.aptoide.android.aptoidegames.play_and_earn.presentation.restricted.PaERestrictedGate
import com.aptoide.android.aptoidegames.play_and_earn.presentation.rewards.PaERewardHeroArt
import com.aptoide.android.aptoidegames.play_and_earn.presentation.rewards.PaERewardType
import com.aptoide.android.aptoidegames.play_and_earn.presentation.sign_in.rememberUserInfo
import com.aptoide.android.aptoidegames.theme.AGTypography
import com.aptoide.android.aptoidegames.theme.Palette
import com.aptoide.android.aptoidegames.toolbar.AppGamesTopBar
import java.time.Instant
import java.time.ZoneId

private const val exchangeEmailBase = "exchangeEmail"
private const val rewardTypeArg = "rewardType"
private const val amountArg = "amount"
const val exchangeEmailRoute = "$exchangeEmailBase/{$rewardTypeArg}/{$amountArg}"

fun buildExchangeEmailRoute(rewardType: PaERewardType, formattedAmount: String) =
  "$exchangeEmailBase/${rewardType.name}/${android.net.Uri.encode(formattedAmount)}"

fun exchangeEmailScreen(
  navigateToSuccess: (PaERewardType, String, String) -> Unit,
) = ScreenData.withAnalytics(
  route = exchangeEmailRoute,
  screenAnalyticsName = "ExchangeEmail",
  arguments = listOf(
    navArgument(rewardTypeArg) { type = NavType.StringType },
    navArgument(amountArg) { type = NavType.StringType },
  ),
) { args, _, navigateBack ->
  // AND-951: a restricted account sees the restricted screen instead, with the back arrow this
  // screen draws for itself.
  PaERestrictedGate(navigateBack = navigateBack) {
    val rewardType = args?.getString(rewardTypeArg)
      ?.let { runCatching { PaERewardType.valueOf(it) }.getOrNull() }
      ?: PaERewardType.ROBUX
    val formattedAmount = args?.getString(amountArg)?.let { android.net.Uri.decode(it) }.orEmpty()

    val userInfo = rememberUserInfo()

    val viewModel = hiltViewModel<ExchangeByEmailViewModel>()
    val uiState by viewModel.uiState.collectAsState()
    val paeAnalytics = rememberPaEAnalytics()

    var submittedEmail by rememberSaveable { mutableStateOf("") }

    LaunchedEffect(uiState) {
      when (uiState) {
        ExchangeEmailUiState.Success -> {
          paeAnalytics.sendPaEExchangeResult(success = true, rewardType = rewardType)
          navigateToSuccess(rewardType, formattedAmount, submittedEmail)
          viewModel.resetState()
        }

        is ExchangeEmailUiState.Error ->
          paeAnalytics.sendPaEExchangeResult(success = false, rewardType = rewardType)

        else -> Unit
      }
    }

    ExchangeEmailScreen(
      uiState = uiState,
      rewardType = rewardType,
      formattedAmount = formattedAmount,
      prefilledEmail = userInfo?.email.orEmpty(),
      navigateBack = navigateBack,
      onSubmit = { email ->
        paeAnalytics.sendPaEExchangeGetCodeClick(rewardType)
        submittedEmail = email
        viewModel.exchange(email, rewardType)
      },
      onRetry = viewModel::retry,
    )
  }
}

@Composable
fun ExchangeEmailScreen(
  uiState: ExchangeEmailUiState,
  rewardType: PaERewardType,
  formattedAmount: String,
  prefilledEmail: String,
  navigateBack: () -> Unit,
  onSubmit: (email: String) -> Unit,
  onRetry: () -> Unit,
) {
  ExchangeFlowBackground {
    Column(modifier = Modifier.fillMaxSize()) {
      AppGamesTopBar(
        navigateBack = navigateBack,
        title = "",
        iconColor = Palette.Black,
        arrowColor = Palette.White,
      )

      when (uiState) {
        is ExchangeEmailUiState.Error -> ExchangeErrorView(
          kind = uiState.kind,
          retryAt = uiState.retryAt,
          onRetry = onRetry,
          modifier = Modifier.weight(1f),
        )

        ExchangeEmailUiState.Loading -> Box(
          modifier = Modifier
            .weight(1f)
            .fillMaxWidth(),
          contentAlignment = Alignment.Center,
        ) {
          IndeterminateCircularLoading(color = Palette.Primary)
        }

        ExchangeEmailUiState.Idle,
        ExchangeEmailUiState.Success -> ExchangeEmailForm(
          rewardType = rewardType,
          formattedAmount = formattedAmount,
          prefilledEmail = prefilledEmail,
          onSubmit = onSubmit,
          modifier = Modifier.weight(1f),
        )
      }
    }
  }
}

/**
 * A redeem error (AND-952). Only the generic and the VPN ones offer Retry; the others are final
 * answers, and the top bar's back arrow leaves the screen.
 */
@Composable
private fun ExchangeErrorView(
  kind: ExchangeErrorKind,
  retryAt: Instant?,
  onRetry: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val onRetryClick = onRetry.takeIf { kind.canRetry }
  val locale = LocalConfiguration.current.locales[0]
  val limitBody = remember(kind, retryAt, locale) {
    exchangeLimitBody(kind, retryAt, Instant.now(), ZoneId.systemDefault(), locale)
  }
  val limitText = limitBody?.let { body ->
    body.retryAt?.let { stringResource(body.text, it) } ?: stringResource(body.text)
  }
  // The flow's own background is Palette.Black under a gradient, in both brands and themes, so
  // the text on it is Palette.White like the rest of this screen (the error view's default
  // colour is for the app's usual background and is unreadable here in Vanilla).
  val contentColor = Palette.White
  when (kind) {
    ExchangeErrorKind.Generic -> GenericErrorView(
      onRetryClick = onRetryClick,
      modifier = modifier,
      contentColor = contentColor,
    )

    // The anti-fraud answers below have no illustration: the error one is a bug, and these are
    // the rules working, not the app failing.
    ExchangeErrorKind.Limit -> ErrorView(
      imageVector = null,
      onRetryClick = onRetryClick,
      modifier = modifier,
      contentColor = contentColor,
      title = stringResource(R.string.play_and_earn_exchange_error_limit_title),
      subtitle = limitText,
    )

    // Shares the limit's title: "Something went wrong" over "Too many attempts" read wrong.
    ExchangeErrorKind.TooManyAttempts -> ErrorView(
      imageVector = null,
      onRetryClick = onRetryClick,
      modifier = modifier,
      contentColor = contentColor,
      title = stringResource(R.string.play_and_earn_exchange_error_limit_title),
      subtitle = limitText,
    )

    ExchangeErrorKind.BeingChecked -> FixedTextErrorView(
      text = ExchangeErrorText.BeingChecked,
      onRetryClick = onRetryClick,
      contentColor = contentColor,
      modifier = modifier,
    )

    ExchangeErrorKind.Restricted -> FixedTextErrorView(
      text = ExchangeErrorText.Restricted,
      onRetryClick = onRetryClick,
      contentColor = contentColor,
      modifier = modifier,
    )

    ExchangeErrorKind.Vpn -> FixedTextErrorView(
      text = ExchangeErrorText.Vpn,
      onRetryClick = onRetryClick,
      contentColor = contentColor,
      modifier = modifier,
    )
  }
}

@Composable
private fun FixedTextErrorView(
  text: ExchangeErrorText,
  onRetryClick: (() -> Unit)?,
  contentColor: Color,
  modifier: Modifier = Modifier,
) = ErrorView(
  imageVector = null,
  onRetryClick = onRetryClick,
  modifier = modifier,
  contentColor = contentColor,
  title = stringResource(text.title),
  subtitle = stringResource(text.body),
)

@Composable
private fun ExchangeEmailForm(
  rewardType: PaERewardType,
  formattedAmount: String,
  prefilledEmail: String,
  onSubmit: (email: String) -> Unit,
  modifier: Modifier = Modifier,
) {
  var email by rememberSaveable { mutableStateOf(prefilledEmail) }
  var userEdited by rememberSaveable { mutableStateOf(false) }
  var showError by rememberSaveable { mutableStateOf(false) }

  // The signed-in user's email arrives asynchronously; populate the field once it does,
  // unless the user has already started editing.
  LaunchedEffect(prefilledEmail) {
    if (prefilledEmail.isNotBlank() && !userEdited && email != prefilledEmail) {
      email = prefilledEmail
    }
  }

  Column(
    modifier = modifier.verticalScroll(rememberScrollState()),
  ) {
    Spacer(modifier = Modifier.height(8.dp))

    PaERewardHeroArt(
      paERewardType = rewardType,
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 32.dp, vertical = 24.dp),
    )

    Text(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 24.dp),
      text = stringResource(R.string.play_and_earn_exchange_almost_there),
      style = AGTypography.Title,
      color = Palette.White,
      textAlign = androidx.compose.ui.text.style.TextAlign.Center,
    )

    Spacer(modifier = Modifier.height(56.dp))

    Text(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 24.dp),
      text = stringResource(
        R.string.play_and_earn_exchange_send_code,
        formattedAmount,
        rewardType.exchangeDisplayName,
      ).toAnnotatedString(
        AGTypography.Title.toSpanStyle().copy(color = Palette.Yellow100)
      ),
      style = AGTypography.Title,
      color = Palette.White,
    )

    Spacer(modifier = Modifier.height(24.dp))

    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 24.dp),
    ) {
      Text(
        text = stringResource(R.string.play_and_earn_exchange_email_address_label),
        style = AGTypography.InputsL,
        color = Palette.White,
      )
      Spacer(modifier = Modifier.height(16.dp))
      EmailTextField(
        value = email,
        isError = showError,
        onValueChange = {
          email = it
          userEdited = true
          // Clear the error as soon as the user changes the input;
          // it will reappear if the email is rejected again.
          if (showError) showError = false
        },
      )
      if (showError) {
        Spacer(modifier = Modifier.height(10.dp))
        Text(
          text = stringResource(R.string.play_and_earn_exchange_email_error),
          style = AGTypography.SmallGames,
          color = Palette.Error,
        )
      }
    }

    Spacer(modifier = Modifier.height(58.dp))

    Box(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 24.dp)
        .background(Palette.Secondary.copy(alpha = 0.2f))
        .padding(16.dp),
    ) {
      Text(
        text = stringResource(R.string.play_and_earn_exchange_email_safe_note),
        style = AGTypography.Body,
        color = Palette.White,
      )
    }

    AccentButton(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 24.dp)
        .padding(bottom = 24.dp),
      title = stringResource(R.string.play_and_earn_exchange_get_my_code_button),
      enabled = email.isNotBlank(),
      onClick = {
        // A space typed or pasted around the address is not part of it.
        val trimmedEmail = email.trim()
        if (trimmedEmail.isValidEmail()) {
          showError = false
          onSubmit(trimmedEmail)
        } else {
          showError = true
        }
      },
    )
  }
}

@Composable
private fun EmailTextField(
  value: String,
  isError: Boolean,
  onValueChange: (String) -> Unit,
) {
  val contentColor = if (isError) Palette.Error else Palette.White
  OutlinedTextField(
    modifier = Modifier.fillMaxWidth(),
    value = value,
    onValueChange = onValueChange,
    singleLine = true,
    isError = isError,
    shape = RectangleShape,
    textStyle = AGTypography.DescriptionGames.copy(color = contentColor),
    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
    placeholder = {
      Text(
        text = "you@example.com",
        style = AGTypography.DescriptionGames,
      )
    },
    trailingIcon = if (isError) {
      {
        Image(
          imageVector = getError(Palette.Error),
          contentDescription = null,
          modifier = Modifier.size(20.dp),
        )
      }
    } else null,
    colors = TextFieldDefaults.outlinedTextFieldColors(
      textColor = Palette.White,
      cursorColor = Palette.White,
      errorCursorColor = Palette.Error,
      focusedBorderColor = Palette.White,
      unfocusedBorderColor = Palette.White,
      errorBorderColor = Palette.Error,
      placeholderColor = Palette.White.copy(alpha = 0.5f),
    ),
  )
}

private fun String.isValidEmail(): Boolean =
  isNotBlank() && android.util.Patterns.EMAIL_ADDRESS.matcher(this).matches()

@PreviewDark
@Composable
private fun ExchangeEmailRobuxPreview() {
  ExchangeEmailScreen(
    uiState = ExchangeEmailUiState.Idle,
    rewardType = PaERewardType.ROBUX,
    formattedAmount = "$5.00",
    prefilledEmail = "",
    navigateBack = {},
    onSubmit = {},
    onRetry = {},
  )
}

@PreviewDark
@Composable
private fun ExchangeEmailDiamondsPreview() {
  ExchangeEmailScreen(
    uiState = ExchangeEmailUiState.Idle,
    rewardType = PaERewardType.DIAMONDS,
    formattedAmount = "$5.00",
    prefilledEmail = "user@example.com",
    navigateBack = {},
    onSubmit = {},
    onRetry = {},
  )
}

@PreviewDark
@Composable
private fun ExchangeEmailLimitPreview() {
  ExchangeEmailScreen(
    uiState = ExchangeEmailUiState.Error(
      kind = ExchangeErrorKind.Limit,
      retryAt = Instant.now().plusSeconds(20 * 60 * 60),
    ),
    rewardType = PaERewardType.ROBUX,
    formattedAmount = "$5.00",
    prefilledEmail = "",
    navigateBack = {},
    onSubmit = {},
    onRetry = {},
  )
}

@PreviewDark
@Composable
private fun ExchangeEmailBeingCheckedPreview() {
  ExchangeEmailScreen(
    uiState = ExchangeEmailUiState.Error(ExchangeErrorKind.BeingChecked),
    rewardType = PaERewardType.DIAMONDS,
    formattedAmount = "$5.00",
    prefilledEmail = "",
    navigateBack = {},
    onSubmit = {},
    onRetry = {},
  )
}
