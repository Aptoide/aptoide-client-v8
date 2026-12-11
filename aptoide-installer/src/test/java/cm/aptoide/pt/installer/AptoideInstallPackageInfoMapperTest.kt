package cm.aptoide.pt.installer

import cm.aptoide.pt.feature_apps.data.App
import cm.aptoide.pt.feature_apps.data.AppRepository
import cm.aptoide.pt.feature_apps.data.File
import cm.aptoide.pt.feature_apps.data.SplitsRepository
import cm.aptoide.pt.feature_apps.data.emptyApp
import cm.aptoide.pt.feature_apps.data.model.DynamicSplitJSON
import cm.aptoide.pt.feature_apps.domain.AppMetaUseCase
import cm.aptoide.pt.feature_apps.domain.AppOrigin
import cm.aptoide.pt.feature_apps.domain.NotInstallableException
import cm.aptoide.pt.feature_apps.domain.UnavailableReason
import cm.aptoide.pt.feature_flags.domain.FeatureFlags
import cm.aptoide.pt.test.gherkin.coScenario
import kotlinx.coroutines.ExperimentalCoroutinesApi
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

// Every install passes here to learn its files. An app of the new services whose files
// cannot be installed is stopped here, whatever screen the install was started from.
@ExperimentalCoroutinesApi
internal class AptoideInstallPackageInfoMapperTest {

  @Test
  fun `An app read whole that cannot be installed is refused before any file is named`() =
    coScenario {
      m Given "an app the app view read from the new services, with a file served over http"
      val app = listed.copy(hasMeta = true, file = file.copy(path = "http://dl/base"))
      val world = World(read = { error("the app is complete: nothing more is read") })

      m When "its install is prepared"
      val refusal = runCatching { world.mapper.map(app) }.exceptionOrNull()

      m Then "it is refused, as not installable yet"
      assertEquals(
        UnavailableReason.NOT_INSTALLABLE_YET,
        (refusal as NotInstallableException).reason,
      )
    }

  @Test
  fun `A card's app is read first, and refused if what was read cannot be installed`() =
    coScenario {
      m Given "a card of the new services, whose app the service lists with no files yet"
      val card = listed.copy(hasMeta = false)
      val sentinel = listed.copy(versionCode = 0, file = noFile)
      val world = World(read = { sentinel })

      m When "its install is prepared"
      val refusal = runCatching { world.mapper.map(card) }.exceptionOrNull()

      m Then "the app was read, and the install refused"
      assertEquals(listOf("package_name=com.example.game"), world.sourcesRead)
      assertTrue(refusal is NotInstallableException)
    }

  @Test
  fun `An app that needs a newer Android is refused for that`() = coScenario {
    m Given "an app of the new services whose release needs a newer Android than the device's"
    val app = listed.copy(hasMeta = true, minSdk = DEVICE_SDK + 1)
    val world = World(read = { error("the app is complete: nothing more is read") })

    m When "its install is prepared"
    val refusal = runCatching { world.mapper.map(app) }.exceptionOrNull()

    m Then "it is refused, for the Android it needs"
    assertEquals(UnavailableReason.MIN_SDK, (refusal as NotInstallableException).reason)
  }

  private class World(read: () -> App) {
    val sourcesRead = mutableListOf<String>()

    val mapper = AptoideInstallPackageInfoMapper(
      appMetaUseCase = AppMetaUseCase(
        appRepository = object : AppRepository {
          override suspend fun getApp(packageName: String): App = read()
          override suspend fun getAppMeta(source: String): App {
            sourcesRead += source
            return read()
          }
        },
        splitsRepository = object : SplitsRepository {
          override suspend fun getAppsDynamicSplits(md5: String) = emptyList<DynamicSplitJSON>()
        },
        featureFlags = object : FeatureFlags {},
      ),
      deviceSdk = { DEVICE_SDK },
    )
  }

  private companion object {
    const val DEVICE_SDK = 30

    val file = File(md5 = "0".repeat(32), size = 10, path = "https://dl/base", path_alt = "")
    val noFile = File(md5 = "", size = 0, path = "", path_alt = "")

    val listed = emptyApp.copy(
      packageName = "com.example.game",
      versionCode = 9,
      file = file,
      origin = AppOrigin.DEVICE_API,
      minSdk = 24,
    )
  }
}
