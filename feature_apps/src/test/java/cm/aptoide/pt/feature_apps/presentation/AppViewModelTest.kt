package cm.aptoide.pt.feature_apps.presentation

import cm.aptoide.pt.device_api.error.DeviceApiException
import cm.aptoide.pt.feature_apps.data.App
import cm.aptoide.pt.feature_apps.data.AppRepository
import cm.aptoide.pt.feature_apps.data.SplitsRepository
import cm.aptoide.pt.feature_apps.data.emptyApp
import cm.aptoide.pt.feature_apps.data.model.DynamicSplitJSON
import cm.aptoide.pt.feature_apps.domain.AppMetaUseCase
import cm.aptoide.pt.feature_flags.domain.FeatureFlags
import cm.aptoide.pt.test.gherkin.coScenario
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

// What the app view ends up showing once the app has been asked for
@ExperimentalCoroutinesApi
internal class AppViewModelTest {

  @BeforeEach
  fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

  @AfterEach
  fun tearDown() = Dispatchers.resetMain()

  @Test
  fun `An app that was read is shown`() = coScenario {
    m Given "an app the service answers with"
    val app = emptyApp.copy(packageName = "com.example.game")

    m When "the app view asks for it"
    val viewModel = viewModel { app }

    m Then "it is shown, complete"
    assertEquals(AppUiState.Idle(app.copy(hasMeta = true)), viewModel.uiState.value)
  }

  @Test
  fun `An app the service removed ends as not to be had, with the reason`() = coScenario {
    m Given "an app the service says was removed"

    m When "the app view asks for it"
    val viewModel = viewModel { throw DeviceApiException.Removed("Taken down") }

    m Then "the screen says so"
    assertEquals(
      AppUiState.Unavailable(AppUnavailable.Removed("Taken down")),
      viewModel.uiState.value,
    )
  }

  // A cancelled read is nobody's error: the screen that asked is gone, or asked again
  @Test
  fun `A read that was cancelled is not shown as an error`() = coScenario {
    m Given "a read that is cancelled before it answers"

    m When "the app view asks for the app"
    val viewModel = viewModel { throw CancellationException("left the screen") }

    m Then "no error is shown"
    assertEquals(AppUiState.Loading, viewModel.uiState.value)
  }

  private fun viewModel(read: () -> App) = AppViewModel(
    appMetaUseCase = AppMetaUseCase(
      appRepository = object : AppRepository {
        override suspend fun getApp(packageName: String): App = read()
        override suspend fun getAppMeta(source: String): App = read()
      },
      splitsRepository = object : SplitsRepository {
        override suspend fun getAppsDynamicSplits(md5: String) = emptyList<DynamicSplitJSON>()
      },
      featureFlags = object : FeatureFlags {},
    ),
    source = "package_name=com.example.game",
  )
}
