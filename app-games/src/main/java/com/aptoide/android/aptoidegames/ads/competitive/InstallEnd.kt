package com.aptoide.android.aptoidegames.ads.competitive

import cm.aptoide.pt.install_manager.App
import cm.aptoide.pt.install_manager.Task
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapConcat
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge

private val STOPPED = setOf(
  Task.State.Aborted,
  Task.State.Canceled,
  Task.State.Failed,
  Task.State.OutOfSpace,
)

/**
 * Waits for the install that is starting to end, and says whether it left the app installed. It
 * may be called off from any screen, or from its notification: the task is what tells. One that
 * Google Play does has no task here, and is only known by the app it leaves.
 */
@OptIn(ExperimentalCoroutinesApi::class)
internal suspend fun App.awaitInstall(): Boolean = merge(
  packageInfoFlow.filterNotNull().map { true },
  taskFlow.filterNotNull()
    .filter { it.type == Task.Type.INSTALL }
    .flatMapConcat { it.stateAndProgress }
    .filter { it in STOPPED }
    .map { false },
).first()
