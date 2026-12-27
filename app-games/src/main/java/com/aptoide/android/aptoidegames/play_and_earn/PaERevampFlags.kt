package com.aptoide.android.aptoidegames.play_and_earn

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import cm.aptoide.pt.extensions.runPreviewable
import cm.aptoide.pt.feature_flags.domain.FeatureFlags
import com.aptoide.android.aptoidegames.BuildConfig
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

/*
 * The remote switches of the Play & Earn revamp (AND-1003, plan section 3.1). They are kill
 * switches, not experiments: each turns a part of the revamp off and the app falls back to what it
 * showed before. The shipped values are in res/xml/remote_config_defaults.xml.
 *
 * A changed value reaches a phone on its second start after the change (the flags are fetched at
 * start and read from the last fetch), so a switch is a rollback within a day or two, not within
 * minutes.
 */

/** The Rewards item in the bottom bar, and the hub as its destination (C6, C7). */
internal const val PAE_REWARDS_NAV_ENABLED_KEY = "pae_rewards_nav_enabled"
internal const val PAE_REWARDS_NAV_ENABLED_DEFAULT = true

/** The four install states of the Rewards tab; off is the "Rewards paused" view (C2). */
internal const val PAE_INSTALL_STATES_ENABLED_KEY = "pae_install_states_enabled"
internal const val PAE_INSTALL_STATES_ENABLED_DEFAULT = true

/** The History button and screen (C8). */
internal const val PAE_HISTORY_ENABLED_KEY = "pae_history_enabled"
internal const val PAE_HISTORY_ENABLED_DEFAULT = false

/** Hours after an install before the Rewards tab says it could not confirm it (C2). */
internal const val PAE_CONFIRM_WAIT_HOURS_KEY = "pae_confirm_wait_hours"
internal const val PAE_CONFIRM_WAIT_HOURS_DEFAULT = 24

/** Minutes a game first opened after that wait keeps "Confirming" (C2, decision P2). */
internal const val PAE_CONFIRM_GRACE_MINUTES_KEY = "pae_confirm_grace_minutes"
internal const val PAE_CONFIRM_GRACE_MINUTES_DEFAULT = 60

/**
 * The wait in hours, from its remote text. A value that is not a whole number, or is below 1,
 * gives the default: a wait set wrong must not tell users "could not confirm" at once.
 */
internal fun confirmWaitHours(raw: String?): Int = positiveOr(raw, PAE_CONFIRM_WAIT_HOURS_DEFAULT)

/**
 * The grace in minutes, from its remote text. As the wait, below 1 gives the default (the
 * ticket's rule): a grace cannot be removed by a 0 set by mistake.
 */
internal fun confirmGraceMinutes(raw: String?): Int =
  positiveOr(raw, PAE_CONFIRM_GRACE_MINUTES_DEFAULT)

suspend fun FeatureFlags.paeConfirmWaitHours(): Int =
  confirmWaitHours(getFlagAsString(PAE_CONFIRM_WAIT_HOURS_KEY))

suspend fun FeatureFlags.paeConfirmGraceMinutes(): Int =
  confirmGraceMinutes(getFlagAsString(PAE_CONFIRM_GRACE_MINUTES_KEY))

private fun positiveOr(raw: String?, default: Int): Int =
  raw?.trim()?.toIntOrNull()?.takeIf { it >= 1 } ?: default

@HiltViewModel
class PaERevampFlagsProvider @Inject constructor(
  val featureFlags: FeatureFlags,
) : ViewModel()

@Composable
fun rememberPaERewardsNavEnabled(): Boolean =
  rememberPaEFlag(PAE_REWARDS_NAV_ENABLED_KEY, PAE_REWARDS_NAV_ENABLED_DEFAULT)

@Composable
fun rememberPaEInstallStatesEnabled(): Boolean =
  rememberPaEFlag(PAE_INSTALL_STATES_ENABLED_KEY, PAE_INSTALL_STATES_ENABLED_DEFAULT)

/** Always on in dev builds; the switch decides in prod ones. */
@Composable
fun rememberPaEHistoryEnabled(): Boolean =
  BuildConfig.FLAVOR_mode == "dev" ||
    rememberPaEFlag(PAE_HISTORY_ENABLED_KEY, PAE_HISTORY_ENABLED_DEFAULT)

/**
 * A switch as Compose state. It starts at its shipped default, not at false, so a switch that is
 * on does not draw its off path for a frame while the value is read.
 */
@Composable
private fun rememberPaEFlag(key: String, default: Boolean): Boolean = runPreviewable(
  preview = { default },
  real = {
    val vm = hiltViewModel<PaERevampFlagsProvider>()
    var enabled by remember(key) { mutableStateOf(default) }
    LaunchedEffect(key) { enabled = vm.featureFlags.getFlag(key, default) }
    enabled
  },
)
