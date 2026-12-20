package cm.aptoide.pt.device_api.contract

import com.google.gson.Gson

/**
 * Responses recorded from `api.dev.aptoide.com/android/v1` on 2026-12-09, under
 * `src/test/resources/device`. They are what the service really sends, so they are replaced
 * by a new recording and never edited.
 */
internal object Fixtures {
  fun read(name: String): String = recorded("device", name)

  /**
   * The same for the editorial service, recorded from `api.dev.aptoide.com/editorials` on
   * 2026-12-13 under `src/test/resources/editorial`.
   */
  fun editorial(name: String): String = recorded("editorial", name)

  /**
   * The answers of the auth service, under `src/test/resources/auth`. `problem_401` was
   * recorded from `auth.dev.aptoide.com` on 2026-12-14. The others are written from the
   * contract and the code of the service, with made-up values: a real answer holds tokens,
   * and none is kept here.
   */
  fun auth(name: String): String = recorded("auth", name)

  private fun recorded(folder: String, name: String): String =
    checkNotNull(Fixtures::class.java.getResource("/$folder/$name.json")) {
      "No recorded response named $name under $folder"
    }.readText()
}

internal inline fun <reified T> Gson.recorded(name: String): T =
  fromJson(Fixtures.read(name), T::class.java)

internal inline fun <reified T> Gson.read(json: String): T = fromJson(json, T::class.java)
