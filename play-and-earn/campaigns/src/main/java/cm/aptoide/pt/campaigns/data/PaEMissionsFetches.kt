package cm.aptoide.pt.campaigns.data

import cm.aptoide.pt.campaigns.domain.PaEMissions
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import javax.inject.Inject
import javax.inject.Singleton

/** A game's missions, as the backend just sent them (AND-1023). */
data class PaEMissionsFetch(val packageName: String, val missions: PaEMissions)

/**
 * Every missions answer the backend sent, whoever asked for it (AND-1023): the mission funnel's
 * analytics read the progress the user made since the last one. Never the cache. Fire and
 * forget: with no one listening, or one too slow, the oldest answers go first.
 */
@Singleton
class PaEMissionsFetches @Inject constructor() {

  private val _fetches = MutableSharedFlow<PaEMissionsFetch>(
    extraBufferCapacity = 16,
    onBufferOverflow = BufferOverflow.DROP_OLDEST,
  )
  val fetches: SharedFlow<PaEMissionsFetch> = _fetches.asSharedFlow()

  fun fetched(packageName: String, missions: PaEMissions) {
    _fetches.tryEmit(PaEMissionsFetch(packageName, missions))
  }
}
