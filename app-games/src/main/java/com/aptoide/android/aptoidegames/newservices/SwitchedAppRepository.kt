package com.aptoide.android.aptoidegames.newservices

import cm.aptoide.pt.aptoide_network.di.V7Backend
import cm.aptoide.pt.feature_apps.data.App
import cm.aptoide.pt.feature_apps.data.AppRepository
import cm.aptoide.pt.feature_apps.data.deviceapi.DeviceApiAppsDataSource
import cm.aptoide.pt.feature_apps.data.deviceapi.DeviceApiUnamesDataSource
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The details of an app, read from the new services or from v7 as [SurfaceBackend] says for
 * the app view, asked on every read.
 *
 * On the new services an app is known by its package, or by the name the site links to it
 * with, and by nothing else: a source naming a v7 id is v7's to answer, whatever the switch
 * says. The store a source names means nothing to them either, the catalog of the build
 * decides what they hold.
 *
 * Nothing the new services answer is looked for in v7 afterwards. An app they refuse, do not
 * hold or cannot serve fails as they said, so that what the user sees is one catalog's word.
 */
@Singleton
internal class SwitchedAppRepository @Inject constructor(
  @V7Backend private val v7: AppRepository,
  private val apps: DeviceApiAppsDataSource,
  private val unames: DeviceApiUnamesDataSource,
  private val surfaces: SurfaceBackend,
) : AppRepository {

  override suspend fun getApp(packageName: String): App =
    if (surfaces.readsV1(Surface.APP_VIEW)) {
      apps.detail(packageName)
    } else {
      v7.getApp(packageName)
    }

  override suspend fun getAppMeta(source: String): App {
    if (!surfaces.readsV1(Surface.APP_VIEW)) return v7.getAppMeta(source)
    val names = source.split(SEPARATOR)
    val packageName = names.valueOf(PACKAGE_NAME)
      ?: names.valueOf(PACKAGE_UNAME)?.let { unames.packageOf(it) }
      ?: return v7.getAppMeta(source)
    return apps.detail(packageName)
  }

  private fun List<String>.valueOf(key: String): String? =
    firstOrNull { it.startsWith("$key=") }
      ?.substringAfter('=')
      ?.takeIf { it.isNotBlank() }

  private companion object {
    const val SEPARATOR = '/'
    const val PACKAGE_NAME = "package_name"
    const val PACKAGE_UNAME = "package_uname"
  }
}
