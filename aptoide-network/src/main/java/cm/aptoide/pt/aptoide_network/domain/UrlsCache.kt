package cm.aptoide.pt.aptoide_network.domain

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class UrlsCache @Inject constructor(
  private val initializer: UrlsCacheInitializer,
) {
  private val invalidated = mutableSetOf<String>()
  private val cached = mutableMapOf<String, String>()

  // Urls another source than the initializer's gave. They are kept apart, so that holding
  // them does not pass for the cache having read the initializer's. They are added at every
  // read of a home, while [invalidate] may be going through them on another thread
  private val added = ConcurrentHashMap<String, String>()
  private val mutex = Mutex()

  fun isInvalid(id: String): Boolean = invalidated.remove(id)

  suspend fun putAll(map: Map<String, String>) = mutex.withLock { cached.putAll(map) }

  /**
   * Keeps urls that are not the [initializer]'s to give. Unlike [putAll], it leaves a cache
   * that holds none of the initializer's to read them the first time one is asked for, so
   * whoever looks for those later still finds them.
   */
  suspend fun add(map: Map<String, String>) = mutex.withLock { added.putAll(map) }

  suspend fun get(id: String): String? = mutex.withLock {
    added[id] ?: run {
      if (cached.isEmpty()) {
        cached.putAll(initializer.initialise())
      }
      cached[id]
    }
  }

  fun invalidate(): Boolean = invalidated.addAll(cached.keys + added.keys)
}

interface UrlsCacheInitializer {
  suspend fun initialise(): Map<String, String>
}
