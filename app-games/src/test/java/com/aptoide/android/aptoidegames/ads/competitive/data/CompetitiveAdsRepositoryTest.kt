package com.aptoide.android.aptoidegames.ads.competitive.data

import cm.aptoide.pt.test.gherkin.coScenario
import com.aptoide.android.aptoidegames.ads.competitive.CompetitiveAdAnalytics
import com.aptoide.android.aptoidegames.ads.competitive.CompetitiveHeadline
import com.aptoide.android.aptoidegames.ads.competitive.CompetitiveMatch
import com.aptoide.android.aptoidegames.ads.competitive.CompetitiveRule
import com.aptoide.android.aptoidegames.ads.competitive.CompetitiveSurface
import com.aptoide.android.aptoidegames.ads.competitive.CompetitiveTerm
import com.aptoide.android.aptoidegames.ads.competitive.NOON
import com.aptoide.android.aptoidegames.ads.competitive.di.competitiveAdsApi
import com.aptoide.android.aptoidegames.ads.competitive.rule
import com.aptoide.android.aptoidegames.ads.native_ads.RecordingAnalytics
import com.google.gson.JsonParser
import java.time.Duration
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

// Against a server on this machine rather than a fake of the API: what leaves the phone is half
// of the contract, and of the promise that nothing about the user does.
internal class CompetitiveAdsRepositoryTest {

  private val server = MockWebServer()
  private val analytics = RecordingAnalytics()
  private val store = InMemoryCompetitiveAdsStore()
  private var now = NOON
  private var ids = 0

  private val repository = repository(host = server.url("/").toString())

  private fun repository(host: String) = CompetitiveAdsRepository(
    api = competitiveAdsApi(
      host = host,
      storeClient = "aptoide-games/2.1.0 (711)",
      allowsCleartext = true,
    ),
    store = store,
    analytics = CompetitiveAdAnalytics(analytics.generic(), versionCode = 711),
    storeName = "aptoide-games",
    storeBuild = 711,
    clock = { now },
    newBatchId = { "batch-${++ids}" },
  )

  @AfterEach
  fun stop() = server.shutdown()

  private fun pass(duration: Duration) {
    now += duration.toMillis()
  }

  private fun answer(code: Int, body: String = "", etag: String? = null) = server.enqueue(
    MockResponse().setResponseCode(code).setBody(body)
      .apply { etag?.let { setHeader("ETag", it) } }
  )

  private fun document(rules: String = RULE, ttl: Long = 21_600, schema: Int = 1) =
    """{"schema":$schema,"version":12,"ttl_seconds":$ttl,
      "caps":{"per_day":2,"per_week":5},"rules":[$rules],"later":true}"""

  private fun RecordedRequest.json() = JsonParser.parseString(body.readUtf8()).asJsonObject

  private fun results() = analytics.events.filter { it.first == "comp_ad_ruleset" }
    .map { it.second?.get("result") }

  @Test
  fun `The document of the contract is read as written`() = coScenario {
    m Given "the server with the example of the contract"
    answer(200, document())

    m When "it is fetched"
    repository.refresh()
    val ruleset = repository.ruleset()

    m Then "its rule has every field"
    val expected = CompetitiveRule(
      id = "01JGA7W3K2M9Q4T6V8X0Z2B4D6",
      campaign = "blockamo-vs-block-blast",
      priority = 10,
      promotedPackage = "com.aptoide.studio.blockamo",
      competitorName = "Block Blast",
      packages = listOf("com.block.juggle"),
      terms = listOf(CompetitiveTerm("block blast", CompetitiveMatch.PREFIX)),
      surfaces = setOf(CompetitiveSurface.SEARCH, CompetitiveSurface.APP_VIEW),
      headline = CompetitiveHeadline.SWITCH,
      tagline = mapOf("en" to "Classic", "pt" to "Clássico"),
      share = 100,
      includedGeos = emptySet(),
      excludedGeos = setOf("US"),
      startsAt = NOON,
      endsAt = null,
      minStoreBuild = 0,
    )
    assertEquals(listOf(expected), ruleset?.rules)
    assertEquals(2, ruleset?.caps?.perDay)
    assertEquals(5, ruleset?.caps?.perWeek)
    assertEquals(listOf<Any?>("updated"), results())
  }

  @Test
  fun `Nothing about the user leaves the phone`() = coScenario {
    m Given "a document and a counted click"
    answer(200, document())
    answer(202, """{"accepted":1}""")
    repository.count(rule(), CompetitiveSurface.SEARCH, CompetitiveEventType.CLICK)

    m When "the document is fetched and the counter sent"
    repository.refresh()
    val get = server.takeRequest()
    val post = server.takeRequest()

    m Then "the first says the store and its version, and no more"
    assertEquals("/v1/store/placements/competitive?store=aptoide-games", get.path)
    assertEquals("aptoide-games/2.1.0 (711)", get.getHeader("X-Store-Client"))
    val sent = get.headers.names().map { it.lowercase() }.toSet()
    val plain = setOf("host", "connection", "accept-encoding", "user-agent", "x-store-client")
    assertEquals(plain, sent)
    assertTrue(get.getHeader("User-Agent").orEmpty().startsWith("okhttp/"))

    m And "the second counts, and names neither the search nor the page"
    assertEquals("/v1/store/placements/competitive/events", post.path)
    assertEquals("batch-1", post.getHeader("Idempotency-Key"))
    val body = post.json()
    assertEquals(setOf("batch_id", "store", "store_build", "events"), body.keySet())
    val event = body.getAsJsonArray("events").single().asJsonObject
    assertEquals(setOf("rule_id", "surface", "type", "day", "count"), event.keySet())
    assertEquals("click", event["type"].asString)
    assertEquals("2026-12-30", event["day"].asString)
  }

  @Test
  fun `A document is asked for again when it is old, and never within 15 minutes`() = coScenario {
    m Given "a document that says to ask again in one second"
    answer(200, document(ttl = 1), etag = "\"v12\"")
    answer(304)
    repository.refresh()

    m When "the app comes back after 14 minutes and after 15"
    pass(Duration.ofMinutes(14))
    repository.refresh()
    val early = server.requestCount
    pass(Duration.ofMinutes(1))
    repository.refresh()

    m Then "only the second asks, with the tag of the document it has"
    assertEquals(1, early)
    assertEquals(2, server.requestCount)
    server.takeRequest()
    assertEquals("\"v12\"", server.takeRequest().getHeader("If-None-Match"))
    assertEquals(listOf<Any?>("updated", "not_modified"), results())
  }

  @Test
  fun `A document is used for a day at most, however long it says`() = coScenario {
    m Given "a document good for a year"
    answer(200, document(ttl = 31_536_000))
    answer(304)
    repository.refresh()

    m When "the app comes back an hour later and a day later"
    pass(Duration.ofHours(1))
    repository.refresh()
    val hour = server.requestCount
    pass(Duration.ofHours(23))
    repository.refresh()

    m Then "it is asked for after the day"
    assertEquals(1, hour)
    assertEquals(2, server.requestCount)
  }

  @Test
  fun `A 304 makes the document new again`() = coScenario {
    m Given "a document of six days ago that the server says has not changed"
    answer(200, document())
    answer(304)
    repository.refresh()
    pass(Duration.ofDays(6))
    repository.refresh()

    m When "six more days pass"
    pass(Duration.ofDays(6))

    m Then "it is still used"
    assertEquals(1, repository.ruleset()?.rules?.size)
  }

  @Test
  fun `What cannot be used leaves the last document, for seven days`() = coScenario {
    m Given "a good document, then errors, no JSON, a later schema and a body too large"
    answer(200, document())
    answer(500)
    answer(200, "<html>")
    answer(200, document(schema = 2, rules = ""))
    answer(200, document(rules = "") + " ".repeat(70_000))
    repository.refresh()

    m When "each comes, a day apart"
    repeat(4) {
      pass(Duration.ofDays(1))
      repository.refresh()
      assertEquals(1, repository.ruleset()?.rules?.size)
    }

    m Then "each is reported, and after seven days the document is gone"
    assertEquals(
      listOf<Any?>("updated", "error", "error", "ignored_schema", "error"), results()
    )
    pass(Duration.ofDays(3).plusMinutes(1))
    assertNull(repository.ruleset())
  }

  @Test
  fun `A rule that cannot be read is skipped alone`() = coScenario {
    m Given "a good rule among one with no id, one of a new match, one with no surface it knows"
    val broken = listOf(
      RULE.replace("\"rule_id\"", "\"id\""),
      RULE.replace("\"prefix\"", "\"regex\""),
      RULE.replace("\"search\",\"app_view\"", "\"home\""),
      RULE.replace("\"starts_at\":\"2026-12-30T12:00:00Z\"", "\"starts_at\":\"soon\""),
      "null",
      "7",
    )
    answer(200, document(rules = (broken + RULE).joinToString(",")))

    m When "it is fetched"
    repository.refresh()

    m Then "the good one stays"
    assertEquals(1, repository.ruleset()?.rules?.size)
  }

  @Test
  fun `What the contract does not allow drops the rule`() = coScenario {
    m Given "terms too short and too long, a long tagline, and packages that are none"
    val wrong = listOf(
      RULE.replace("\"block blast\"", "\"bl\""),
      RULE.replace("\"block blast\"", "\"${"b".repeat(41)}\""),
      RULE.replace("\"Classic\"", "\"${"c".repeat(91)}\""),
      RULE.replace("com.aptoide.studio.blockamo", "com.aptoide.studio.blockamo/x"),
      RULE.replace("com.aptoide.studio.blockamo", "getMeta/app_id=7"),
      RULE.replace("com.aptoide.studio.blockamo", "blockamo"),
    )
    answer(200, document(rules = (wrong + RULE).joinToString(",")))

    m When "it is fetched"
    repository.refresh()

    m Then "only the good one stays"
    assertEquals(1, repository.ruleset()?.rules?.size)
  }

  @Test
  fun `The words of the document cannot turn or break the line they are put in`() = coScenario {
    m Given "a name and a tagline with a line break and marks that turn the text around"
    val rule = RULE.replace("\"Block Blast\"", "\"\\u202eBlock\\u2028Blast\\u2066\"")
      .replace("\"Classic\"", "\"Classic\\u061c\\npuzzle\"")
    answer(200, document(rules = rule))

    m When "it is fetched"
    repository.refresh()

    m Then "they are plain words in one line"
    val read = repository.ruleset()?.rules?.single()
    assertEquals("Block Blast", read?.competitorName)
    assertEquals("Classic puzzle", read?.tagline?.get("en"))
  }

  @Test
  fun `A body too large is not read, whatever the answer`() = coScenario {
    m Given "an answer and an error of more than 64 KB, and one of just that"
    val api = checkNotNull(
      competitiveAdsApi(server.url("/").toString(), storeClient = "s", allowsCleartext = true)
    )
    answer(200, " ".repeat(64 * 1024 + 1))
    answer(500, " ".repeat(64 * 1024 + 1))
    answer(200, " ".repeat(64 * 1024))

    m When "each is asked for"
    val answers = List(3) { runCatching { api.ruleset("aptoide", etag = null) } }

    m Then "only the last is an answer"
    assertEquals(listOf(false, false, true), answers.map { it.isSuccess })
  }

  @Test
  fun `The server cannot send the phone to another one`() = coScenario {
    m Given "a server that answers with a redirect"
    server.enqueue(MockResponse().setResponseCode(302).setHeader("Location", server.url("/other")))

    m When "the document is fetched"
    repository.refresh()

    m Then "nobody else is asked"
    assertEquals(1, server.requestCount)
    assertEquals(listOf<Any?>("error"), results())
  }

  @Test
  fun `The ETag is that of the document kept, and one that cannot be sent is not`() = coScenario {
    m Given "a document, a broken one with another ETag, and one whose ETag is not plain text"
    answer(200, document(), etag = "\"one\"")
    answer(200, "<html>", etag = "\"two\"")
    server.enqueue(
      MockResponse().setBody(document()).apply {
        headers = headers.newBuilder().addUnsafeNonAscii("ETag", "\"três\"").build()
      }
    )
    answer(200, document())

    m When "each comes, a day apart"
    repeat(4) {
      repository.refresh()
      pass(Duration.ofDays(1))
    }

    m Then "the second is never sent back, nor the third, which would stop every request"
    val sent = List(server.requestCount) { server.takeRequest().getHeader("If-None-Match") }
    assertEquals(listOf(null, "\"one\"", "\"one\"", null), sent)
  }

  @Test
  fun `A clock set back does not hold the next question`() = coScenario {
    m Given "a document fetched with the clock a year ahead"
    answer(200, document())
    answer(200, document())
    pass(Duration.ofDays(365))
    repository.refresh()

    m When "the clock is put right"
    pass(Duration.ofDays(-365))
    repository.refresh()

    m Then "the document is asked for again"
    assertEquals(2, server.requestCount)
  }

  @Test
  fun `A headline of a later version is kept as unknown`() = coScenario {
    m Given "a rule with a sentence this build does not have"
    answer(200, document(rules = RULE.replace("\"switch\"", "\"beats\"")))

    m When "it is fetched"
    repository.refresh()

    m Then "the rule says so, for the selector to skip"
    assertNull(repository.ruleset()?.rules?.single()?.headline)
  }

  @Test
  fun `Counters are added up by rule, surface, kind and day, and sent once`() = coScenario {
    m Given "three impressions and a click, one of the impressions a day later"
    val rule = rule()
    val search = CompetitiveSurface.SEARCH
    answer(200, document())
    answer(202)
    repeat(2) { repository.count(rule, search, CompetitiveEventType.IMPRESSION) }
    repository.count(rule, search, CompetitiveEventType.CLICK)
    pass(Duration.ofDays(1))
    repository.count(rule, search, CompetitiveEventType.IMPRESSION)

    m When "the document is fetched twice, far apart"
    repository.refresh()
    answer(304)
    pass(Duration.ofDays(1))
    repository.refresh()

    m Then "one batch was sent, with a line for each"
    assertEquals(3, server.requestCount)
    server.takeRequest()
    val lines = server.takeRequest().json().getAsJsonArray("events").map { it.asJsonObject }
    assertEquals(
      setOf("impression 2026-12-30 2", "click 2026-12-30 1", "impression 2026-12-31 1"),
      lines.map { "${it["type"].asString} ${it["day"].asString} ${it["count"].asInt}" }.toSet(),
    )
  }

  @Test
  fun `A batch that did not arrive is sent again as it was, with the same id`() = coScenario {
    m Given "a click whose batch the server fails to take"
    answer(200, document())
    answer(500)
    repository.count(rule(), CompetitiveSurface.SEARCH, CompetitiveEventType.CLICK)
    repository.refresh()

    m When "another click is counted and the document fetched the next day"
    repository.count(rule(), CompetitiveSurface.SEARCH, CompetitiveEventType.CLICK)
    answer(304)
    answer(202)
    answer(202)
    pass(Duration.ofDays(1))
    repository.refresh()

    m Then "the first batch goes as it was, and the new click in one of its own"
    val requests = List(server.requestCount) { server.takeRequest() }.filter { it.method == "POST" }
    val (failed, again, next) = requests
    assertEquals(failed.body.readUtf8(), again.body.readUtf8())
    assertEquals(failed.getHeader("Idempotency-Key"), again.getHeader("Idempotency-Key"))
    assertNotEquals(failed.getHeader("Idempotency-Key"), next.getHeader("Idempotency-Key"))
  }

  @Test
  fun `A batch the server refuses is let go, and does not hold those after it`() = coScenario {
    m Given "a server that calls a batch invalid, too large, or one too many"
    val answers = listOf(400, 413, 429)

    m When "a click is sent to each"
    val kept = answers.map { code ->
      store.update { CompetitiveAdsState() }
      repository.count(rule(), CompetitiveSurface.SEARCH, CompetitiveEventType.CLICK)
      answer(200, document())
      answer(code)
      repository.refresh()
      store.read().batch != null
    }

    m Then "only the one that may be taken later is kept"
    assertEquals(listOf(false, false, true), kept)
  }

  @Test
  fun `What was counted with the clock ahead is dropped`() = coScenario {
    m Given "a click counted a month from now"
    pass(Duration.ofDays(30))
    repository.count(rule(), CompetitiveSurface.SEARCH, CompetitiveEventType.CLICK)
    answer(200, document())

    m When "the clock is put right and the document fetched"
    pass(Duration.ofDays(-30))
    repository.refresh()

    m Then "it is not sent, nor kept for that day to come"
    assertEquals(1, server.requestCount)
    assertEquals(emptyMap<CompetitiveCounter, Int>(), store.read().counters)
  }

  @Test
  fun `Twenty counters are sent without waiting for the document`() = coScenario {
    m Given "a server that takes them"
    answer(202)

    m When "nineteen are counted, and one more"
    repeat(19) {
      repository.count(rule(), CompetitiveSurface.SEARCH, CompetitiveEventType.IMPRESSION)
    }
    val before = server.requestCount
    repository.count(rule(), CompetitiveSurface.SEARCH, CompetitiveEventType.IMPRESSION)

    m Then "the twentieth sends them"
    assertEquals(0, before)
    assertEquals(1, server.requestCount)
  }

  @Test
  fun `A batch says up to fifty of a counter, and none of over seven days`() = coScenario {
    m Given "120 impressions counted while the server fails, and an old click"
    repository.count(rule(), CompetitiveSurface.APP_VIEW, CompetitiveEventType.CLICK)
    pass(Duration.ofDays(8))
    store.update { state ->
      state.copy(
        counters = state.counters + (
          CompetitiveCounter("A", "search", "impression", "2027-01-07") to 120
        )
      )
    }
    answer(200, document())
    repeat(3) { answer(202) }

    m When "they are sent"
    repository.refresh()
    server.takeRequest()
    val batches = List(server.requestCount - 1) {
      server.takeRequest().json().getAsJsonArray("events").map { it.asJsonObject["count"].asInt }
    }

    m Then "there are three batches, of 50, 50 and 20"
    assertEquals(listOf(listOf(50), listOf(50), listOf(20)), batches)
  }

  @Test
  fun `An impression is logged for the cap of its game, and old ones forgotten`() = coScenario {
    m Given "an impression of nine days ago"
    repository.count(rule(), CompetitiveSurface.SEARCH, CompetitiveEventType.IMPRESSION)
    pass(Duration.ofDays(9))

    m When "the game is shown again, and clicked"
    repository.count(rule(), CompetitiveSurface.SEARCH, CompetitiveEventType.IMPRESSION)
    repository.count(rule(), CompetitiveSurface.SEARCH, CompetitiveEventType.CLICK)

    m Then "only today's impression counts"
    assertEquals(mapOf(rule().promotedPackage to listOf(now)), repository.impressions())
  }

  @Test
  fun `With no host nothing is asked, counted or found`() = coScenario {
    m Given "builds with a blank host, with one that is not HTTPS, and with none at all"
    val hosts = listOf("", "  ", "http://liveops.example.com", "not a host")

    m When "each is read as a release reads it"
    val apis = hosts.map { competitiveAdsApi(it, storeClient = "s", allowsCleartext = false) }

    m Then "there is nobody to ask"
    assertEquals(hosts.map { null }, apis)

    m And "a repository without a server does nothing"
    val off = repository(host = "")
    off.refresh()
    off.count(rule(), CompetitiveSurface.SEARCH, CompetitiveEventType.IMPRESSION)
    assertFalse(off.isAvailable)
    assertNull(off.ruleset())
    assertEquals(CompetitiveAdsState(), store.read())
    assertEquals(0, server.requestCount)
  }

  private companion object {
    val RULE = """
      {"rule_id":"01JGA7W3K2M9Q4T6V8X0Z2B4D6","campaign":"blockamo-vs-block-blast","priority":10,
      "promoted":{"game_id":"blockamo","package":"com.aptoide.studio.blockamo"},
      "competitor":{"name":"Block Blast"},
      "triggers":{"packages":["com.block.juggle"],
        "terms":[{"text":"block blast","match":"prefix"}]},
      "surfaces":["search","app_view"],"headline":"switch",
      "tagline":{"en":"Classic","pt":"Clássico"},"share":100,
      "geos":{"include":[],"exclude":["us"]},
      "starts_at":"2026-12-30T12:00:00Z","ends_at":null,"min_store_build":0}
    """.trimIndent()
  }
}
