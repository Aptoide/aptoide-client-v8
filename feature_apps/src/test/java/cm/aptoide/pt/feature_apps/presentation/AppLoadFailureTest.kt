package cm.aptoide.pt.feature_apps.presentation

import cm.aptoide.pt.device_api.error.DeviceApiException
import cm.aptoide.pt.test.gherkin.scenario
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import java.io.IOException
import java.net.UnknownHostException

// What the app view shows when an app could not be read. The new services say why an app is
// not to be had, and the screen repeats it; a connection that failed can be tried again; the
// rest is an error with nothing to add.
internal class AppLoadFailureTest {

  @Test
  fun `A removed app says so, with the reason the service gives`() = scenario {
    m Given "an app removed by the service, which says why"
    val failure = DeviceApiException.Removed(reason = "Removed at the developer's request")

    m When "the app view is told"
    val state = failure.toAppUiState()

    m Then "it shows the app as removed, with that reason"
    assertEquals(
      AppUiState.Unavailable(AppUnavailable.Removed("Removed at the developer's request")),
      state,
    )
  }

  @Test
  fun `A removed app with no reason given still says it was removed`() = scenario {
    m Given "an app removed by the service, which gives no reason"
    val failure = DeviceApiException.Removed(reason = null)

    m When "the app view is told"
    val state = failure.toAppUiState()

    m Then "it shows the app as removed, with nothing added"
    assertEquals(AppUiState.Unavailable(AppUnavailable.Removed(null)), state)
  }

  @Test
  fun `An app kept from this country says so`() = scenario {
    m Given "an app the service does not serve in the country of the request"
    val failure = DeviceApiException.CountryUnavailable(reason = "Not available in PT")

    m When "the app view is told"
    val state = failure.toAppUiState()

    m Then "it shows the app as not available in this country"
    assertEquals(AppUiState.Unavailable(AppUnavailable.Country), state)
  }

  @Test
  fun `An age-restricted app says from what age it is`() = scenario {
    m Given "an app the service keeps for those of 18 and over"
    val failure = DeviceApiException.AgeRestricted(ageRating = 18, reason = "Age restricted")

    m When "the app view is told"
    val state = failure.toAppUiState()

    m Then "it shows the app as age-restricted, with the age"
    assertEquals(AppUiState.Unavailable(AppUnavailable.AgeRestricted(18)), state)
  }

  @Test
  fun `An age-restricted app with no age given still says it is restricted`() = scenario {
    m Given "an app the service restricts by age without saying which"
    val failure = DeviceApiException.AgeRestricted(ageRating = null, reason = null)

    m When "the app view is told"
    val state = failure.toAppUiState()

    m Then "it shows the app as age-restricted"
    assertEquals(AppUiState.Unavailable(AppUnavailable.AgeRestricted(null)), state)
  }

  @Test
  fun `An app the catalog does not hold was not found`() = scenario {
    m Given "an app that is not in the catalog of this build"
    val failure = DeviceApiException.NotInVariant(reason = "App 'x' is not in the catalog.")

    m When "the app view is told"
    val state = failure.toAppUiState()

    m Then "it shows the app as not found"
    assertEquals(AppUiState.Unavailable(AppUnavailable.NotFound), state)
  }

  @Test
  fun `A connection that failed can be tried again`() = scenario {
    m Given "a read that never reached the service"

    m When "the app view is told"
    val offline = IOException("offline").toAppUiState()
    val noHost = UnknownHostException("api").toAppUiState()

    m Then "it shows there is no connection"
    assertEquals(AppUiState.NoConnection, offline)
    assertEquals(AppUiState.NoConnection, noHost)
  }

  @ParameterizedTest(name = "{0}")
  @ValueSource(ints = [502, 500, 422, 0])
  fun `A service that fails for its own reasons is an error`(status: Int) = scenario {
    m Given "a failure of the service that says nothing about the app"
    val failure = if (status == 502) {
      DeviceApiException.Upstream(reason = "Bad gateway")
    } else {
      DeviceApiException.Generic(statusCode = status, message = "failed")
    }

    m When "the app view is told"
    val state = failure.toAppUiState()

    m Then "it shows the error anything else shows"
    assertEquals(AppUiState.Error, state)
  }

  @Test
  fun `Anything else is an error`() = scenario {
    m Given "a failure nobody planned for"

    m When "the app view is told"
    val state = IllegalStateException("AAB required splits not found").toAppUiState()

    m Then "it shows the error it always showed"
    assertEquals(AppUiState.Error, state)
  }
}
