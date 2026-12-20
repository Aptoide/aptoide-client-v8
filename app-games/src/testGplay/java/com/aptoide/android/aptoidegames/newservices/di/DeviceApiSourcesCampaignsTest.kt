package com.aptoide.android.aptoidegames.newservices.di

import cm.aptoide.pt.test.gherkin.coScenario
import kotlinx.coroutines.ExperimentalCoroutinesApi
import okhttp3.mockwebserver.MockWebServer
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

// The Play build has never made the attribution calls of the catalog it reads from the new
// services. That the service now sends them changes nothing there until it is decided to.
@ExperimentalCoroutinesApi
internal class DeviceApiSourcesCampaignsTest {

  private val server = MockWebServer()

  @BeforeEach
  fun setUp() = server.start()

  @AfterEach
  fun tearDown() = server.shutdown()

  @Test
  fun `The sources built for the Play build make no download call for an app read`() =
    coScenario {
      m Given "a service whose every app read is tracked, and what the build makes calls with"
      val reading = TrackedAppsReading(server)

      m When "an app is read through each source as the build builds it and reports a download"
      reading.readAndReportDownloads()

      m Then "no call is made"
      assertEquals(emptyList<String>(), reading.calls.made)
    }
}
