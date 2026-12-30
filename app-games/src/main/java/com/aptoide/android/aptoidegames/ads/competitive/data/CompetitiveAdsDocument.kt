package com.aptoide.android.aptoidegames.ads.competitive.data

import com.aptoide.android.aptoidegames.ads.competitive.CompetitiveCaps
import com.aptoide.android.aptoidegames.ads.competitive.CompetitiveHeadline
import com.aptoide.android.aptoidegames.ads.competitive.CompetitiveMatch
import com.aptoide.android.aptoidegames.ads.competitive.CompetitiveRule
import com.aptoide.android.aptoidegames.ads.competitive.CompetitiveRuleset
import com.aptoide.android.aptoidegames.ads.competitive.CompetitiveSurface
import com.aptoide.android.aptoidegames.ads.competitive.CompetitiveTerm
import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import java.time.Instant
import java.util.Locale

/** What a body of the live-ops server turned out to be. */
internal sealed interface CompetitiveDocument {
  data class Read(val ruleset: CompetitiveRuleset) : CompetitiveDocument

  /** Written for a later version of the store. */
  data object LaterSchema : CompetitiveDocument
  data object Broken : CompetitiveDocument
}

private const val SCHEMA = 1
private const val DEFAULT_TTL_SECONDS = 21_600L
private val NAME_LENGTH = 2..30
private val TERM_LENGTH = 3..40
private const val TAGLINE_LENGTH = 90
private val PACKAGE = Regex("[A-Za-z]\\w*(\\.[A-Za-z]\\w*)+")
private val CAMPAIGN = Regex("[a-z0-9-]{3,40}")

/**
 * Reads a live-ops document. It is read field by field and not mapped to classes, because a
 * rule that is wrong, or that says something of a later version, is left out alone: the
 * others still show.
 */
internal fun readCompetitiveDocument(json: String): CompetitiveDocument = runCatching {
  val document = JsonParser.parseString(json).asJsonObject
  if (document["schema"].asInt > SCHEMA) return CompetitiveDocument.LaterSchema
  val caps = document.child("caps")
  CompetitiveDocument.Read(
    CompetitiveRuleset(
      version = document.value("version")?.asLong ?: 0,
      ttlSeconds = document.value("ttl_seconds")?.asLong ?: DEFAULT_TTL_SECONDS,
      caps = CompetitiveCaps(
        perDay = caps?.value("per_day")?.asInt ?: CompetitiveCaps.DEFAULT_PER_DAY,
        perWeek = caps?.value("per_week")?.asInt ?: CompetitiveCaps.DEFAULT_PER_WEEK,
      ),
      rules = document.getAsJsonArray("rules").mapNotNull { it.toRule() },
    )
  )
}.getOrDefault(CompetitiveDocument.Broken)

private fun JsonElement.toRule(): CompetitiveRule? = runCatching {
  val rule = asJsonObject
  val triggers = rule.child("triggers")
  val geos = rule.child("geos")
  CompetitiveRule(
    id = rule.text("rule_id"),
    campaign = rule.text("campaign").also { require(CAMPAIGN.matches(it)) },
    priority = rule.value("priority")?.asInt ?: 0,
    // It is asked of the catalogue in the path of a request
    promotedPackage = rule.getAsJsonObject("promoted").text("package")
      .also { require(PACKAGE.matches(it)) },
    competitorName = rule.getAsJsonObject("competitor").text("name").inOneLine()
      .also { require(it.length in NAME_LENGTH) },
    packages = triggers?.list("packages").orEmpty().map { it.asString },
    // A kind of match this build does not know drops the rule: without that term it would show
    // on fewer searches than whoever wrote it was told
    terms = triggers?.list("terms").orEmpty().map { term ->
      CompetitiveTerm(
        text = term.asJsonObject.text("text").also { require(it.length in TERM_LENGTH) },
        match = requireNotNull(CompetitiveMatch.of(term.asJsonObject.text("match"))),
      )
    },
    surfaces = rule.getAsJsonArray("surfaces")
      .mapNotNull { CompetitiveSurface.of(it.asString) }.toSet()
      .also { require(it.isNotEmpty()) },
    headline = CompetitiveHeadline.of(rule.text("headline")),
    tagline = rule.child("tagline")?.entrySet().orEmpty().associate { (language, line) ->
      language to line.asString.inOneLine().also { require(it.length <= TAGLINE_LENGTH) }
    },
    share = (rule.value("share")?.asInt ?: 100).coerceIn(0, 100),
    includedGeos = geos?.list("include").orEmpty().countries(),
    excludedGeos = geos?.list("exclude").orEmpty().countries(),
    startsAt = rule.instant("starts_at"),
    endsAt = rule.instant("ends_at"),
    minStoreBuild = rule.value("min_store_build")?.asInt ?: 0,
  )
}.getOrNull()

private fun JsonObject.value(name: String): JsonElement? = get(name)?.takeUnless { it.isJsonNull }

private fun JsonObject.child(name: String): JsonObject? = value(name)?.asJsonObject

private fun JsonObject.list(name: String): JsonArray? = value(name)?.asJsonArray

private fun JsonArray?.orEmpty(): JsonArray = this ?: JsonArray()

private fun JsonObject.text(name: String): String =
  requireNotNull(value(name)).asString.trim().also { require(it.isNotEmpty()) }

/**
 * Words to put in a line of the store's: with no break, and with none of the marks that turn
 * around the text they are in, which here would be the store's own sentence.
 */
private fun String.inOneLine(): String = filterNot { it in TURNS }
  .map { if (it.isISOControl() || it in BREAKS) ' ' else it }.joinToString("").trim()

private val BREAKS = setOf('\u2028', '\u2029')
private val TURNS =
  setOf('\u061c', '\u200e', '\u200f') + ('\u202a'..'\u202e') + ('\u2066'..'\u2069')

private fun JsonObject.instant(name: String): Long? =
  value(name)?.let { Instant.parse(it.asString).toEpochMilli() }

private fun JsonArray.countries(): Set<String> =
  map { it.asString.uppercase(Locale.ROOT) }.toSet()
