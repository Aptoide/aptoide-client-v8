package cm.aptoide.pt.play_and_earn.sessions.data

import cm.aptoide.pt.play_and_earn.sessions.data.model.RiskSignalsAnswerJson
import cm.aptoide.pt.play_and_earn.sessions.data.model.RiskSignalsRequestJson
import retrofit2.http.Body
import retrofit2.http.POST

internal interface RiskSignalsApi {

  @POST("/api/v1/risk/signals")
  suspend fun send(@Body request: RiskSignalsRequestJson): RiskSignalsAnswerJson
}
