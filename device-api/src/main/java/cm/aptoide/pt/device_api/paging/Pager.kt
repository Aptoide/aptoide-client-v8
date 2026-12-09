package cm.aptoide.pt.device_api.paging

import cm.aptoide.pt.device_api.error.DeviceApiException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Reads a cursor-paginated list of the device API one page at a time. [load] reads the page a
 * cursor points to, the first one for null.
 *
 * A cursor is only good for a while. When the service refuses one, the list is read again
 * from its first page, once, and the step says so: see [PagerStep.restarted]. Every other
 * failure reaches the caller and leaves the pager where it was, so calling [next] again
 * retries the same page.
 *
 * One pager reads one list once. To refresh, make a new one.
 */
class Pager<T>(private val load: suspend (cursor: String?) -> Page<T>) {

  private val mutex = Mutex()
  private var started = false
  private var cursor: String? = null

  /** The next page, or null once the last one has been read. Calls are served one at a time. */
  suspend fun next(): PagerStep<T>? = mutex.withLock {
    if (started && cursor == null) return null
    val asked = cursor
    var restarted = false
    val page = try {
      load(asked)
    } catch (e: DeviceApiException) {
      // With no cursor there is nothing to start over from: the request itself was refused
      if (asked == null || e.statusCode != REFUSED) throw e
      restarted = true
      load(null)
    }
    started = true
    cursor = page.nextCursor
    PagerStep(items = page.items, restarted = restarted, hasMore = page.hasMore)
  }

  private companion object {
    /** What the service answers to a cursor it did not issue or no longer honours. */
    const val REFUSED = 422
  }
}

/** What one call to [Pager.next] read. */
data class PagerStep<T>(
  val items: List<T>,
  /**
   * True when [items] are the first page again because the cursor was refused: they replace
   * everything read before, instead of adding to it.
   */
  val restarted: Boolean,
  /** Whether there is a page after this one. */
  val hasMore: Boolean,
)
