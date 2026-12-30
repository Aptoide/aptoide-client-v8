package com.aptoide.android.aptoidegames.ads.competitive.data

import androidx.annotation.Keep
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.google.gson.Gson
import com.google.gson.annotations.SerializedName
import kotlinx.coroutines.flow.first

/** What is counted for one rule on one day (UTC, as `2026-12-30`), as the contract names it. */
internal data class CompetitiveCounter(
  val ruleId: String,
  val surface: String,
  val type: String,
  val day: String,
)

internal data class CompetitiveCount(val counter: CompetitiveCounter, val count: Int)

/** Counters on their way to the server: sent again as they are until they arrive. */
internal data class CompetitiveBatch(val id: String, val counts: List<CompetitiveCount>)

/**
 * All the feature keeps on the phone.
 *
 * @property document the last good live-ops document, as it came.
 * @property fetchedAt when the server last said it was current.
 * @property triedAt when the server was last asked, whatever it answered.
 * @property impressions when each promoted game was shown, by its package.
 */
internal data class CompetitiveAdsState(
  val document: String? = null,
  val etag: String? = null,
  val fetchedAt: Long = 0,
  val triedAt: Long = 0,
  val impressions: Map<String, List<Long>> = emptyMap(),
  val counters: Map<CompetitiveCounter, Int> = emptyMap(),
  val batch: CompetitiveBatch? = null,
)

internal interface CompetitiveAdsStore {
  suspend fun read(): CompetitiveAdsState

  /** Changes what is kept in one step, so that two counters at once are both counted. */
  suspend fun update(change: (CompetitiveAdsState) -> CompetitiveAdsState)
}

/** One value of a DataStore of its own, written whole. */
internal class StoredCompetitiveAds(
  private val dataStore: DataStore<Preferences>,
) : CompetitiveAdsStore {

  private val gson = Gson()

  override suspend fun read(): CompetitiveAdsState = dataStore.data.first()[KEY].toState()

  override suspend fun update(change: (CompetitiveAdsState) -> CompetitiveAdsState) {
    dataStore.edit { it[KEY] = gson.toJson(change(it[KEY].toState()).toKept()) }
  }

  // Unreadable is empty: the document comes again, and a log or a few counters may be lost
  private fun String?.toState(): CompetitiveAdsState = runCatching {
    gson.fromJson(this, KeptState::class.java)?.toState()
  }.getOrNull() ?: CompetitiveAdsState()

  private fun CompetitiveAdsState.toKept() = KeptState(
    document = document,
    etag = etag,
    fetchedAt = fetchedAt,
    triedAt = triedAt,
    impressions = impressions,
    counters = counters.map { (counter, count) -> CompetitiveCount(counter, count).toKept() },
    batchId = batch?.id,
    batch = batch?.counts?.map { it.toKept() },
  )

  private fun KeptState.toState() = CompetitiveAdsState(
    document = document,
    etag = etag,
    fetchedAt = fetchedAt,
    triedAt = triedAt,
    impressions = impressions.orEmpty(),
    counters = counters.orEmpty().map { it.toCount() }.associate { it.counter to it.count },
    batch = batchId?.let { id -> CompetitiveBatch(id, batch.orEmpty().map { it.toCount() }) },
  )

  private fun CompetitiveCount.toKept() =
    KeptCount(counter.ruleId, counter.surface, counter.type, counter.day, count)

  private fun KeptCount.toCount() =
    CompetitiveCount(CompetitiveCounter(ruleId, surface, type, day), count)

  private companion object {
    val KEY = stringPreferencesKey("competitiveAds")
  }
}

@Keep
private data class KeptState(
  @SerializedName("document") val document: String?,
  @SerializedName("etag") val etag: String?,
  @SerializedName("fetchedAt") val fetchedAt: Long,
  @SerializedName("triedAt") val triedAt: Long,
  @SerializedName("impressions") val impressions: Map<String, List<Long>>?,
  @SerializedName("counters") val counters: List<KeptCount>?,
  @SerializedName("batchId") val batchId: String?,
  @SerializedName("batch") val batch: List<KeptCount>?,
)

@Keep
private data class KeptCount(
  @SerializedName("ruleId") val ruleId: String,
  @SerializedName("surface") val surface: String,
  @SerializedName("type") val type: String,
  @SerializedName("day") val day: String,
  @SerializedName("count") val count: Int,
)
