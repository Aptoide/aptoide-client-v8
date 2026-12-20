package com.aptoide.android.aptoidegames.apkfy

import cm.aptoide.pt.device_api.error.DeviceApiException
import cm.aptoide.pt.device_api.generated.api.AppsApi
import cm.aptoide.pt.device_api.network.DeviceProfile
import cm.aptoide.pt.test.gherkin.coScenario
import com.aptoide.android.aptoidegames.apkfy.di.apkfyCatalogFallback
import com.aptoide.android.aptoidegames.newservices.CATALOG_VARIANT
import com.aptoide.android.aptoidegames.newservices.di.RecordedCalls
import kotlinx.coroutines.ExperimentalCoroutinesApi
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory

// Apkfy brings people in for titles Aptoide never distributed. Those are found among the apps
// Google certifies, not in the catalog curated for Aptoide Games, so the fallback must keep
// asking for that catalog whatever the rest of the build reads.
@ExperimentalCoroutinesApi
internal class ApkfyCatalogFallbackTest {

  private val server = MockWebServer()

  @BeforeEach
  fun setUp() = server.start()

  @AfterEach
  fun tearDown() = server.shutdown()

  private fun fallback(calls: RecordedCalls = RecordedCalls()) = apkfyCatalogFallback(
    api = Retrofit.Builder()
      .baseUrl(server.url("/"))
      .addConverterFactory(GsonConverterFactory.create())
      .build()
      .create(AppsApi::class.java),
    storeName = "a-store",
    campaignRepository = calls,
    deviceProfile = {
      DeviceProfile(sdk = 34, abis = listOf("arm64-v8a"), tv = false, density = 480)
    },
    locale = { "pt-PT" },
  )

  @Test
  fun `A title the service tracks carries its download call, made as the build makes them`() =
    coScenario {
      m Given "a service that knows the title and tracks it, and what the build makes calls with"
      server.enqueue(
        MockResponse().setBody(
          """{"package_name":"com.cohort","tracking_urls":{"download":[""" +
            """{"name":"aptoide-mmp","url":"https://mmp.test/download?p=com.cohort"}]}}"""
        )
      )
      val calls = RecordedCalls()

      m When "the fallback is asked for it and the title's download is reported"
      fallback(calls).detail("com.cohort").campaigns?.sendDownloadEvent(type = "aptoide-mmp")

      m Then "the call sent with it is made through what the build was given"
      assertEquals(listOf("https://mmp.test/download?p=com.cohort"), calls.made)
    }

  @Test
  fun `A title is looked up among the apps Google certifies`() = coScenario {
    m Given "a service that knows the title"
    server.enqueue(MockResponse().setBody("""{"package_name":"com.cohort","name":"Cohort"}"""))

    m When "the fallback is asked for it"
    val app = fallback().detail("com.cohort")

    m Then "its detail is asked for in the Google certified catalog, in the app's language"
    val url = server.takeRequest().requestUrl!!
    assertEquals("/android/v1/apps/com.cohort", url.encodedPath)
    assertEquals("google-certified", url.queryParameter("variant"))
    assertEquals("pt-PT", url.queryParameter("locale"))
    assertEquals("Cohort", app.name)
  }

  @Test
  fun `That is not the catalog the rest of the build reads`() = coScenario {
    m Given "Aptoide Games off Google Play, which reads its own curated catalog"
    val ofTheBuild = CATALOG_VARIANT.slug
    server.enqueue(MockResponse().setBody("""{"package_name":"com.cohort"}"""))

    m When "the fallback is asked for a title"
    fallback().detail("com.cohort")

    m Then "it asks in another catalog than the build's"
    assertEquals("aptoide-games", ofTheBuild)
    assertNotEquals(ofTheBuild, server.takeRequest().requestUrl!!.queryParameter("variant"))
  }

  @Test
  fun `A title Google does not certify is reported as not in the catalog`() = coScenario {
    m Given "a service that does not hold the title in that catalog"
    server.enqueue(
      MockResponse()
        .setResponseCode(404)
        .setHeader("Content-Type", "application/problem+json")
        .setBody("""{"title":"Not Found","status":404,"detail":"Not in this catalog."}""")
    )

    m When "the fallback is asked for it"
    val failure = runCatching { fallback().detail("com.unknown") }.exceptionOrNull()

    m Then "the failure says so, which is what apkfy falls through on"
    assertInstanceOf(DeviceApiException.NotInVariant::class.java, failure)
  }
}
