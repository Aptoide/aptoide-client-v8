package cm.aptoide.pt.play_and_earn.sessions.data

import cm.aptoide.pt.play_and_earn.sessions.domain.PaEHistory

/** What the History screen gets from the backend (AND-1012). */
sealed interface PaEHistoryAnswer {
  data class Loaded(val history: PaEHistory) : PaEHistoryAnswer

  /**
   * The route is not there or not let through: a 404 (backend rolled back), a 5xx, or a 403 from
   * the edge before the route is registered in Cloudflare API Shield.
   */
  data object NotAvailable : PaEHistoryAnswer

  /** Anything else: no connection, an expired sign-in, a body that could not be read. */
  data object Failed : PaEHistoryAnswer
}

/**
 * The signed-in wallet's history of rewards and redeems (AND-1012). Asked each time: nothing is
 * kept, so another account's rows can never be served from here.
 */
interface PaEHistoryRepository {

  /** Never throws, except to pass a cancellation on. */
  suspend fun getHistory(): PaEHistoryAnswer
}
