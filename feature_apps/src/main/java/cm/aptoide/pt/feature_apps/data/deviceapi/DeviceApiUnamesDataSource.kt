package cm.aptoide.pt.feature_apps.data.deviceapi

import cm.aptoide.pt.device_api.error.DeviceApiException
import cm.aptoide.pt.device_api.error.deviceApiCall
import cm.aptoide.pt.device_api.generated.api.UnamesApi
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

/**
 * Resolves the name an app goes by in a link of the site (`<uname>.<lang>.aptoide.com`) to
 * its package. A name is the same in every catalog and every language, so nothing else is
 * asked: whether this build's catalog holds the app is answered when its details are read.
 * Failures of the service reach the caller as a
 * [cm.aptoide.pt.device_api.error.DeviceApiException], connectivity ones as they are.
 */
class DeviceApiUnamesDataSource(
  private val api: UnamesApi,
  private val dispatcher: CoroutineDispatcher,
) {

  /**
   * The package [uname] stands for. A
   * [cm.aptoide.pt.device_api.error.DeviceApiException.NotInVariant] when no app has it.
   */
  suspend fun packageOf(uname: String): String = withContext(dispatcher) {
    deviceApiCall { api.getUname(uname = uname) }
      .packageName
      ?.takeIf { it.isNotBlank() }
      ?: throw DeviceApiException.Generic(
        DeviceApiException.NO_STATUS,
        "The name $uname stands for no package",
      )
  }
}
