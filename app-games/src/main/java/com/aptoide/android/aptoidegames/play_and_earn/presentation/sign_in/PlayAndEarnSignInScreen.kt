package com.aptoide.android.aptoidegames.play_and_earn.presentation.sign_in

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavType
import androidx.navigation.navArgument
import cm.aptoide.pt.extensions.ScreenData
import cm.aptoide.pt.extensions.toAnnotatedString
import com.airbnb.lottie.compose.LottieAnimation
import com.airbnb.lottie.compose.LottieCompositionSpec
import com.airbnb.lottie.compose.LottieConstants
import com.airbnb.lottie.compose.animateLottieCompositionAsState
import com.airbnb.lottie.compose.rememberLottieComposition
import com.aptoide.android.aptoidegames.R
import com.aptoide.android.aptoidegames.analytics.presentation.withAnalytics
import com.aptoide.android.aptoidegames.design_system.IndeterminateCircularLoading
import com.aptoide.android.aptoidegames.error_views.GenericErrorView
import com.aptoide.android.aptoidegames.experiments.ExperimentSlot
import com.aptoide.android.aptoidegames.experiments.PAE_SIGN_IN_STEPS_ARM
import com.aptoide.android.aptoidegames.experiments.paeMoneyFirst
import com.aptoide.android.aptoidegames.experiments.paeSignInInfo
import com.aptoide.android.aptoidegames.experiments.rememberAssignment
import com.aptoide.android.aptoidegames.play_and_earn.domain.PaEPendingInstallHolder.PendingInstall
import com.aptoide.android.aptoidegames.play_and_earn.presentation.analytics.PaESignInSource
import com.aptoide.android.aptoidegames.play_and_earn.presentation.analytics.rememberPaEAnalytics
import com.aptoide.android.aptoidegames.play_and_earn.presentation.components.PaEInstallLoginGateViewModel
import com.aptoide.android.aptoidegames.play_and_earn.presentation.rewards.PAE_DEFAULT_REWARD_AMOUNT
import com.aptoide.android.aptoidegames.play_and_earn.presentation.rewards.RewardState
import com.aptoide.android.aptoidegames.play_and_earn.presentation.rewards.SignInRewardViewModel
import com.aptoide.android.aptoidegames.play_and_earn.presentation.units.rememberRedeemRewardAmount
import com.aptoide.android.aptoidegames.theme.AGTypography
import com.aptoide.android.aptoidegames.theme.Palette
import com.aptoide.android.aptoidegames.toolbar.AppGamesTopBar
import java.math.BigDecimal

/**
 * Sign-in; returns to the caller on success. It no longer pushes the usage-access permission
 * screens (AND-902): the lock on a time mission is the only way there.
 */
const val playAndEarnSignInRoute = "playAndEarnSignIn"
private const val SOURCE_ARG = "source"

/**
 * The sign-in route, saying where it was opened from (AND-1003): the screen is the same, only
 * the analytics' `source` differs. Without one it is [PaESignInSource.ACCOUNT].
 */
fun buildPlayAndEarnSignInRoute(source: PaESignInSource) =
  "$playAndEarnSignInRoute?$SOURCE_ARG=${source.name}"

fun playAndEarnSignInScreen() = ScreenData.withAnalytics(
  route = "$playAndEarnSignInRoute?$SOURCE_ARG={$SOURCE_ARG}",
  screenAnalyticsName = "PlayAndEarnSignIn",
  arguments = listOf(
    navArgument(SOURCE_ARG) {
      type = NavType.StringType
      nullable = true
      defaultValue = null
    }
  ),
) { args, _, navigateBack ->
  val source = args?.getString(SOURCE_ARG)
    ?.let { name -> PaESignInSource.entries.firstOrNull { it.name == name } }
    ?: PaESignInSource.ACCOUNT
  PlayAndEarnSignInScreen(
    source = source,
    navigateBack = navigateBack,
    onSignInSuccess = navigateBack,
  )
}

/**
 * Sign-in required before downloading a Play & Earn game (AND-876). Opened by the install views for
 * a logged-out user; returns to the caller, which then starts the pending install by itself.
 */
const val playAndEarnInstallSignInRoute = "playAndEarnInstallSignIn"

fun playAndEarnInstallSignInScreen() = ScreenData.withAnalytics(
  route = playAndEarnInstallSignInRoute,
  screenAnalyticsName = "PlayAndEarnInstallSignIn",
) { _, _, navigateBack ->
  val gateVM = hiltViewModel<PaEInstallLoginGateViewModel>()
  val pendingInstall by gateVM.pendingInstall.collectAsState()
  var signedIn by remember { mutableStateOf(false) }

  // Leaving without signing in (toolbar back or system back) drops the pending install, so it
  // cannot start later from another sign-in path.
  DisposableEffect(Unit) {
    onDispose { if (!signedIn) gateVM.pendingInstallHolder.clear() }
  }

  PlayAndEarnSignInScreen(
    source = PaESignInSource.INSTALL,
    navigateBack = navigateBack,
    onSignInSuccess = {
      signedIn = true
      navigateBack()
    },
    idleContent = { onSignInClick ->
      PaEInstallSignInIdle(pending = pendingInstall, onSignInClick = onSignInClick)
    },
  )
}

/** Reward sign-in opened from the games-feed sign-in reward card; returns to the feed on success. */
const val playAndEarnRewardSignInRoute = "playAndEarnRewardSignIn"

/**
 * The reward sign-in, saying where it was opened from (AND-1011: the hub's sign-in card is
 * [PaESignInSource.HUB]). Without one it is [PaESignInSource.REWARD].
 */
fun buildPlayAndEarnRewardSignInRoute(source: PaESignInSource) =
  "$playAndEarnRewardSignInRoute?$SOURCE_ARG=${source.name}"

fun playAndEarnRewardSignInScreen() = ScreenData.withAnalytics(
  route = "$playAndEarnRewardSignInRoute?$SOURCE_ARG={$SOURCE_ARG}",
  screenAnalyticsName = "PlayAndEarnRewardSignIn",
  arguments = listOf(
    navArgument(SOURCE_ARG) {
      type = NavType.StringType
      nullable = true
      defaultValue = null
    }
  ),
) { args, _, navigateBack ->
  val source = args?.getString(SOURCE_ARG)
    ?.let { name -> PaESignInSource.entries.firstOrNull { it.name == name } }
    ?: PaESignInSource.REWARD
  // AND-1039: the steps screen is the same from every entry, on the plain background.
  val steps = rememberAssignment(paeSignInInfo)?.arm == PAE_SIGN_IN_STEPS_ARM
  PlayAndEarnSignInScreen(
    source = source,
    navigateBack = navigateBack,
    onSignInSuccess = navigateBack,
    // Same gradient the apkfy reward screens use (Palette.Secondary 0.2 -> 0.6 over black).
    backgroundBrush = Brush.verticalGradient(
      colors = listOf(
        Palette.Secondary.copy(alpha = 0.2f),
        Palette.Secondary.copy(alpha = 0.6f),
      )
    ).takeUnless { steps },
    idleContent = { onSignInClick -> PaERewardSignInIdle(onSignInClick = onSignInClick) },
  )
}

@Composable
private fun PlayAndEarnSignInScreen(
  source: PaESignInSource,
  navigateBack: () -> Unit,
  onSignInSuccess: () -> Unit,
  backgroundBrush: Brush? = null,
  idleContent: @Composable (onSignInClick: () -> Unit) -> Unit = { onSignInClick ->
    PaESignInScreenIdle(onSignInClick = onSignInClick)
  },
) {
  val context = LocalContext.current
  val signInVM = hiltViewModel<GoogleSignInViewModel>()
  val uiState by signInVM.uiState.collectAsState()

  val paeAnalytics = rememberPaEAnalytics()

  GoogleSignInEventHandler(onSuccess = onSignInSuccess)

  Column(
    modifier = Modifier
      .fillMaxSize()
      .then(
        // Optional gradient background (e.g. the reward sign-in flow mirrors the apkfy screens).
        if (backgroundBrush != null) {
          Modifier
            .background(Palette.Black)
            .background(backgroundBrush)
        } else {
          Modifier
        }
      )
  ) {
    AppGamesTopBar(
      navigateBack = navigateBack,
      title = stringResource(R.string.play_and_earn_start_earning_title)
    )
    val startSignIn = {
      paeAnalytics.sendPaEGoogleLoginClick(source)
      signInVM.signIn(context, source)
    }
    PaESignInScreenContent(
      uiState = uiState,
      onSignInClick = startSignIn,
      // AND-1009: Try again starts a new sign-in at once, not only the screen's start again.
      onRetryClick = startSignIn,
      idleContent = idleContent,
    )
  }
}

@Composable
private fun PaESignInScreenContent(
  uiState: GoogleSignInUiState,
  onSignInClick: () -> Unit,
  onRetryClick: () -> Unit,
  idleContent: @Composable (onSignInClick: () -> Unit) -> Unit,
) {
  when (uiState) {
    is GoogleSignInUiState.Error -> GenericErrorView(
      onRetryClick = onRetryClick,
      // AND-1009: what failed, in one sentence; the generic body would add nothing.
      title = stringResource(signInErrorMessage(uiState.reason)),
      subtitle = null,
    )
    is GoogleSignInUiState.HandleAuthorization -> PaESignInScreenWaiting()
    GoogleSignInUiState.Idle -> idleContent(onSignInClick)
    GoogleSignInUiState.Success -> idleContent(onSignInClick)
  }
}

/**
 * The Start earning sign-in. AND-1039: today's screen, or the one that shows the steps; the
 * title test's slot is inside both, so a guest here is in both tests.
 */
@Composable
private fun PaESignInScreenIdle(onSignInClick: () -> Unit) {
  ExperimentSlot(
    experiment = paeSignInInfo,
    surface = "pae_sign_in",
    navigate = {},
  ) { arm, _, seen ->
    if (arm == PAE_SIGN_IN_STEPS_ARM) {
      PaESignInStepsIdle(
        onSignInClick = onSignInClick,
        title = { PaESignInTitleSlot(surface = "pae_sign_in") },
        modifier = seen,
      )
    } else {
      PaESignInPlainIdle(onSignInClick = onSignInClick, modifier = seen)
    }
  }
}

// AND-1035: only a guest gets here, so only guests count as exposed.
@Composable
private fun PaESignInTitleSlot(surface: String) {
  ExperimentSlot(
    experiment = paeMoneyFirst,
    surface = surface,
    navigate = {},
  ) { arm, _, seen ->
    Text(
      text = paESignInTitle(arm, rememberRedeemRewardAmount()).string(),
      modifier = seen,
      style = AGTypography.Title,
      color = Palette.Yellow100,
      textAlign = TextAlign.Center
    )
  }
}

@Composable
private fun PaESignInPlainIdle(onSignInClick: () -> Unit, modifier: Modifier = Modifier) {
  val composition by rememberLottieComposition(
    LottieCompositionSpec.RawRes(R.raw.play_and_earn_login_animation)
  )

  val progress by animateLottieCompositionAsState(
    composition = composition,
    iterations = LottieConstants.IterateForever
  )

  Column(
    modifier = modifier
      .fillMaxWidth()
      .padding(vertical = 66.dp, horizontal = 24.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(40.dp)
  ) {
    Spacer(modifier = Modifier.fillMaxHeight(0.1f))

    LottieAnimation(
      composition = composition,
      progress = { progress },
      modifier = Modifier,
      contentScale = ContentScale.Crop,
    )

    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(24.dp)
    ) {
      PaESignInTitleSlot(surface = "pae_sign_in")

      Text(
        text = stringResource(R.string.play_and_earn_login_unlock_access_body),
        style = AGTypography.SubHeadingS,
        color = Palette.White,
        textAlign = TextAlign.Center
      )

      Image(
        painter = painterResource(R.drawable.google_sign_in_button),
        contentDescription = null,
        modifier = Modifier.clickable(enabled = true, onClick = onSignInClick),
        contentScale = ContentScale.Fit
      )
    }
  }
}

/** Idle state for the reward sign-in flow: reward-aware copy ("...send your $X.") + Google button. */
@Composable
private fun PaERewardSignInIdle(onSignInClick: () -> Unit) {
  val rewardState by hiltViewModel<SignInRewardViewModel>().rewardState.collectAsState()
  val amount = (rewardState as? RewardState.Unclaimed)?.reward?.rewardAmount
    ?: PAE_DEFAULT_REWARD_AMOUNT

  // AND-1039: today's screen, or the one that shows the steps.
  ExperimentSlot(
    experiment = paeSignInInfo,
    surface = "pae_reward_sign_in",
    navigate = {},
  ) { arm, _, seen ->
    if (arm == PAE_SIGN_IN_STEPS_ARM) {
      // The same screen as Start earning: the title and the bonus chip say what the plain
      // sentence says. Its title is in the title test here too.
      PaESignInStepsIdle(
        onSignInClick = onSignInClick,
        title = { PaESignInTitleSlot(surface = "pae_reward_sign_in") },
        modifier = seen,
      )
    } else {
      PaERewardSignInPlainIdle(amount = amount, onSignInClick = onSignInClick, modifier = seen)
    }
  }
}

@Composable
private fun PaERewardSignInPlainIdle(
  amount: String,
  onSignInClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val composition by rememberLottieComposition(
    LottieCompositionSpec.RawRes(R.raw.play_and_earn_login_animation)
  )
  val progress by animateLottieCompositionAsState(
    composition = composition,
    iterations = LottieConstants.IterateForever
  )

  Column(
    modifier = modifier
      .fillMaxWidth()
      .padding(vertical = 66.dp, horizontal = 24.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(40.dp)
  ) {
    Spacer(modifier = Modifier.fillMaxHeight(0.1f))

    LottieAnimation(
      composition = composition,
      progress = { progress },
      contentScale = ContentScale.Crop,
    )

    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(24.dp)
    ) {
      Text(
        text = stringResource(R.string.play_and_earn_sign_in_reward_body, amount)
          .toAnnotatedString(SpanStyle(color = Palette.Yellow100)),
        style = AGTypography.SubHeadingM,
        color = Palette.White,
        textAlign = TextAlign.Center
      )

      Image(
        painter = painterResource(R.drawable.google_sign_in_button),
        contentDescription = null,
        modifier = Modifier.clickable(enabled = true, onClick = onSignInClick),
        contentScale = ContentScale.Fit
      )
    }
  }
}

/** Idle state when sign-in is required before installing a Play & Earn game: names the game. */
@Composable
private fun PaEInstallSignInIdle(
  pending: PendingInstall?,
  onSignInClick: () -> Unit,
) {
  // AND-1039: today's screen, or the one that shows the steps, with this game first.
  ExperimentSlot(
    experiment = paeSignInInfo,
    surface = "pae_install_sign_in",
    navigate = {},
  ) { arm, _, seen ->
    if (arm == PAE_SIGN_IN_STEPS_ARM) {
      PaESignInStepsIdle(
        onSignInClick = onSignInClick,
        title = { PaEInstallSignInTitleSlot(pending?.rewardAmount) },
        modifier = seen,
        pendingGame = pending?.appName,
      )
    } else {
      PaEInstallSignInPlainIdle(
        appName = pending?.appName,
        gameAmount = pending?.rewardAmount,
        onSignInClick = onSignInClick,
        modifier = seen,
      )
    }
  }
}

// AND-1035: only a guest gets here, so only guests count as exposed.
@Composable
private fun PaEInstallSignInTitleSlot(gameAmount: BigDecimal?) {
  ExperimentSlot(
    experiment = paeMoneyFirst,
    surface = "pae_install_sign_in",
    navigate = {},
  ) { arm, _, seen ->
    Text(
      text = paEInstallSignInTitle(arm, gameAmount).string(),
      modifier = seen,
      style = AGTypography.Title,
      color = Palette.Yellow100,
      textAlign = TextAlign.Center
    )
  }
}

@Composable
private fun PaEInstallSignInPlainIdle(
  appName: String?,
  gameAmount: BigDecimal?,
  onSignInClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val composition by rememberLottieComposition(
    LottieCompositionSpec.RawRes(R.raw.play_and_earn_login_animation)
  )
  val progress by animateLottieCompositionAsState(
    composition = composition,
    iterations = LottieConstants.IterateForever
  )

  Column(
    modifier = modifier
      .fillMaxWidth()
      .padding(vertical = 66.dp, horizontal = 24.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(40.dp)
  ) {
    Spacer(modifier = Modifier.fillMaxHeight(0.1f))

    LottieAnimation(
      composition = composition,
      progress = { progress },
      contentScale = ContentScale.Crop,
    )

    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(24.dp)
    ) {
      PaEInstallSignInTitleSlot(gameAmount)

      Text(
        text = if (appName.isNullOrBlank()) {
          stringResource(R.string.play_and_earn_install_sign_in_body_generic)
        } else {
          stringResource(R.string.play_and_earn_install_sign_in_body, appName)
        },
        style = AGTypography.SubHeadingS,
        color = Palette.White,
        textAlign = TextAlign.Center
      )

      Image(
        painter = painterResource(R.drawable.google_sign_in_button),
        contentDescription = null,
        modifier = Modifier.clickable(enabled = true, onClick = onSignInClick),
        contentScale = ContentScale.Fit
      )
    }
  }
}

@Composable
private fun PaESignInScreenWaiting() {
  Column(
    modifier = Modifier
      .fillMaxWidth()
      .padding(vertical = 66.dp, horizontal = 24.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(62.dp)
  ) {
    Spacer(modifier = Modifier.fillMaxHeight(0.1f))

    IndeterminateCircularLoading(color = Palette.Primary)

    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(24.dp)
    ) {
      Text(
        text = stringResource(R.string.play_and_earn_waiting_title),
        style = AGTypography.Title,
        color = Palette.Primary,
        textAlign = TextAlign.Center
      )

      Text(
        text = stringResource(R.string.play_and_earn_getting_ready_body),
        style = AGTypography.SubHeadingM,
        color = Palette.White,
        textAlign = TextAlign.Center
      )
    }
  }
}

@Preview
@Composable
private fun PaESignInScreenPreview() {
  PlayAndEarnSignInScreen(
    source = PaESignInSource.ACCOUNT,
    navigateBack = {},
    onSignInSuccess = {},
  )
}
