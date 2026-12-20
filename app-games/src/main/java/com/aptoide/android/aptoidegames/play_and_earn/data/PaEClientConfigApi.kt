package com.aptoide.android.aptoidegames.play_and_earn.data

import androidx.annotation.Keep
import com.google.gson.annotations.SerializedName
import retrofit2.http.GET
import java.math.BigDecimal

interface PaEClientConfigApi {

  @GET("/api/client/config")
  suspend fun getClientConfig(): ClientConfigResponse
}

@Keep
data class ClientConfigResponse(
  @SerializedName("heartbeat_interval_seconds") val heartbeatIntervalSeconds: Int,
  @SerializedName("redeem_units_amount") val redeemUnitsAmount: Int? = null,
  // AND-1011 (B5): what one redeem is worth, in dollars; absent on older backends.
  @SerializedName("redeem_reward_usd") val redeemRewardUsd: BigDecimal? = null,
)
