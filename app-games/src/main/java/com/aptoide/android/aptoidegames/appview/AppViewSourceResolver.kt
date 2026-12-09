package com.aptoide.android.aptoidegames.appview

import androidx.compose.runtime.Composable
import androidx.compose.runtime.produceState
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

  /** The source to open, when it does not depend on where the app view reads from. */
  fun settled(source: String, packageName: String?): String? =
    source.takeUnless {
      opensByPackage && !packageName.isNullOrBlank() && source.startsWith(V7_ID)
    }

  /** The source to open: [source], or [packageName] in its place. May wait for the config. */
  suspend fun resolve(source: String, packageName: String?): String =
    settled(source, packageName)
      ?: if (surfaces.readsV1(Surface.APP_VIEW)) "$PACKAGE_NAME$packageName" else source

  private companion object {
    const val V7_ID = "app_id="
    const val PACKAGE_NAME = "package_name="
  }
}

@HiltViewModel
internal class AppViewSourceInjectionsProvider @Inject constructor(
  val resolver: AppViewSourceResolver,
) : ViewModel()

/**
 * The source to open the app view with, null while the config that decides it is awaited:
 * only on a first launch, and only for an app named by id whose package is known.
 */
@Composable
internal fun rememberAppViewSource(source: String, packageName: String?): String? {
  val resolver = hiltViewModel<AppViewSourceInjectionsProvider>().resolver
  return produceState(
    initialValue = resolver.settled(source, packageName),
    source,
    packageName,
  ) {
    value = resolver.resolve(source, packageName)
  }.value
}
