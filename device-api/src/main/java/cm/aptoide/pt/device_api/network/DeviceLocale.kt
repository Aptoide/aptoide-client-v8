package cm.aptoide.pt.device_api.network

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.Locale
import javax.inject.Inject

/**
 * This locale as the `locale` parameter of the device API takes it: the language and, when
 * there is one, the country (`pt-BR`, `ja`). Null without a language, so that the parameter is
 * left out and the service answers in its default one.
 *
 * The service matches the language on its current code, so the old ones Android still reports
 * (`in`, `iw`, `ji`) are sent as the current ones. Script and variant are left out: the tag is
 * part of the address answers are cached under, and the service does not tell them apart.
 */
fun Locale.toDeviceApiLocale(): String? {
  val language = toLanguageTag().substringBefore('-').takeIf { it != UNDETERMINED }
    ?: return null
  return if (country.isBlank()) language else "$language-$country"
}

private const val UNDETERMINED = "und"

/**
 * The language the device API is asked to answer in: the one the app is shown in, which is
 * also what the `Accept-Language` header is built from. The service does not read that header.
 */
class DeviceLocaleProvider @Inject constructor(
  @ApplicationContext private val context: Context,
) {
  fun get(): String? = context.resources.configuration.locales[0].toDeviceApiLocale()
}
