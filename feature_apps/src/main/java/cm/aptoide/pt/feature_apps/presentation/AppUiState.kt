package cm.aptoide.pt.feature_apps.presentation

import androidx.compose.ui.tooling.preview.PreviewParameterProvider
import cm.aptoide.pt.device_api.error.DeviceApiException
import cm.aptoide.pt.feature_apps.data.App
import cm.aptoide.pt.feature_apps.data.randomApp
import java.io.IOException

sealed class AppUiState {
  data class Idle(val app: App) : AppUiState()
  object Loading : AppUiState()
  object NoConnection : AppUiState()
  object Error : AppUiState()

  /** The app is not to be had, and the service said why. Trying again changes nothing. */
  data class Unavailable(val reason: AppUnavailable) : AppUiState()
}

/** Why an app is not to be had, as the new services tell it. */
sealed interface AppUnavailable {
  /** Removed by the service. [reason] is public, meant to be shown, and may be missing. */
  data class Removed(val reason: String?) : AppUnavailable

  /** Not served in the country of the request. */
  data object Country : AppUnavailable

  /** For those of [age] and over; null when the service does not say from what age. */
  data class AgeRestricted(val age: Int?) : AppUnavailable

  /** Not in the catalog of this build, or not an app at all. */
  data object NotFound : AppUnavailable
}

/**
 * What the app view shows for a read that failed. What the new services say about the app
 * is repeated; a connection that failed can be tried again; anything else is an error.
 */
fun Throwable.toAppUiState(): AppUiState = when (this) {
  is DeviceApiException.Removed -> AppUiState.Unavailable(AppUnavailable.Removed(reason))
  is DeviceApiException.CountryUnavailable -> AppUiState.Unavailable(AppUnavailable.Country)
  is DeviceApiException.AgeRestricted ->
    AppUiState.Unavailable(AppUnavailable.AgeRestricted(ageRating))

  is DeviceApiException.NotInVariant -> AppUiState.Unavailable(AppUnavailable.NotFound)
  is IOException -> AppUiState.NoConnection
  else -> AppUiState.Error
}

class AppUiStateProvider : PreviewParameterProvider<AppUiState> {
  override val values: Sequence<AppUiState> = sequenceOf(
    AppUiState.Idle(randomApp),
    AppUiState.Loading,
    AppUiState.NoConnection,
    AppUiState.Error,
    AppUiState.Unavailable(AppUnavailable.NotFound),
  )
}
