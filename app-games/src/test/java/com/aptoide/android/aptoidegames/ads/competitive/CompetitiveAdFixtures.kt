package com.aptoide.android.aptoidegames.ads.competitive

import java.time.Instant

internal const val BLOCK_BLAST = "com.block.juggle"
internal const val BLOCKAMO = "com.aptoide.studio.blockamo"

internal val NOON: Long = Instant.parse("2026-12-30T12:00:00Z").toEpochMilli()

/** The rule of the contract's example: Block Blast brings up Blockamo, on both surfaces. */
internal fun rule(
  id: String = "01JGA7W3K2M9Q4T6V8X0Z2B4D6",
  priority: Int = 10,
  promoted: String = BLOCKAMO,
  packages: List<String> = listOf(BLOCK_BLAST),
  terms: List<CompetitiveTerm> = listOf(
    CompetitiveTerm("block blast", CompetitiveMatch.PREFIX),
    CompetitiveTerm("blockblast", CompetitiveMatch.PREFIX),
  ),
  surfaces: Set<CompetitiveSurface> = CompetitiveSurface.entries.toSet(),
  headline: CompetitiveHeadline? = CompetitiveHeadline.LIKE,
  share: Int = 100,
  include: Set<String> = emptySet(),
  exclude: Set<String> = emptySet(),
  startsAt: Long? = null,
  endsAt: Long? = null,
  minStoreBuild: Int = 0,
) = CompetitiveRule(
  id = id,
  campaign = "blockamo-vs-block-blast",
  priority = priority,
  promotedPackage = promoted,
  competitorName = "Block Blast",
  packages = packages,
  terms = terms,
  surfaces = surfaces,
  headline = headline,
  tagline = mapOf("en" to "Classic block puzzle"),
  share = share,
  includedGeos = include,
  excludedGeos = exclude,
  startsAt = startsAt,
  endsAt = endsAt,
  minStoreBuild = minStoreBuild,
)

internal fun ruleset(
  vararg rules: CompetitiveRule,
  caps: CompetitiveCaps = CompetitiveCaps(),
) = CompetitiveRuleset(version = 12, ttlSeconds = 21_600, caps = caps, rules = rules.toList())
