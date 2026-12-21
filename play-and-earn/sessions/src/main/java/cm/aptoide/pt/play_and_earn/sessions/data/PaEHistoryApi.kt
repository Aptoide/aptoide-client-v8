package cm.aptoide.pt.play_and_earn.sessions.data

import cm.aptoide.pt.play_and_earn.sessions.data.model.HistoryJson
import retrofit2.http.GET

internal interface PaEHistoryApi {

  /** The latest 50 rewards and redeems of the signed-in wallet (AND-1012, backend B2). */
  @GET("/api/v1/account/history")
  suspend fun getHistory(): HistoryJson
}
