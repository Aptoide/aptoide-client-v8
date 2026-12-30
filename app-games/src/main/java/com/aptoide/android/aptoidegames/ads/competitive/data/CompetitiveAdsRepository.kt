package com.aptoide.android.aptoidegames.ads.competitive.data

import com.aptoide.android.aptoidegames.ads.competitive.CompetitiveAdAnalytics
import com.aptoide.android.aptoidegames.ads.competitive.CompetitiveAdCapPolicy
import com.aptoide.android.aptoidegames.ads.competitive.CompetitiveRule
import com.aptoide.android.aptoidegames.ads.competitive.CompetitiveRuleset
import com.aptoide.android.aptoidegames.ads.competitive.CompetitiveSurface
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import retrofit2.Response

/** What is counted for the live-ops console, by the name the contract gives it. */
internal enum class CompetitiveEventType(val key: String) {
  IMPRESSION("impression"),
  CLICK("click"),
  INSTALL_STARTED("install_started"),
  INSTALL_COMPLETED("install_completed"),
}

/**
 * The rules of the live-ops server, kept on the phone, and the counters it is sent back.
 *
 * A screen reads what is kept and never waits for the server. The document is asked for again
 * when it is older than it says it may be, and the last good one stands in for a server that
 * fails, for [MAX_AGE].
 *
 * @param api null in a build without the feature: nothing is then asked, kept or counted.
 */
internal class CompetitiveAdsRepository(
  private val api: CompetitiveAdsApi?,
  private val store: CompetitiveAdsStore,
  private val analytics: CompetitiveAdAnalytics,
  private val storeName: String,
  private val storeBuild: Int,
  private val clock: () -> Long,
  private val newBatchId: () -> String,
) {

  // One conversation with the server at a time, or the same batch would go twice
  private val talking = Mutex()

  val isAvailable: Boolean get() = api != null

  /** The rules to decide with, or null when there is no document or it is too old. */
  suspend fun ruleset(): CompetitiveRuleset? {
    if (api == null) return null
    val state = store.read()
    if (clock() - state.fetchedAt > MAX_AGE) return null
    return state.ruleset()
  }

  /** When each promoted game was shown on this phone, by its package. */
  suspend fun impressions(): Map<String, List<Long>> = store.read().impressions

  /** Asks for the document if it is time to, and then sends what is counted. */
  suspend fun refresh() {
    val api = api ?: return
    talking.withLock {
      val state = store.read()
      if (!state.isDue(clock())) return
      store.update { it.copy(triedAt = clock()) }
      if (fetch(api, state.etag)) send(api)
    }
  }

  /** Counts one [type] of [rule] on [surface], today. */
  suspend fun count(
    rule: CompetitiveRule,
    surface: CompetitiveSurface,
    type: CompetitiveEventType,
  ) {
    val api = api ?: return
    val now = clock()
    val counter = CompetitiveCounter(rule.id, surface.key, type.key, now.utcDay().toString())
    store.update { state ->
      val shown = state.impressions
        .mapValues { (_, log) -> CompetitiveAdCapPolicy.prune(log, now) }
        .filterValues { it.isNotEmpty() }
      state.copy(
        impressions = if (type == CompetitiveEventType.IMPRESSION) {
          shown + (rule.promotedPackage to shown[rule.promotedPackage].orEmpty() + now)
        } else {
          shown
        },
        counters = state.counters + (counter to (state.counters[counter] ?: 0) + 1),
      )
    }
    // A batch still waiting means the server is failing: the next refresh tries again
    val state = store.read()
    if (state.batch == null && state.counters.values.sum() >= SEND_AT) {
      talking.withLock { send(api) }
    }
  }

  /** Whether the server answered with a document, or that the one here is current. */
  private suspend fun fetch(api: CompetitiveAdsApi, etag: String?): Boolean {
    val response = attempt { api.ruleset(storeName, etag) }
    val body = attempt { response?.body()?.string() }
    val document = body?.let(::readCompetitiveDocument)
    return when {
      response?.code() == 304 -> {
        store.update { it.copy(fetchedAt = clock()) }
        report("not_modified")
        true
      }

      document is CompetitiveDocument.Read -> {
        store.update {
          it.copy(document = body, etag = response?.etag(), fetchedAt = clock())
        }
        report("updated")
        true
      }

      else -> {
        val later = document == CompetitiveDocument.LaterSchema
        report(if (later) "ignored_schema" else "error")
        false
      }
    }
  }

  private suspend fun report(result: String) {
    val ruleset = store.read().ruleset()
    analytics.sendRuleset(result, rules = ruleset?.rules?.size ?: 0, version = ruleset?.version)
  }

  /** Sends the batch that is waiting, then the counters since, until one does not arrive. */
  private suspend fun send(api: CompetitiveAdsApi) {
    while (true) {
      val batch = nextBatch() ?: return
      val body = CompetitiveEventsBody(
        batchId = batch.id,
        store = storeName,
        storeBuild = storeBuild,
        events = batch.counts.map { (counter, count) ->
          CompetitiveEventLine(counter.ruleId, counter.surface, counter.type, counter.day, count)
        },
      )
      val answer = attempt { api.events(batch.id, body) } ?: return
      // A batch the server calls wrong is as wrong the next time, and would hold all others
      if (!answer.isSuccessful && answer.code() !in REFUSED) return
      store.update { it.copy(batch = null) }
    }
  }

  /**
   * The batch to send, kept before it goes: if the answer is lost it is sent again under the
   * same id, and the server does not count it twice. It takes [MAX_COUNT] of a counter in a
   * batch, however many lines say it: the rest is of the next one.
   */
  private suspend fun nextBatch(): CompetitiveBatch? {
    val id = newBatchId()
    store.update { state ->
      if (state.batch?.counts?.any { it.counter.isRecent() } == true) return@update state
      val recent = state.counters.filterKeys { it.isRecent() }
      val lines = recent.entries.take(MAX_LINES)
        .map { (counter, count) -> CompetitiveCount(counter, minOf(count, MAX_COUNT)) }
      val taken = lines.associate { it.counter to it.count }
      state.copy(
        batch = lines.takeIf { it.isNotEmpty() }?.let { CompetitiveBatch(id, it) },
        counters = recent.mapValues { (counter, count) -> count - (taken[counter] ?: 0) }
          .filterValues { it > 0 },
      )
    }
    return store.read().batch
  }

  // A day to come is of a clock that was ahead: one is let pass, for a clock just put right
  private fun CompetitiveCounter.isRecent(): Boolean {
    val today = clock().utcDay()
    return LocalDate.parse(day) in today.minusDays(COUNTERS_KEPT_DAYS)..today.plusDays(1)
  }

  private fun CompetitiveAdsState.isDue(now: Long): Boolean {
    // A clock set back would otherwise hold the next question until it caught up
    val sinceTried = now - triedAt
    if (sinceTried in 0 until MIN_INTERVAL) return false
    val ttl = ruleset()?.ttlSeconds?.coerceIn(MIN_TTL_SECONDS, MAX_TTL_SECONDS) ?: return true
    return now - fetchedAt !in 0 until TimeUnit.SECONDS.toMillis(ttl)
  }

  private fun CompetitiveAdsState.ruleset(): CompetitiveRuleset? =
    (document?.let(::readCompetitiveDocument) as? CompetitiveDocument.Read)?.ruleset

  private fun Long.utcDay(): LocalDate =
    Instant.ofEpochMilli(this).atZone(ZoneOffset.UTC).toLocalDate()

  // One that is not plain ASCII can be read but not sent, and every request with it would fail
  private fun Response<*>.etag(): String? =
    headers()["ETag"]?.takeIf { etag -> etag.all { it in ' '..'~' } }

  private suspend fun <T> attempt(call: suspend () -> T): T? = try {
    call()
  } catch (e: CancellationException) {
    throw e
  } catch (_: Exception) {
    null
  }

  private companion object {
    val MIN_INTERVAL = TimeUnit.MINUTES.toMillis(15)
    val MAX_AGE = TimeUnit.DAYS.toMillis(7)
    const val MIN_TTL_SECONDS = 900L
    const val MAX_TTL_SECONDS = 86_400L
    const val SEND_AT = 20
    const val MAX_LINES = 100
    const val MAX_COUNT = 50
    const val COUNTERS_KEPT_DAYS = 7L

    // Invalid, and too large
    val REFUSED = setOf(400, 413)
  }
}
