package com.aptoide.android.aptoidegames.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import cm.aptoide.pt.extensions.PreviewAll
import cm.aptoide.pt.extensions.runPreviewable
import cm.aptoide.pt.feature_flags.domain.FeatureFlags
import cm.aptoide.pt.feature_home.domain.Bundle
import com.aptoide.android.aptoidegames.R
import com.aptoide.android.aptoidegames.analytics.presentation.OverrideAnalyticsBundleMeta
import com.aptoide.android.aptoidegames.experiments.ExperimentSlot
import com.aptoide.android.aptoidegames.experiments.homeSeasonal
import com.aptoide.android.aptoidegames.home.analytics.meta
import com.aptoide.android.aptoidegames.theme.AptoideTheme
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/** The last day of each dated row of the home, read once for the home from the config. */
@HiltViewModel
internal class HomeSeasonalViewModel @Inject constructor(
  featureFlags: FeatureFlags,
) : ViewModel() {
  private val read = MutableStateFlow<Map<String, LocalDate>>(emptyMap())

  /** The rows' last days by row tag: none until they are read. */
  val ends: StateFlow<Map<String, LocalDate>> = read

  init {
    viewModelScope.launch { read.value = readRowEnds(featureFlags) }
  }
}

/**
 * The line a row's header shows under its title, set by the dated arm around the row: null,
 * as for every row outside it, draws the header as it always was.
 */
internal val LocalRowDeadline = compositionLocalOf<String?> { null }

/**
 * What dates the rows of a home: their last days by row tag, none until read, and [today],
 * the phone's own date.
 */
internal data class HomeSeasons(
  val ends: Map<String, LocalDate>,
  val today: LocalDate,
)

/** The [HomeSeasons] of this home. */
@Composable
internal fun rememberHomeSeasons(): HomeSeasons {
  // Read once for the home: a row does not leave, nor its count go down, while it is looked at
  val today = remember { LocalDate.now(ZoneId.systemDefault()) }
  val ends = runPreviewable<Map<String, LocalDate>>(
    preview = { emptyMap() },
    real = {
      val ends by hiltViewModel<HomeSeasonalViewModel>().ends.collectAsState()
      ends
    },
  )
  return remember(ends, today) { HomeSeasons(ends = ends, today = today) }
}

/**
 * A row of the home under its analytics meta, then under its season (see [SeasonalRow]):
 * [content] draws the row with the navigation that carries both.
 */
@Composable
internal fun HomeRowMeta(
  bundle: Bundle,
  seasons: HomeSeasons,
  navigate: (String) -> Unit,
  content: @Composable (navigate: (String) -> Unit) -> Unit,
) = OverrideAnalyticsBundleMeta(bundle.meta, navigate) { navigateMeta ->
  SeasonalRow(bundle = bundle, seasons = seasons, navigate = navigateMeta, content = content)
}

/**
 * A row of the home, drawn by [content] with the navigation it is to use. A row with no last
 * day is drawn as it always was, with nothing around it. One with a last day is in the slot
 * of [homeSeasonal]: control draws it as it always was; the dated arm says under its title
 * when it ends, once it is [SEASONAL_LINE_FOR_DAYS] days or fewer away, and does not draw it
 * after its last day.
 */
@Composable
internal fun SeasonalRow(
  bundle: Bundle,
  seasons: HomeSeasons,
  navigate: (String) -> Unit,
  content: @Composable (navigate: (String) -> Unit) -> Unit,
) {
  val end = bundle.seasonalEnd(seasons.ends)
  if (end == null) {
    content(navigate)
  } else {
    DatedRow(end = end, today = seasons.today, navigate = navigate, content = content)
  }
}

/**
 * A row with a last day, in the slot of [homeSeasonal]. The row is one instance while the arm
 * is read and once it is known: it is moved from the slot's placeholder into its content, not
 * drawn anew, so it keeps its scroll and what it has read.
 */
@Composable
private fun DatedRow(
  end: LocalDate,
  today: LocalDate,
  navigate: (String) -> Unit,
  content: @Composable (navigate: (String) -> Unit) -> Unit,
) {
  val draw by rememberUpdatedState(content)
  val row = remember {
    movableContentOf<(String) -> Unit, String?> { navigateRow, deadline ->
      CompositionLocalProvider(LocalRowDeadline provides deadline) { draw(navigateRow) }
    }
  }
  ExperimentSlot(
    experiment = homeSeasonal,
    surface = SEASONAL_SURFACE,
    navigate = navigate,
    placeholder = { row(navigate, null) },
  ) { arm, navigateTo, seen ->
    val state = seasonalState(end, today)
    val dated = arm == SEASONAL_DATED
    if (dated && state == SeasonalState.Ended) {
      SeasonalRowGone(modifier = seen)
    } else {
      val deadline = seasonalLine(state).takeIf { dated }?.let { seasonalLineText(it) }
      // A column, as the list itself stacks what a row draws
      Column(modifier = seen) { row(navigateTo, deadline) }
    }
  }
}

/**
 * Where a row past its last day was, in the dated arm: nothing to see, and nothing of the row
 * is drawn or read. It is one pixel high and as wide as the list, carrying [modifier] (the
 * slot's `seen`), so that it counts as seen: a user who reaches this place is exposed in both
 * arms, seeing the row in control and nothing here, and that difference is what the test
 * measures.
 */
@Composable
private fun SeasonalRowGone(modifier: Modifier) {
  Spacer(
    modifier = modifier
      .fillMaxWidth()
      .height(with(LocalDensity.current) { 1.toDp() })
  )
}

/** "Ends today", "Ends in N days". */
@Composable
private fun seasonalLineText(line: SeasonalLine): String = when (line) {
  SeasonalLine.Today -> stringResource(R.string.home_seasonal_ends_today)
  is SeasonalLine.Days -> pluralStringResource(
    R.plurals.home_seasonal_ends_in_days,
    line.days,
    line.days,
  )
}

@PreviewAll
@Composable
private fun SeasonalHeaderPreview() {
  AptoideTheme {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
      BundleHeader(title = "Holiday Events", icon = null, hasMoreAction = true)
      CompositionLocalProvider(LocalRowDeadline provides seasonalLineText(SeasonalLine.Today)) {
        BundleHeader(title = "Holiday Events", icon = null, hasMoreAction = true)
      }
      CompositionLocalProvider(LocalRowDeadline provides seasonalLineText(SeasonalLine.Days(3))) {
        BundleHeader(
          title = "A holiday row with a title long enough to need its second line",
          icon = null,
          hasMoreAction = true,
        )
      }
      CompositionLocalProvider(LocalRowDeadline provides seasonalLineText(SeasonalLine.Days(1))) {
        BundleHeader(title = "Winter Sale", icon = null, hasMoreAction = false)
      }
    }
  }
}
