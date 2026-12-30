package com.aptoide.android.aptoidegames.ads.competitive

import android.content.pm.PackageInfo
import cm.aptoide.pt.install_manager.App
import cm.aptoide.pt.install_manager.Task
import cm.aptoide.pt.install_manager.dto.Constraints
import cm.aptoide.pt.install_manager.dto.InstallPackageInfo
import cm.aptoide.pt.test.gherkin.coScenario
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runCurrent
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
internal class InstallEndTest {

  @Test
  fun `A game that gets installed ends the wait, with a task or by another store`() =
    coScenario { scope ->
      m Given "a game with an install under way, and one that Google Play installs"
      val ours = FakeApp(FakeTask(Task.Type.INSTALL, Task.State.Installing(50)))
      val play = FakeApp()
      val ends = listOf(ours, play).map { scope.backgroundScope.async { it.awaitInstall() } }
      scope.runCurrent()
      val before = ends.map { it.isCompleted }

      m When "each is installed"
      listOf(ours, play).forEach { it.packageInfoFlow.value = PackageInfo() }
      scope.runCurrent()

      m Then "both are installs"
      assertEquals(listOf(false, false), before)
      assertEquals(listOf(true, true), ends.map { it.await() })
    }

  @Test
  fun `An install that stops ends the wait, wherever it was stopped`() = coScenario { scope ->
    m Given "installs that start after they are waited for"
    val stops = listOf(
      Task.State.Canceled, Task.State.Failed, Task.State.Aborted, Task.State.OutOfSpace,
    )
    val apps = stops.map { FakeApp() }
    val ends = apps.map { scope.backgroundScope.async { it.awaitInstall() } }
    val tasks = apps.map { app ->
      FakeTask(Task.Type.INSTALL, Task.State.Pending).also { app.taskFlow.value = it }
    }
    scope.runCurrent()

    m When "each stops in its own way"
    tasks.zip(stops).forEach { (task, stop) -> task.stateAndProgress.value = stop }
    scope.runCurrent()

    m Then "none is an install"
    assertEquals(stops.map { false }, ends.map { it.isCompleted && it.await() })
    assertEquals(stops.map { true }, ends.map { it.isCompleted })
  }

  @Test
  fun `An uninstall that stops says nothing of the install`() = coScenario { scope ->
    m Given "an install that is waited for"
    val app = FakeApp()
    val end = scope.backgroundScope.async { app.awaitInstall() }

    m When "a task that removes the game is called off"
    app.taskFlow.value = FakeTask(Task.Type.UNINSTALL, Task.State.Canceled)
    scope.runCurrent()

    m Then "the install is still waited for"
    assertEquals(false, end.isCompleted)
  }

  private class FakeApp(task: Task? = null) : App {
    override val packageName = BLOCKAMO
    override val packageInfoFlow = MutableStateFlow<PackageInfo?>(null)
    override val packageInfo: PackageInfo? get() = packageInfoFlow.value
    override val updatesOwnerPackageName: String? = null
    override val taskFlow = MutableStateFlow(task)
    override val task: Task? get() = taskFlow.value

    override fun canInstall(
      installPackageInfo: InstallPackageInfo,
      constraints: Constraints,
    ): Throwable? = null

    override fun install(
      installPackageInfo: InstallPackageInfo,
      constraints: Constraints,
    ): Task = error("not asked for")

    override fun uninstall(constraints: Constraints): Task = error("not asked for")
  }

  private class FakeTask(override val type: Task.Type, state: Task.State) : Task {
    override val packageName = BLOCKAMO
    override val installPackageInfo = InstallPackageInfo(versionCode = 1)
    override val constraints =
      Constraints(checkForFreeSpace = false, networkType = Constraints.NetworkType.ANY)
    override val stateAndProgress = MutableStateFlow(state)
    override val state: Task.State get() = stateAndProgress.value
    override val isFinished = false
    override fun allowDownloadOnMetered() = Unit
    override fun cancel() = Unit
  }
}
