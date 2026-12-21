package com.aptoide.android.aptoidegames.play_and_earn.presentation.rewards

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.NavType
import androidx.navigation.navArgument
import cm.aptoide.pt.campaigns.domain.PaEBundle
import cm.aptoide.pt.campaigns.presentation.PaEBundlesUiState
import cm.aptoide.pt.campaigns.presentation.rememberPaEBundles
import cm.aptoide.pt.extensions.ScreenData
import cm.aptoide.pt.extensions.runPreviewable
import com.aptoide.android.aptoidegames.R
import com.aptoide.android.aptoidegames.analytics.presentation.OverrideAnalyticsPlayAndEarn
import com.aptoide.android.aptoidegames.analytics.presentation.withAnalytics
import com.aptoide.android.aptoidegames.analytics.presentation.withItemPosition
import com.aptoide.android.aptoidegames.appview.buildAppViewRoute
import com.aptoide.android.aptoidegames.drawables.icons.play_and_earn.getPlayPauseIcon
import com.aptoide.android.aptoidegames.drawables.icons.play_and_earn.getThumbUpIcon
import com.aptoide.android.aptoidegames.play_and_earn.presentation.analytics.PaEAnalytics
import com.aptoide.android.aptoidegames.play_and_earn.presentation.analytics.PaEBlockedAction
import com.aptoide.android.aptoidegames.play_and_earn.presentation.analytics.PaEHubEntry
import com.aptoide.android.aptoidegames.play_and_earn.presentation.analytics.PaEListSurface
import com.aptoide.android.aptoidegames.play_and_earn.presentation.analytics.PaESignInSource
import com.aptoide.android.aptoidegames.play_and_earn.presentation.analytics.rememberPaEAnalytics
import com.aptoide.android.aptoidegames.play_and_earn.presentation.analytics.rememberShownOnce
import com.aptoide.android.aptoidegames.play_and_earn.presentation.blocked.rememberPaEUpdateApp
import com.aptoide.android.aptoidegames.play_and_earn.presentation.components.PaEListEmpty
import com.aptoide.android.aptoidegames.play_and_earn.presentation.components.PaEListError
import com.aptoide.android.aptoidegames.play_and_earn.presentation.components.PaEListLoading
import com.aptoide.android.aptoidegames.play_and_earn.presentation.components.PaEListNoConnection
import com.aptoide.android.aptoidegames.play_and_earn.presentation.components.PaESectionHeader
import com.aptoide.android.aptoidegames.play_and_earn.presentation.components.app_items.PaEDefaultAppItem
import com.aptoide.android.aptoidegames.play_and_earn.presentation.components.app_items.PaELargeAppItem
import com.aptoide.android.aptoidegames.play_and_earn.presentation.history.playAndEarnHistoryRoute
import com.aptoide.android.aptoidegames.play_and_earn.presentation.layout.PaEHorizontalCarousel
import com.aptoide.android.aptoidegames.play_and_earn.presentation.level_up.rememberPaEBalance
import com.aptoide.android.aptoidegames.play_and_earn.presentation.level_up.rememberPaEBalanceActions
import com.aptoide.android.aptoidegames.play_and_earn.presentation.restricted.PaERestrictedGateState
import com.aptoide.android.aptoidegames.play_and_earn.presentation.restricted.PaERestrictedHold
import com.aptoide.android.aptoidegames.play_and_earn.presentation.restricted.rememberPaERestrictedGateState
import com.aptoide.android.aptoidegames.play_and_earn.presentation.restricted.rememberPaERestrictionInfo
import com.aptoide.android.aptoidegames.play_and_earn.presentation.rewards.hub.PaEHowItWorks
import com.aptoide.android.aptoidegames.play_and_earn.presentation.rewards.hub.PaEHubCardView
import com.aptoide.android.aptoidegames.play_and_earn.presentation.rewards.hub.paEHubCard
import com.aptoide.android.aptoidegames.play_and_earn.presentation.rewards.hub.rememberPaEHubInputs
import com.aptoide.android.aptoidegames.play_and_earn.presentation.sign_in.buildPlayAndEarnRewardSignInRoute
import com.aptoide.android.aptoidegames.play_and_earn.presentation.unit_exchange_flow.redeemRewardRoute
import com.aptoide.android.aptoidegames.play_and_earn.presentation.units.PaEBalance
import com.aptoide.android.aptoidegames.play_and_earn.presentation.units.millisUntilFirstRedeemWaitEnds
import com.aptoide.android.aptoidegames.play_and_earn.presentation.units.rewardAmount
import com.aptoide.android.aptoidegames.play_and_earn.presentation.units.unitsPerMoney
import com.aptoide.android.aptoidegames.play_and_earn.rememberPaEHistoryEnabled
import com.aptoide.android.aptoidegames.theme.AGTypography
import com.aptoide.android.aptoidegames.theme.Palette
import kotlinx.coroutines.delay
import java.time.Instant

const val playAndEarnRewardsRoute = "playAndEarnRewards"
private const val ENTRY_ARG = "entry"
private const val SIGN_IN_SETTLE_MS = 2_000L

/**
 * The hub's route, saying where it was opened from, for pae_hub_shown (AND-1011). The bottom bar
 * opens the bare [playAndEarnRewardsRoute]: no entry is [PaEHubEntry.NAV].
 */
fun buildPlayAndEarnRewardsRoute(entry: PaEHubEntry) =
  "$playAndEarnRewardsRoute?$ENTRY_ARG=${entry.name.lowercase()}"

/** The entry a route names; none, or one this app does not know, is the bottom bar's. */
internal fun paEHubEntryOf(argument: String?): PaEHubEntry =
  PaEHubEntry.entries.firstOrNull { it.name.equals(argument, ignoreCase = true) }
    ?: PaEHubEntry.NAV

fun playAndEarnRewardsScreen() = ScreenData.withAnalytics(
  route = "$playAndEarnRewardsRoute?$ENTRY_ARG={$ENTRY_ARG}",
  screenAnalyticsName = "PlayAndEarnRewards",
  arguments = listOf(
    navArgument(ENTRY_ARG) {
      type = NavType.StringType
      nullable = true
      defaultValue = null
    }
  ),
) { args, navigate, _ ->
  PlayAndEarnRewardsScreen(navigate, entry = paEHubEntryOf(args?.getString(ENTRY_ARG)))
}

/**
 * The Rewards hub (AND-1011), as a route and as the home Rewards tab: the balance, or a guest's
 * sign-in card, how it works, and the games. A restricted account sees the hold card in place of
 * the balance, and the games still (it is kept from rewards, never from the app).
 */
@Composable
fun PlayAndEarnRewardsScreen(
  navigate: (String) -> Unit,
  entry: PaEHubEntry = PaEHubEntry.NAV,
) {
  val scrollState = rememberScrollState()
  val (uiState, reload) = rememberPaEBundles()

  OverrideAnalyticsPlayAndEarn(
    navigate = navigate
  ) { navigateTo ->
    Column(
      modifier = Modifier
        .fillMaxSize()
        .verticalScroll(scrollState),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Text(
        text = stringResource(R.string.tag_rewards),
        style = AGTypography.Title,
        color = Palette.White,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 8.dp),
      )
      PaEHubTop(entry = entry, navigate = navigateTo)

      PaEHubGames(uiState = uiState, reload = reload, navigate = navigateTo, entry = entry)
    }
  }
}

/**
 * The hub's games: drawn under the cards above, which load and fail on their own. AND-1013: a
 * spinner while loading, and a message with Retry when empty, offline or failing.
 */
@Composable
private fun PaEHubGames(
  uiState: PaEBundlesUiState,
  reload: () -> Unit,
  navigate: (String) -> Unit,
  entry: PaEHubEntry,
) {
  // AND-1023: the funnel's first step, once per visit, the first time the games are there: the
  // home Rewards tab or the hub. Not again after a Retry.
  val paeAnalytics = rememberPaEAnalytics()
  var listTold by rememberSaveable { mutableStateOf(false) }
  LaunchedEffect(uiState is PaEBundlesUiState.Idle) {
    if (uiState is PaEBundlesUiState.Idle && !listTold) {
      listTold = true
      paeAnalytics.sendPaEListShown(
        surface = if (entry == PaEHubEntry.HOME_TAB) {
          PaEListSurface.REWARDS_TAB
        } else {
          PaEListSurface.HUB
        },
        count = listOfNotNull(uiState.bundles.keepPlaying, uiState.bundles.trending)
          .sumOf { it.apps.size },
      )
    }
  }
  when (uiState) {
    is PaEBundlesUiState.Idle -> {
      uiState.bundles.keepPlaying?.takeIf { it.apps.isNotEmpty() }?.let {
        PaEHorizontalBundleView(it, navigate)
      }
      uiState.bundles.trending?.takeIf { it.apps.isNotEmpty() }?.let {
        PaEVerticalBundleView(
          bundle = it,
          navigate = navigate,
          title = stringResource(R.string.play_and_earn_hub_earn_more_title),
        )
      }
    }

    PaEBundlesUiState.Loading -> PaEListLoading()
    PaEBundlesUiState.Empty -> PaEListEmpty(
      title = stringResource(R.string.play_and_earn_hub_empty_title),
      subtitle = stringResource(R.string.play_and_earn_hub_empty_body),
      onRetry = reload,
    )

    PaEBundlesUiState.NoConnection -> PaEListNoConnection(onRetry = reload)
    PaEBundlesUiState.Error -> PaEListError(onRetry = reload)
  }
}

/** The top card and "How it works": drawn on their own, whatever the games' list does. */
@Composable
private fun PaEHubTop(
  entry: PaEHubEntry,
  navigate: (String) -> Unit,
) {
  val paeAnalytics = rememberPaEAnalytics()
  val gateState = rememberPaERestrictedGateState()
  val (balance, retryBalance) = rememberPaEBalance()
  val balanceActions = rememberPaEBalanceActions()
  val updateApp = rememberPaEUpdateApp(navigate)
  val (inputs, refreshInputs) = rememberPaEHubInputs()
  val now = rememberHubNow(nextChangeAt = inputs.firstRedeemAt)
  // History (AND-1012), from the balance card and the hold card, only with its switch on.
  val onHistoryClick = if (rememberPaEHistoryEnabled()) {
    {
      paeAnalytics.sendPaEHubHistoryClick()
      navigate(playAndEarnHistoryRoute)
    }
  } else {
    null
  }

  // Each visit asks again: the first-redeem time (throttled), the bonus, the rate.
  val lifecycle = LocalLifecycleOwner.current.lifecycle
  LaunchedEffect(lifecycle) {
    lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) { refreshInputs() }
  }

  val signedIn = when (balance) {
    PaEBalance.Guest -> false
    PaEBalance.Loading -> null
    is PaEBalance.Loaded, PaEBalance.Failed, is PaEBalance.Refused -> true
  }
  // Once per visit, once sign-in is known: not again when the balance reloads (Retry, a sign-in),
  // nor after a rotation.
  var shownTold by rememberSaveable { mutableStateOf(false) }
  LaunchedEffect(signedIn) {
    if (!shownTold && signedIn != null) {
      shownTold = true
      paeAnalytics.sendPaEHubShown(signedIn = signedIn, entry = entry)
    }
  }

  PaEHubSignInClaim(signedIn = signedIn) { awaitSignIn ->
    if (gateState == PaERestrictedGateState.RESTRICTED) {
      val info = rememberPaERestrictionInfo()
      rememberShownOnce {
        paeAnalytics.sendPaERestrictedShown(
          reason = info?.reason?.name,
          permanent = info?.permanent == true,
        )
      }
      PaERestrictedHold(
        units = (balance as? PaEBalance.Loaded)?.units,
        info = info,
        onSeeHistory = onHistoryClick,
      )
    } else {
      val card = paEHubCard(
        balance = balance,
        threshold = inputs.threshold,
        rate = inputs.rate,
        configuredReward = inputs.configuredReward,
        firstRedeemAt = inputs.firstRedeemAt,
        now = now,
        bonusUnits = inputs.bonusUnits,
      )
      PaEHubCardView(
        card = card,
        now = now,
        onRetry = retryBalance,
        onRedeemClick = { enabled, blockedBy ->
          paeAnalytics.sendPaEHubRedeemClick(enabled = enabled, blockedBy = blockedBy)
          if (enabled) navigate(redeemRewardRoute)
        },
        onSignInClick = {
          paeAnalytics.sendPaEHubSignInClick()
          awaitSignIn()
          navigate(buildPlayAndEarnRewardSignInRoute(PaESignInSource.HUB))
        },
        onHistoryClick = onHistoryClick,
        // AND-1026: a refused balance's own buttons.
        tryAgain = balanceActions.tryAgainState,
        onBlockedAction = { code, action ->
          when (action) {
            PaEBlockedAction.TRY_AGAIN -> balanceActions.tryAgainVpn()
            PaEBlockedAction.UPDATE -> {
              balanceActions.clicked(code, action)
              updateApp()
            }

            else -> balanceActions.clicked(code, action)
          }
        },
      )
    }
  }

  PaEHowItWorks(
    threshold = inputs.threshold,
    reward = rewardAmount(inputs.configuredReward).takeIf { unitsPerMoney(inputs.rate) != null },
    modifier = Modifier.padding(top = 16.dp),
  )
}

/**
 * The time the cards are drawn for: read again each time the screen comes to the front, and when
 * the first-redeem wait ends while it is shown, so Redeem enables without a reload.
 */
@Composable
private fun rememberHubNow(nextChangeAt: Instant?): Instant {
  var now by remember { mutableStateOf(Instant.now()) }
  val lifecycle = LocalLifecycleOwner.current.lifecycle
  LaunchedEffect(lifecycle, nextChangeAt) {
    lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
      now = Instant.now()
      // The delay's clock is not the wall clock: wake again until the wait is really over.
      while (true) {
        val wait = millisUntilFirstRedeemWaitEnds(nextChangeAt, now) ?: break
        delay(wait.coerceAtLeast(1L))
        now = Instant.now()
      }
    }
  }
  return now
}

/**
 * Signing in from the hub's card claims the welcome bonus on the way back, as the games feed's
 * card does; kept here, as the card itself goes once signed in. [content] is given what to call
 * before leaving for the sign-in.
 */
@Composable
private fun PaEHubSignInClaim(
  signedIn: Boolean?,
  content: @Composable (awaitSignIn: () -> Unit) -> Unit,
) {
  var awaitingSignIn by rememberSaveable { mutableStateOf(false) }
  // Back from the sign-in still a guest (it was left, or failed): the claim is no longer awaited,
  // so a later sign-in elsewhere does not claim from here. The balance may say "guest" for a
  // moment after a sign-in that worked, until it hears of the new account: a sign-in that lands
  // within [SIGN_IN_SETTLE_MS] restarts this and is still claimed.
  val lifecycle = LocalLifecycleOwner.current.lifecycle
  LaunchedEffect(lifecycle, signedIn) {
    lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
      if (signedIn == false && awaitingSignIn) {
        delay(SIGN_IN_SETTLE_MS)
        awaitingSignIn = false
      }
    }
  }
  runPreviewable(
    preview = {},
    real = {
      val viewModel = hiltViewModel<SignInRewardViewModel>()
      val rewardState by viewModel.rewardState.collectAsState()
      val rewardType = rememberPreferredPaEReward()
      val paeAnalytics = rememberPaEAnalytics()
      LaunchedEffect(signedIn, rewardState) {
        val reward = rewardToAutoClaim(awaitingSignIn, signedIn == true, rewardState)
        if (reward != null) {
          awaitingSignIn = false
          viewModel.claim(reward.copy(paERewardType = rewardType))
          paeAnalytics.sendPaERewardClaimed(
            source = PaEAnalytics.SOURCE_HUB,
            rewardType = rewardType,
            units = reward.units,
          )
        }
      }
    }
  )
  content { awaitingSignIn = true }
}

@Composable
fun PaEHorizontalBundleView(
  bundle: PaEBundle,
  navigate: (String) -> Unit
) {
  Column(
    modifier = Modifier
      .fillMaxWidth()
      .padding(start = 16.dp, top = 16.dp, bottom = 16.dp),
    verticalArrangement = Arrangement.spacedBy(16.dp)
  ) {
    PaESectionHeader(
      icon = getPlayPauseIcon(),
      text = stringResource(R.string.play_and_earn_keep_playing_title)
    )
    PaEHorizontalCarousel(
      apps = bundle.apps,
      modifier = Modifier.fillMaxWidth()
    ) { index ->
      val app = bundle.apps[index]
      PaEDefaultAppItem(
        app = app,
        onClick = {
          navigate(
            buildAppViewRoute(app, isGamified = true).withItemPosition(index)
          )
        },
        navigate = navigate,
        position = index,
      )
    }
  }
}

@Composable
fun PaEVerticalBundleView(
  bundle: PaEBundle,
  navigate: (String) -> Unit,
  title: String = stringResource(R.string.play_and_earn_everyones_favourites_title),
) {
  Column(
    modifier = Modifier
      .fillMaxWidth()
      .padding(all = 16.dp),
    verticalArrangement = Arrangement.spacedBy(16.dp)
  ) {
    PaESectionHeader(
      icon = getThumbUpIcon(),
      text = title
    )
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .fillMaxHeight(),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
      bundle.apps.forEachIndexed { index, app ->
        PaELargeAppItem(
          app = app,
          onClick = { navigate(buildAppViewRoute(app, isGamified = true).withItemPosition(index)) },
          navigate = navigate,
          position = index,
        )
      }
    }
  }
}

@Preview
@Composable
private fun PlayAndEarnRewardsScreenPreview() {
  PlayAndEarnRewardsScreen(
    navigate = {}
  )
}
