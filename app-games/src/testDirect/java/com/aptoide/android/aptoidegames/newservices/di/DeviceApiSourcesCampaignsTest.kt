package com.aptoide.android.aptoidegames.newservices.di

import cm.aptoide.pt.test.gherkin.coScenario
import kotlinx.coroutines.ExperimentalCoroutinesApi
import okhttp3.mockwebserver.MockWebServer
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

// A direct build reports the apps of the new services to the attribution service as it
// reports those of v7, whichever of its sources an app was read from.
@ExperimentalCoroutinesApi
internal class DeviceApiSourcesCampaignsTest {

  private val server = MockWebServer()

  @BeforeEach
  fun setUp() = server.start()

  @AfterEach
  fun tearDown() = server.shutdown()

  @Test
  fun `The sources built for a direct build make the download call of each app read`() =
    coScenario {
      m Given "a service whose every app read is tracked, and what the build makes calls with"
      val reading = TrackedAppsReading(server)

      m When "an app is read through each source as the build builds it and reports a download"
      reading.readAndReportDownloads()

      m Then "each app made its call through what the build was given"
      assertEquals(
        listOf("list", "detail", "collection", "home", "update")
          .map { "https://mmp.test/download?from=$it" },
        reading.calls.made,
      )
    }
}
