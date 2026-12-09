package com.aptoide.android.aptoidegames.appview

import androidx.compose.runtime.Composable
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import com.aptoide.android.aptoidegames.newservices.Surface
import com.aptoide.android.aptoidegames.newservices.SurfaceBackend
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

/**
 * What an app is opened by. A card of a v7 list names its app by v7 id, which the new
 * services do not know, and by package, which they do. While the app view reads the new
 * services, a build that [opensByPackage] opens such an app by its package; anything else is
 * opened as it came, and so is everything while the app view reads v7, where an id names one
 * app of one store and a package alone does not.
 */
internal class AppViewSourceResolver(
  private val surfaces: SurfaceBackend,
  private val opensByPackage: Boolean,
) {

  @Inject
  constructor(surfaces: SurfaceBackend) : this(surfaces, APPVIEW_OPENS_BY_PACKAGE)

  /**
   * The source to open, when it can be told without waiting: always, but for an app named by
   * id whose package is known, before the app view's switch was first read.
   */
  fun settled(source: String, packageName: String?): String? {
    if (!mayOpenByPackage(source, packageName)) return source
    return surfaces.decided(Surface.APP_VIEW)?.let { source.orByPackage(packageName, it) }
  }

  /** The source to open: [source], or [packageName] in its place. May wait for the config. */
  suspend fun resolve(source: String, packageName: String?): String {
    if (!mayOpenByPackage(source, packageName)) return source
    return source.orByPackage(packageName, surfaces.readsV1(Surface.APP_VIEW))
  }

  // The package ends up in the path of a request, so only what a package can be called counts
  private fun mayOpenByPackage(source: String, packageName: String?) =
    opensByPackage && source.startsWith(V7_ID) && packageName?.matches(A_PACKAGE) == true

  private fun String.orByPackage(packageName: String?, readsV1: Boolean) =
    if (readsV1) "$PACKAGE_NAME$packageName" else this

  private companion object {
    const val V7_ID = "app_id="
    const val PACKAGE_NAME = "package_name="
    val A_PACKAGE = Regex("[A-Za-z0-9_.]+")
  }
}

@HiltViewModel
internal class AppViewSourceInjectionsProvider @Inject constructor(
  val resolver: AppViewSourceResolver,
) : ViewModel()

/**
 * The source to open the app view with, null while the config that decides it is awaited:
 * only until the app view's switch was first read, and only for an app named by id whose
 * package is known.
 */
@Composable
internal fun rememberAppViewSource(source: String, packageName: String?): String? {
  val resolver = hiltViewModel<AppViewSourceInjectionsProvider>().resolver
  val settled = remember(source, packageName) { resolver.settled(source, packageName) }
  if (settled != null) return settled
  return produceState<String?>(initialValue = null, source, packageName) {
    value = resolver.resolve(source, packageName)
  }.value
}
