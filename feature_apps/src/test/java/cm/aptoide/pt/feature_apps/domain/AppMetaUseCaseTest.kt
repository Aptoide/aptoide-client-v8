package cm.aptoide.pt.feature_apps.domain

import cm.aptoide.pt.feature_apps.data.Aab
import cm.aptoide.pt.feature_apps.data.App
import cm.aptoide.pt.feature_apps.data.AppRepository
import cm.aptoide.pt.feature_apps.data.File
import cm.aptoide.pt.feature_apps.data.Split
import cm.aptoide.pt.feature_apps.data.SplitsRepository
import cm.aptoide.pt.feature_apps.data.emptyApp
import cm.aptoide.pt.feature_apps.data.model.DynamicSplitJSON
import cm.aptoide.pt.feature_flags.domain.FeatureFlags
import cm.aptoide.pt.test.gherkin.coScenario
import kotlinx.coroutines.ExperimentalCoroutinesApi
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

// An app of the new services comes with every file of its release. v7 keeps the feature and
// asset packs of a bundle apart, in a second call keyed by the checksum of a v7 file - which
// an app of the new services does not have.
@ExperimentalCoroutinesApi
internal class AppMetaUseCaseTest {

  @Test
  fun `An app of the new services with splits asks v7 for nothing`() = coScenario {
    m Given "an app read from the new services, whose release ships a split"
    val world = World(bundled.copy(origin = AppOrigin.DEVICE_API))

    m When "its details are read"
    val app = world.useCase.getMetaInfo("package_name=com.example.game")

    m Then "the splits are the ones the service listed, and v7 was not asked for more"
    assertEquals(listOf("arm64"), app.aab?.baseSplits?.map { it.type })
    assertTrue(world.splitsAskedFor.isEmpty())
  }

  @Test
  fun `A v7 app with splits still asks v7 for its packs`() = coScenario {
    m Given "an app read from v7, whose release ships a split"
    val world = World(bundled.copy(origin = AppOrigin.V7))

    m When "its details are read"
    world.useCase.getMetaInfo("package_name=com.example.game")

    m Then "v7 is asked for the packs of that file"
    assertEquals(listOf(bundled.md5), world.splitsAskedFor)
  }

  @Test
  fun `An app read is one the installer needs to ask nothing more about`() = coScenario {
    m Given "an app read from the new services"
    val world = World(bundled.copy(origin = AppOrigin.DEVICE_API))

    m When "its details are read"
    val app = world.useCase.getMetaInfo("package_name=com.example.game")

    m Then "it is complete"
    assertTrue(app.hasMeta)
  }

  private class World(app: App) {
    val splitsAskedFor = mutableListOf<String>()

    val useCase = AppMetaUseCase(
      appRepository = object : AppRepository {
        override suspend fun getApp(packageName: String): App = app
        override suspend fun getAppMeta(source: String): App = app
      },
      splitsRepository = object : SplitsRepository {
        override suspend fun getAppsDynamicSplits(md5: String): List<DynamicSplitJSON> {
          splitsAskedFor += md5
          return emptyList()
        }
      },
      featureFlags = object : FeatureFlags {},
    )
  }

  private companion object {
    val bundled = emptyApp.copy(
      packageName = "com.example.game",
      md5 = "0".repeat(32),
      versionCode = 9,
      file = File(md5 = "0".repeat(32), size = 10, path = "https://dl/base", path_alt = ""),
      aab = Aab(
        requiredSplitTypes = emptyList(),
        baseSplits = listOf(
          Split(
            type = "arm64",
            file = File(md5 = "1".repeat(32), size = 10, path = "https://dl/arm64", path_alt = ""),
          )
        ),
      ),
    )
  }
}
