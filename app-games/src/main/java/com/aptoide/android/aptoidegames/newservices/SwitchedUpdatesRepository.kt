package com.aptoide.android.aptoidegames.newservices

import cm.aptoide.pt.aptoide_network.di.V7Backend
import cm.aptoide.pt.feature_apps.data.App
import cm.aptoide.pt.feature_updates.data.UpdatesRepository
import cm.aptoide.pt.feature_updates.data.deviceapi.DeviceApiUpdatesRepository
import cm.aptoide.pt.feature_updates.domain.ApkData
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import javax.inject.Inject
import javax.inject.Provider
import javax.inject.Singleton

/**
 * The updates, checked on the new services or on v7 as [SurfaceBackend] says. Each backend
 * keeps the updates it found in a store of its own, and only the one in use is read, written
 * and forgotten from: the list never shows the two together, and a check the new services
 * fail is not asked of v7 instead.
 *
 * The store checks its own package with the others, so its own update follows the same
 * switch.
 *
 * Built when the app starts, on its main thread and for every user: the client of the new
 * services is built only once the updates are read from them.
 */
@Singleton
internal class SwitchedUpdatesRepository @Inject constructor(
  @V7Backend private val v7: UpdatesRepository,
  private val v1: Provider<DeviceApiUpdatesRepository>,
  private val surfaces: SurfaceBackend,
) : UpdatesRepository {

  override suspend fun loadUpdates(apksData: List<ApkData>): List<App> =
    backend().loadUpdates(apksData)

  // Asked for when the app starts, by a caller that cannot wait: the backend is decided
  // when the updates are first read
  override fun getUpdates(): Flow<List<App>> = flow { emitAll(backend().getUpdates()) }

  override suspend fun remove(packageNames: List<String>) = backend().remove(packageNames)

  private suspend fun backend(): UpdatesRepository =
    if (surfaces.readsV1(Surface.UPDATES)) v1.get() else v7
}
