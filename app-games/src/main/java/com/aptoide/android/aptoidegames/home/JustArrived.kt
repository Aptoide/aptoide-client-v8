package com.aptoide.android.aptoidegames.home

import cm.aptoide.pt.feature_apps.data.App
import cm.aptoide.pt.feature_home.domain.Bundle
import cm.aptoide.pt.feature_home.domain.BundleContent
import cm.aptoide.pt.feature_home.domain.Type
import java.time.Duration
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.time.format.ResolverStyle

/**
 * The arm of the Just Arrived experiment that labels each app of the row with its age and
 * tells its facts under the name.
 */
internal const val JUST_ARRIVED_DATED = "dated"

/** Where the row is, as its exposure reports it. */
internal const val JUST_ARRIVED_SURFACE = "home"

/** An app added this many days ago, or fewer, is labelled new. */
internal const val NEW_FOR_DAYS = 30

// The time of a day of first release, which has none, to be read as the v7 date is
private const val START_OF_DAY = "00:00:00"

// A date this far ahead of the phone's clock is the clock being behind, and the app is new
private val CLOCK_SLACK: Duration = Duration.ofHours(1)

// The v7 `added`, written in UTC. Strict: a date that is no date is not rolled into one.
private val ADDED_FORMAT = DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm:ss")
  .withResolverStyle(ResolverStyle.STRICT)

/**
 * Whether this is the Just Arrived row: a large carousel named `just-arrived`, on a home of
 * v7 or of the new services, that is not a card of a home answered whole. A home without one
 * (the Aptoide brand) is drawn as it is, with no experiment.
 */
internal fun Bundle.isJustArrivedRow(): Boolean =
  rowName == JUST_ARRIVED_ROW && type == Type.CAROUSEL_LARGE && content !is BundleContent.Promo

/**
 * When this app was added to the store, as [addedDaysAgo] reads it: the v7 date added, or
 * for an app of the new services, which have none, the start of the day it was first
 * released (`yyyy-MM-dd`, in UTC). Null when it has neither.
 */
internal fun App.addedDate(): String? = releaseDate?.takeIf { it.isNotBlank() }
  ?: firstReleasedAt?.let { "$it $START_OF_DAY" }

/**
 * How many days ago an app was [added] to the store, at [now]: the whole 24-hour periods gone
 * by since then, so an app added at 23:59 is 0 days old at 00:01 the next day. [added] is the
 * v7 date, `yyyy-MM-dd HH:mm:ss`, read as UTC whatever the phone's time zone, as the services
 * write it (the device API's instants are turned into it in UTC as well).
 *
 * Null when there is no date, it cannot be read, or it is more than an hour after [now]: a
 * date up to an hour ahead is taken for a phone's clock running behind, and the app is 0 days
 * old.
 */
internal fun addedDaysAgo(added: String?, now: Instant): Long? {
  val date = added?.let {
    try {
      LocalDateTime.parse(it, ADDED_FORMAT).toInstant(ZoneOffset.UTC)
    } catch (e: DateTimeParseException) {
      null
    }
  } ?: return null
  val age = Duration.between(date, now)
  return when {
    !age.isNegative -> age.toDays()
    age.negated() <= CLOCK_SLACK -> 0
    else -> null
  }
}

/** What the label on an app's art says. */
internal sealed interface NewLabel {
  /** Added in the last 24 hours. */
  data object Today : NewLabel

  /** Added [days] whole days ago. */
  data class DaysAgo(val days: Int) : NewLabel
}

/**
 * The label of an app [daysAgo] days old (see [addedDaysAgo]): new today, new N days ago up to
 * [NEW_FOR_DAYS], and none for an older app or one of no known age.
 */
internal fun newLabel(daysAgo: Long?): NewLabel? = when {
  daysAgo == null || daysAgo < 0 || daysAgo > NEW_FOR_DAYS -> null
  daysAgo == 0L -> NewLabel.Today
  else -> NewLabel.DaysAgo(daysAgo.toInt())
}

/**
 * What the dated arm tells under an app's name, each only when there is something to tell.
 *
 * @property rating the average of the votes, when the app has votes.
 * @property size the bytes downloaded to install it, when known.
 * @property developer who made it, when named.
 */
internal data class JustArrivedFacts(
  val rating: Double?,
  val size: Long?,
  val developer: String?,
) {
  val isEmpty: Boolean get() = rating == null && size == null && developer == null
}

/** This app's [JustArrivedFacts]. */
internal fun App.justArrivedFacts(): JustArrivedFacts = JustArrivedFacts(
  rating = pRating.avgRating.takeIf { pRating.totalVotes > 0 && it > 0.0 },
  size = appSize.takeIf { it > 0 },
  developer = developerName?.trim()?.takeIf { it.isNotEmpty() },
)
