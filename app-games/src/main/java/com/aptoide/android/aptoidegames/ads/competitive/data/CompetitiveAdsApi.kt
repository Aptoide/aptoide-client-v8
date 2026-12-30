package com.aptoide.android.aptoidegames.ads.competitive.data

import androidx.annotation.Keep
import com.google.gson.annotations.SerializedName
import okhttp3.ResponseBody
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.Query

/**
 * The live-ops server's two routes for the store: the rules, which are the same for every
 * phone, and the counters of what they showed. Neither takes anything about the user.
 */
internal interface CompetitiveAdsApi {

  @GET("v1/store/placements/competitive")
  suspend fun ruleset(
    @Query("store") store: String,
    @Header("If-None-Match") etag: String?,
  ): Response<ResponseBody>

  @POST("v1/store/placements/competitive/events")
  suspend fun events(
    @Header("Idempotency-Key") batchId: String,
    @Body events: CompetitiveEventsBody,
  ): Response<ResponseBody>
}

@Keep
internal data class CompetitiveEventsBody(
  @SerializedName("batch_id") val batchId: String,
  @SerializedName("store") val store: String,
  @SerializedName("store_build") val storeBuild: Int,
  @SerializedName("events") val events: List<CompetitiveEventLine>,
)

@Keep
internal data class CompetitiveEventLine(
  @SerializedName("rule_id") val ruleId: String,
  @SerializedName("surface") val surface: String,
  @SerializedName("type") val type: String,
  @SerializedName("day") val day: String,
  @SerializedName("count") val count: Int,
)
