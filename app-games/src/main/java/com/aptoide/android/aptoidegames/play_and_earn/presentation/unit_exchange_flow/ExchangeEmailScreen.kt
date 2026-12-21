package com.aptoide.android.aptoidegames.play_and_earn.presentation.unit_exchange_flow

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.NavType
import androidx.navigation.navArgument
import cm.aptoide.pt.aptoide_network.play_and_earn.PaERefusalCode
import cm.aptoide.pt.extensions.PreviewDark
import cm.aptoide.pt.extensions.ScreenData
import cm.aptoide.pt.extensions.toAnnotatedString
import com.aptoide.android.aptoidegames.R
import com.aptoide.android.aptoidegames.analytics.presentation.withAnalytics
import com.aptoide.android.aptoidegames.design_system.AccentButton
import com.aptoide.android.aptoidegames.design_system.EmailTextField
import com.aptoide.android.aptoidegames.design_system.IndeterminateCircularLoading
import com.aptoide.android.aptoidegames.design_system.PrimaryButton
import com.aptoide.android.aptoidegames.drawables.banners.getChessPatternBanner
import com.aptoide.android.aptoidegames.error_views.GenericErrorView
import com.aptoide.android.aptoidegames.home.rememberRewardsDestination
import com.aptoide.android.aptoidegames.play_and_earn.presentation.analytics.PaEBlockedAction
import com.aptoide.android.aptoidegames.play_and_earn.presentation.analytics.rememberPaEAnalytics
import com.aptoide.android.aptoidegames.play_and_earn.presentation.blocked.PaEBlockedBox
import com.aptoide.android.aptoidegames.play_and_earn.presentation.blocked.PaEBlockedLayout
import com.aptoide.android.aptoidegames.play_and_earn.presentation.blocked.PaEBlockedMessage
import com.aptoide.android.aptoidegames.play_and_earn.presentation.blocked.PaEBlockedShownEvent
import com.aptoide.android.aptoidegames.play_and_earn.presentation.blocked.PaEBlockedView
import com.aptoide.android.aptoidegames.play_and_earn.presentation.blocked.PaETryAgainState
import com.aptoide.android.aptoidegames.play_and_earn.presentation.blocked.paeUnitsSafeText
import com.aptoide.android.aptoidegames.play_and_earn.presentation.blocked.rememberPaEUpdateApp
import com.aptoide.android.aptoidegames.play_and_earn.presentation.components.PaELargeTextButton
import com.aptoide.android.aptoidegames.play_and_earn.presentation.history.playAndEarnHistoryRoute
import com.aptoide.android.aptoidegames.play_and_earn.presentation.restricted.PaERestrictedGate
import com.aptoide.android.aptoidegames.play_and_earn.presentation.restricted.PaERestrictedHold
import com.aptoide.android.aptoidegames.play_and_earn.presentation.restricted.PaERestrictedShownEvent
import com.aptoide.android.aptoidegames.play_and_earn.presentation.restricted.PaESeeHistoryLink
import com.aptoide.android.aptoidegames.play_and_earn.presentation.restricted.rememberPaERestrictionInfo
import com.aptoide.android.aptoidegames.play_and_earn.presentation.rewards.PaERewardHeroArt
import com.aptoide.android.aptoidegames.play_and_earn.presentation.rewards.PaERewardType
import com.aptoide.android.aptoidegames.play_and_earn.presentation.sign_in.rememberUserInfo
import com.aptoide.android.aptoidegames.play_and_earn.presentation.units.UnitsBalanceUiState
import com.aptoide.android.aptoidegames.play_and_earn.presentation.units.firstRedeemWaitCard
import com.aptoide.android.aptoidegames.play_and_earn.presentation.units.millisUntilFirstRedeemWaitChanges
import com.aptoide.android.aptoidegames.play_and_earn.presentation.units.rememberUnitsBalanceUiState
import com.aptoide.android.aptoidegames.play_and_earn.rememberPaEHistoryEnabled
import com.aptoide.android.aptoidegames.theme.AGTypography
import com.aptoide.android.aptoidegames.theme.Palette
import com.aptoide.android.aptoidegames.toolbar.AppGamesTopBar
import kotlinx.coroutines.delay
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
) { args, navigate, navigateBack ->
  // AND-951: a restricted account sees the restricted screen instead, with the back arrow this
  // screen draws for itself.
  PaERestrictedGate(navigateBack = navigateBack) {
    val rewardType = args?.getString(rewardTypeArg)
      ?.let { runCatching { PaERewardType.valueOf(it) }.getOrNull() }
      ?: PaERewardType.ROBUX
    val formattedAmount = args?.getString(amountArg)?.let { android.net.Uri.decode(it) }.orEmpty()

    val userInfo = rememberUserInfo()
    val rewardsDestination = rememberRewardsDestination()
    val updateApp = rememberPaEUpdateApp(navigate)

    val viewModel = hiltViewModel<ExchangeByEmailViewModel>()
    val uiState by viewModel.uiState.collectAsState()
    val tryAgain by viewModel.tryAgainState.collectAsState()
    // AND-1007: "Your {n} units are safe." on the refusals that deduct nothing.
    val units = (rememberUnitsBalanceUiState() as? UnitsBalanceUiState.Idle)?.availableUnits
    val paeAnalytics = rememberPaEAnalytics()

    var submittedEmail by rememberSaveable { mutableStateOf("") }

    // The result is told by the view model (AND-1003), once per redeem: an effect here ran
    // again for the same error each time the screen was drawn again, e.g. after a rotation.
    LaunchedEffect(uiState) {
      if (uiState == ExchangeEmailUiState.Success) {
        navigateToSuccess(rewardType, formattedAmount, submittedEmail)
        viewModel.resetState()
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
      // AND-982: once the first-redeem wait is over the form is back, ready to redeem.
      onWaitOver = viewModel::resetState,
      onKeepEarning = { navigate(rewardsDestination) },
      units = units,
      tryAgain = tryAgain,
      onTryAgainVpn = viewModel::tryAgainVpn,
      onLimitKeepEarning = { kind ->
        viewModel.keepEarningClicked(kind, uiState.errorCode)
        navigate(rewardsDestination)
      },
      // AND-1026: a final refusal's button, told with its code.
      onRefusedAction = { action ->
        viewModel.blockedActionClicked(ExchangeErrorKind.Refused, action, uiState.errorCode)
        when (action) {
          PaEBlockedAction.UPDATE -> updateApp()
          else -> navigate(rewardsDestination)
        }
      },
      // AND-1025: the redeem shows as "Being checked" there.
      onSeeHistory = if (rememberPaEHistoryEnabled()) {
        {
          viewModel.seeHistoryClicked(uiState.errorCode)
          navigate(playAndEarnHistoryRoute)
        }
      } else {
        null
      },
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
  onWaitOver: () -> Unit,
  onKeepEarning: () -> Unit,
  units: Long? = null,
  tryAgain: PaETryAgainState = PaETryAgainState(),
  onTryAgainVpn: () -> Unit = onRetry,
  onLimitKeepEarning: (ExchangeErrorKind) -> Unit = { onKeepEarning() },
  onSeeHistory: (() -> Unit)? = null,
  onRefusedAction: (PaEBlockedAction) -> Unit = { onKeepEarning() },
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
          code = uiState.code,
          onRetry = onRetry,
          onWaitOver = onWaitOver,
          onKeepEarning = onKeepEarning,
          units = units,
          tryAgain = tryAgain,
          onTryAgainVpn = onTryAgainVpn,
          onLimitKeepEarning = onLimitKeepEarning,
          onSeeHistory = onSeeHistory,
          onRefusedAction = onRefusedAction,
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
 * answers, and the top bar's back arrow leaves the screen. AND-1007: the limits say the units
 * are safe and offer Keep earning; the VPN is the Rewards tab's message, whose Try again checks
 * the phone before sending the redeem again. AND-1025: a redeem being checked offers Keep
 * earning and, with History on, the history; a restricted account is the full hold screen.
 * AND-1026: the region, the phone, an old app and other final refusals say their reason.
 */
@Composable
private fun ExchangeErrorView(
  kind: ExchangeErrorKind,
  retryAt: Instant?,
  code: PaERefusalCode?,
  onRetry: () -> Unit,
  onWaitOver: () -> Unit,
  onKeepEarning: () -> Unit,
  units: Long?,
  tryAgain: PaETryAgainState,
  onTryAgainVpn: () -> Unit,
  onLimitKeepEarning: (ExchangeErrorKind) -> Unit,
  onSeeHistory: (() -> Unit)?,
  onRefusedAction: (PaEBlockedAction) -> Unit,
  modifier: Modifier = Modifier,
) {
  // AND-1024: every redeem error is told once per time it shows.
  exchangeBlockedShown(kind, code)?.let { PaEBlockedShownEvent(it) }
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
    ExchangeErrorKind.Limit -> LimitErrorView(
      limitText = limitText,
      units = units,
      onKeepEarning = { onLimitKeepEarning(kind) },
      modifier = modifier,
    )

    ExchangeErrorKind.FirstRedeemWait -> FirstRedeemWaitView(
      retryAt = retryAt,
      limitText = limitText,
      units = units,
      onWaitOver = onWaitOver,
      // Counted like the limit's: the wait is a redeem limit too (REDEEM_LIMIT).
      onKeepEarning = { onLimitKeepEarning(kind) },
      contentColor = contentColor,
      modifier = modifier,
    )

    // Shares the limit's title: "Something went wrong" over "Too many attempts" read wrong.
    ExchangeErrorKind.TooManyAttempts -> LimitErrorView(
      limitText = limitText,
      units = units,
      onKeepEarning = { onLimitKeepEarning(kind) },
      modifier = modifier,
    )

    ExchangeErrorKind.BeingChecked -> BeingCheckedView(
      onKeepEarning = { onLimitKeepEarning(kind) },
      onSeeHistory = onSeeHistory,
      modifier = modifier,
    )

    // The redeem flow's gradient shows through: PaERestrictedHold draws no background.
    ExchangeErrorKind.Restricted -> {
      val info = rememberPaERestrictionInfo()
      PaERestrictedShownEvent(info)
      PaERestrictedHold(
        units = units,
        info = info,
        modifier = modifier.verticalScroll(rememberScrollState()),
      )
    }

    // AND-1026: the refusal's own reason and action, never a Retry that cannot help.
    ExchangeErrorKind.Refused -> PaEBlockedView(
      message = exchangeRefusedMessage(code),
      units = units,
      onAction = onRefusedAction,
      modifier = modifier.verticalScroll(rememberScrollState()),
    )

    ExchangeErrorKind.Vpn -> PaEBlockedView(
      message = PaEBlockedMessage.Vpn,
      units = units,
      tryAgain = tryAgain,
      onAction = { onTryAgainVpn() },
      modifier = modifier.verticalScroll(rememberScrollState()),
    )
  }
}

/**
 * A limit's message: no Retry, which could not help before it ends. It says when it ends, that
 * the units are safe, and offers Keep earning (AND-1007).
 */
@Composable
private fun LimitErrorView(
  limitText: String?,
  units: Long?,
  onKeepEarning: () -> Unit,
  modifier: Modifier = Modifier,
) = PaEBlockedLayout(
  title = stringResource(R.string.play_and_earn_exchange_error_limit_title),
  body = limitText,
  support = null,
  modifier = modifier.verticalScroll(rememberScrollState()),
) {
  PaEBlockedBox {
    Text(
      text = paeUnitsSafeText(units),
      style = AGTypography.DescriptionGames,
      color = Palette.White,
    )
  }
  PaELargeTextButton(
    title = stringResource(R.string.play_and_earn_exchange_first_redeem_keep_earning_button),
    onClick = onKeepEarning,
    modifier = Modifier.fillMaxWidth(),
  )
}

/**
 * The 24h wait before a first redeem (AND-982): why, a card counting down to its end, and a way
 * back to earning. The card follows the clock, and is brought up to date whenever the screen
 * is back in front (a timer does not run while the phone sleeps). When the wait ends while the
 * user is here, [onWaitOver] brings the form back.
 *
 * Without a card (the backend gave no usable end, or the phone's clock is already past it)
 * this is the redeem limit's own message, [limitText]: a screen that returned to the form at
 * once would only be refused again.
 */
@Composable
private fun FirstRedeemWaitView(
  retryAt: Instant?,
  limitText: String?,
  units: Long?,
  onWaitOver: () -> Unit,
  onKeepEarning: () -> Unit,
  contentColor: Color,
  modifier: Modifier = Modifier,
) {
  val locale = LocalConfiguration.current.locales[0]
  var now by remember(retryAt) { mutableStateOf(Instant.now()) }
  val card = remember(retryAt, now, locale) {
    firstRedeemWaitCard(retryAt, now, ZoneId.systemDefault(), locale)
  }
  val currentOnWaitOver by rememberUpdatedState(onWaitOver)
  val lifecycle = LocalLifecycleOwner.current.lifecycle
  LaunchedEffect(retryAt, lifecycle) {
    // Never had a card: the limit's message stays, and nothing is counted down.
    if (millisUntilFirstRedeemWaitChanges(retryAt, Instant.now()) == null) return@LaunchedEffect
    lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
      while (true) {
        val untilChange = millisUntilFirstRedeemWaitChanges(retryAt, Instant.now())
        if (untilChange == null) {
          currentOnWaitOver()
          break
        }
        now = Instant.now()
        delay(untilChange)
      }
    }
  }

  if (card == null) {
    LimitErrorView(
      limitText = limitText,
      units = units,
      onKeepEarning = onKeepEarning,
      modifier = modifier,
    )
    return
  }

  Column(modifier = modifier.fillMaxWidth()) {
    // Scrolls when the text does not fit (long translations, large fonts, small screens), so
    // the button is always reachable; centred when it does.
    Column(
      modifier = Modifier
        .weight(1f)
        .fillMaxWidth()
        .verticalScroll(rememberScrollState())
        .padding(vertical = 16.dp),
      verticalArrangement = Arrangement.Center,
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Text(
        modifier = Modifier.padding(horizontal = 32.dp),
        text = stringResource(R.string.play_and_earn_exchange_first_redeem_title),
        style = AGTypography.Title,
        color = contentColor,
        textAlign = TextAlign.Center,
      )
      Spacer(modifier = Modifier.height(8.dp))
      Text(
        modifier = Modifier.padding(horizontal = 32.dp),
        text = stringResource(R.string.play_and_earn_exchange_first_redeem_body),
        style = AGTypography.DescriptionGames,
        color = contentColor,
        textAlign = TextAlign.Center,
      )
      Spacer(modifier = Modifier.height(16.dp))
      Column(
        modifier = Modifier
          .border(width = 1.dp, color = Palette.Primary)
          .padding(horizontal = 24.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
      ) {
        Text(
          text = if (card.hours > 0) {
            stringResource(
              R.string.play_and_earn_exchange_first_redeem_countdown,
              card.hours,
              card.minutes,
            )
          } else {
            stringResource(
              R.string.play_and_earn_exchange_first_redeem_countdown_minutes,
              card.minutes,
            )
          },
          style = AGTypography.Title,
          color = Palette.Primary,
        )
        Text(
          text = card.endsAt,
          style = AGTypography.SmallGames,
          color = contentColor,
        )
      }
      Spacer(modifier = Modifier.height(24.dp))
      PrimaryButton(
        onClick = onKeepEarning,
        modifier = Modifier
          .padding(horizontal = 16.dp)
          .fillMaxWidth(),
        title = stringResource(R.string.play_and_earn_exchange_first_redeem_keep_earning_button),
      )
    }
    Image(
      imageVector = getChessPatternBanner(Palette.Primary),
      contentDescription = null,
      modifier = Modifier.fillMaxWidth(),
      contentScale = ContentScale.FillWidth,
    )
  }
}

/**
 * A redeem being checked (AND-1025): don't send it again, its units are held until the check
 * ends, and the way forward is earning more (and the history, where it shows as "Being
 * checked"). No time is promised.
 */
@Composable
private fun BeingCheckedView(
  onKeepEarning: () -> Unit,
  onSeeHistory: (() -> Unit)?,
  modifier: Modifier = Modifier,
) {
  val text = ExchangeErrorText.BeingChecked
  PaEBlockedLayout(
    title = stringResource(text.title),
    body = stringResource(text.body),
    support = null,
    modifier = modifier.verticalScroll(rememberScrollState()),
  ) {
    text.hint?.let {
      PaEBlockedBox {
        Text(
          text = stringResource(it),
          style = AGTypography.DescriptionGames,
          color = Palette.White,
        )
      }
    }
    PaELargeTextButton(
      title = stringResource(R.string.play_and_earn_exchange_first_redeem_keep_earning_button),
      onClick = onKeepEarning,
      modifier = Modifier.fillMaxWidth(),
    )
    onSeeHistory?.let { PaESeeHistoryLink(onClick = it) }
  }
}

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
    onWaitOver = {},
    onKeepEarning = {},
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
    onWaitOver = {},
    onKeepEarning = {},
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
    onWaitOver = {},
    onKeepEarning = {},
  )
}

@PreviewDark
@Composable
private fun ExchangeEmailFirstRedeemWaitPreview() {
  ExchangeEmailScreen(
    uiState = ExchangeEmailUiState.Error(
      kind = ExchangeErrorKind.FirstRedeemWait,
      retryAt = Instant.now().plusSeconds(19 * 60 * 60 + 42 * 60),
    ),
    rewardType = PaERewardType.ROBUX,
    formattedAmount = "$5.00",
    prefilledEmail = "",
    navigateBack = {},
    onSubmit = {},
    onRetry = {},
    onWaitOver = {},
    onKeepEarning = {},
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
    onWaitOver = {},
    onKeepEarning = {},
  )
}
