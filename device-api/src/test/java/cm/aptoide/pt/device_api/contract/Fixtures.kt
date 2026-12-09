package cm.aptoide.pt.device_api.contract

import com.google.gson.Gson

/**
 * Responses recorded from `api.dev.aptoide.com/android/v1` on 2026-12-09, under
 * `src/test/resources/device`. They are what the service really sends, so they are replaced
 * by a new recording and never edited.
 */
internal object Fixtures {
  fun read(name: String): String =
    checkNotNull(Fixtures::class.java.getResource("/device/$name.json")) {
      "No recorded response named $name"
    }.readText()
}

internal inline fun <reified T> Gson.recorded(name: String): T =
  fromJson(Fixtures.read(name), T::class.java)

internal inline fun <reified T> Gson.read(json: String): T = fromJson(json, T::class.java)
