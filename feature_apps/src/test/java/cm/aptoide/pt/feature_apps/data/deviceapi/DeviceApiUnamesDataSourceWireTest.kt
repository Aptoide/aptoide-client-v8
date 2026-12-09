package cm.aptoide.pt.feature_apps.data.deviceapi

import cm.aptoide.pt.device_api.error.DeviceApiException
import cm.aptoide.pt.device_api.generated.api.UnamesApi
import cm.aptoide.pt.test.gherkin.coScenario
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.SocketPolicy
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.io.IOException

/**
 * The name an app goes by in a link of the site, resolved to its package, down to the wire:
 * through the generated interface and the same Retrofit and Gson stack as the app.
 */
@ExperimentalCoroutinesApi
internal class DeviceApiUnamesDataSourceWireTest {

  private val server = MockWebServer()

  @BeforeEach
  fun setUp() = server.start()

  @AfterEach
  fun tearDown() = server.shutdown()

  @Test
  fun `A name is resolved by its own route, with nothing else asked`() = coScenario { scope ->
    m Given "a service that knows the name"
    server.enqueue(
      MockResponse().setBody(
        """{"package_name":"com.supercell.clashroyale","uname":"clash-royale","blocked_locales":[]}"""
      )
    )

    m When "the name is resolved"
    val packageName = dataSource(scope).packageOf(uname = "clash-royale")

    m Then "its route is asked for the name alone: a name is the same in every catalog"
    val url = server.takeRequest().requestUrl!!
    assertEquals("/android/v1/unames/clash-royale", url.encodedPath)
    assertNull(url.encodedQuery)
    m And "the package it stands for comes back"
    assertEquals("com.supercell.clashroyale", packageName)
  }

  @Test
  fun `A name nobody has is not in the catalog`() = coScenario { scope ->
    m Given "a service that does not know the name"
    server.enqueue(
      MockResponse()
        .setResponseCode(404)
        .setHeader("Content-Type", "application/problem+json")
        .setBody(
          """{"type":"about:blank","title":"Not Found","status":404,"detail":"unknown uname"}"""
        )
    )

    m When "the name is resolved"
    val failure = runCatching { dataSource(scope).packageOf(uname = "no-such-name") }
      .exceptionOrNull()

    m Then "it fails as an app the catalog does not hold"
    assertInstanceOf(DeviceApiException.NotInVariant::class.java, failure)
  }

  @Test
  fun `An answer naming no package is a failure, not an app with no name`() =
    coScenario { scope ->
      m Given "a service that answers a name without its package"
      server.enqueue(MockResponse().setBody("""{"uname":"clash-royale"}"""))

      m When "the name is resolved"
      val failure = runCatching { dataSource(scope).packageOf(uname = "clash-royale") }
        .exceptionOrNull()

      m Then "it fails, with no status to blame"
      assertInstanceOf(DeviceApiException.Generic::class.java, failure)
      assertEquals(DeviceApiException.NO_STATUS, (failure as DeviceApiException).statusCode)
    }

  @Test
  fun `A connection that drops reaches the caller as it is`() = coScenario { scope ->
    m Given "a service that hangs up"
    server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AT_START))

    m When "the name is resolved"
    val failure = runCatching { dataSource(scope).packageOf(uname = "clash-royale") }
      .exceptionOrNull()

    m Then "the failure is the connection's, so the screen can tell it apart"
    assertInstanceOf(IOException::class.java, failure)
  }

  private fun dataSource(scope: TestScope) = DeviceApiUnamesDataSource(
    api = Retrofit.Builder()
      .baseUrl(server.url("/"))
      .addConverterFactory(GsonConverterFactory.create())
      .build()
      .create(UnamesApi::class.java),
    dispatcher = StandardTestDispatcher(scope.testScheduler),
  )
}
