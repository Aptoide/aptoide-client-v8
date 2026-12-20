package com.aptoide.android.aptoidegames.home

import cm.aptoide.pt.feature_flags.domain.FeatureFlags
import cm.aptoide.pt.feature_home.domain.Bundle
import cm.aptoide.pt.feature_home.domain.WHOLE_HOME_TAG_PREFIX
import com.google.gson.Gson
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonPrimitive
import com.google.gson.stream.JsonReader
import com.google.gson.stream.JsonToken
import java.io.StringReader
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.time.format.ResolverStyle
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.CancellationException
import timber.log.Timber

/** The arm of the seasonal experiment that says under a row's title when the row ends. */
internal const val SEASONAL_DATED = "dated"

/** Where the rows are, as their exposure reports it. */
internal const val SEASONAL_SURFACE = "home"

/**
 * The config key with the last day of each dated row: `{"<row>": "uuuu-MM-dd"}`, the row by
 * its tag or its name (see [seasonalEnd]).
 */
internal const val ROW_ENDS_KEY = "home_row_ends"

/** A row this many days or fewer from its last day says when it ends. */
internal const val SEASONAL_LINE_FOR_DAYS = 30L

/** Where a dated row is in its life, on a given day. */
internal sealed interface SeasonalState {
  /** Its last day is gone. */
  data object Ended : SeasonalState

  /** It ends in [daysLeft] days: 0 is today, its last day. */
  data class Ends(val daysLeft: Long) : SeasonalState

  /** Its end is too far ahead to be told. */
  data object Far : SeasonalState
}

/** What the line under a dated row's title says. */
internal sealed interface SeasonalLine {
  /** "Ends today". */
  data object Today : SeasonalLine

  /** "Ends in N days". */
  data class Days(val days: Int) : SeasonalLine
}

/**
 * The last day of each dated row, by row tag, from the config value [json]: a JSON object of
 * `"<row tag>": "uuuu-MM-dd"`. A row whose day is not a string or not a date is left out, and
 * a value that is not a JSON object (none, blank, an array, broken JSON) dates no row. A JSON
 * value is read as written: a lenient reading would turn a typo into a date.
 */
internal fun rowEnds(json: String?): Map<String, LocalDate> {
  if (json.isNullOrBlank()) return emptyMap()
  val element = try {
    val reader = JsonReader(StringReader(json))
    Gson().getAdapter(JsonElement::class.java).read(reader)
      .takeIf { reader.peek() == JsonToken.END_DOCUMENT }
  } catch (e: Exception) {
    null
  }
  val rows = element as? JsonObject ?: return emptyMap()
  return rows.entrySet().mapNotNull { (tag, day) ->
    day.asStringOrNull()?.toEndDate()?.let { tag to it }
  }.toMap()
}

private fun JsonElement.asStringOrNull(): String? =
  (this as? JsonPrimitive)?.takeIf { it.isString }?.asString

private fun String.toEndDate(): LocalDate? = try {
  LocalDate.parse(this, END_FORMAT)
} catch (e: DateTimeParseException) {
  null
}

// Strict: a day that is no day (the 30th of February) is not rolled into another
private val END_FORMAT = DateTimeFormatter.ofPattern("uuuu-MM-dd")
  .withResolverStyle(ResolverStyle.STRICT)

/** The calendar days from [today] to [end]: 0 on the last day, negative after it. */
internal fun daysLeft(end: LocalDate, today: LocalDate): Long = ChronoUnit.DAYS.between(today, end)

/**
 * Where a row whose last day is [end] is on [today], the phone's own date: ended after its
 * last day, ending in its last [SEASONAL_LINE_FOR_DAYS] days, and far before that.
 */
internal fun seasonalState(end: LocalDate, today: LocalDate): SeasonalState {
  val left = daysLeft(end, today)
  return when {
    left < 0 -> SeasonalState.Ended
    left > SEASONAL_LINE_FOR_DAYS -> SeasonalState.Far
    else -> SeasonalState.Ends(left)
  }
}

/** The line a row in [state] shows under its title: none when far from its end or ended. */
internal fun seasonalLine(state: SeasonalState): SeasonalLine? = when (state) {
  is SeasonalState.Ends -> if (state.daysLeft == 0L) {
    SeasonalLine.Today
  } else {
    SeasonalLine.Days(state.daysLeft.toInt())
  }

  SeasonalState.Far, SeasonalState.Ended -> null
}

/**
 * This row's last day in [ends]: null for a row with none, which is not in the experiment.
 * An entry names a row by its tag, which is looked for first, or by its name (see
 * [homeRowName]): the name alone, or either tag of it, so one entry dates the row on a home
 * of v7 and on one of the new services. A row with no name is dated by its tag alone.
 */
internal fun Bundle.seasonalEnd(ends: Map<String, LocalDate>): LocalDate? = ends[tag]
  ?: rowName?.let { name ->
    ends[name] ?: ends["$APPS_GROUP_PREFIX$name"] ?: ends["$WHOLE_HOME_TAG_PREFIX$name"]
  }

/** What the slot of a dated row draws. */
internal sealed interface SeasonalDraw {
  /** Nothing of the row: its last day is gone, in the dated arm. */
  data object Gone : SeasonalDraw

  /** The row, with [line] under its title when it has one to say. */
  data class Row(val line: SeasonalLine?) : SeasonalDraw
}

/**
 * Where this row is in its life on [today], when that puts it in the experiment: null for a
 * row with no last day in [ends], and for one whose end is too far ahead to be told, which
 * both arms would draw alike. Such a row is drawn as it always was and counts nobody.
 */
internal fun Bundle.seasonalTestState(
  ends: Map<String, LocalDate>,
  today: LocalDate,
): SeasonalState? =
  seasonalEnd(ends)?.let { seasonalState(it, today) }?.takeIf { it != SeasonalState.Far }

/**
 * What the slot draws for a row in [state] in [arm]: the dated arm draws nothing after the
 * last day and says before it when the row ends; control, and an arm this build does not
 * know, draw the row as it always was.
 */
internal fun seasonalDraw(arm: String, state: SeasonalState): SeasonalDraw = when {
  arm != SEASONAL_DATED -> SeasonalDraw.Row(line = null)
  state == SeasonalState.Ended -> SeasonalDraw.Gone
  else -> SeasonalDraw.Row(line = seasonalLine(state))
}

/**
 * The row ends the config gives (see [rowEnds]): none when it cannot be read. A read that is
 * cancelled, by the home leaving, is cancelled.
 */
internal suspend fun readRowEnds(featureFlags: FeatureFlags): Map<String, LocalDate> {
  val json = try {
    featureFlags.getFlagAsString(ROW_ENDS_KEY)
  } catch (e: CancellationException) {
    throw e
  } catch (e: Exception) {
    Timber.w(e, "The row ends cannot be read")
    null
  }
  return rowEnds(json)
}
