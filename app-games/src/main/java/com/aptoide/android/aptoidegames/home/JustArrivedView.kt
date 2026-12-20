package com.aptoide.android.aptoidegames.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import cm.aptoide.pt.aptoide_ui.textformatter.TextFormatter
import cm.aptoide.pt.extensions.PreviewAll
import cm.aptoide.pt.feature_home.domain.Bundle
import com.aptoide.android.aptoidegames.R
import com.aptoide.android.aptoidegames.drawables.icons.getRatingStar
import com.aptoide.android.aptoidegames.experiments.ExperimentSlot
import com.aptoide.android.aptoidegames.experiments.homeJustArrived
import com.aptoide.android.aptoidegames.feature_apps.presentation.CarouselLargeBundle
import com.aptoide.android.aptoidegames.theme.AGTypography
import com.aptoide.android.aptoidegames.theme.AptoideTheme
import com.aptoide.android.aptoidegames.theme.FixedColors
import com.aptoide.android.aptoidegames.theme.Palette
import com.aptoide.android.aptoidegames.theme.RewardBadgeShape
import java.time.Instant

/**
 * The Just Arrived row in the slot of [homeJustArrived]. [row] draws today's row when `dated`
 * is false: in control, for a user outside the test and while the arm is read, so nothing
 * disappears meanwhile.
 */
@Composable
internal fun JustArrivedSlot(
  navigate: (String) -> Unit,
  row: @Composable (dated: Boolean, navigate: (String) -> Unit, modifier: Modifier) -> Unit,
) = ExperimentSlot(
  experiment = homeJustArrived,
  surface = JUST_ARRIVED_SURFACE,
  navigate = navigate,
  placeholder = { row(false, navigate, Modifier) },
) { arm, navigateTo, seen ->
  row(arm == JUST_ARRIVED_DATED, navigateTo, seen)
}

/**
 * The dated arm of the Just Arrived row: today's row, its header, list, spacing, loading and
 * taps, with each app labelled new with its age on the art and its facts under its name.
 *
 * [modifier] goes where today's row takes it, so the row counts as seen in the same states:
 * while it reads its apps and once it shows them, and not when it draws nothing.
 */
@Composable
internal fun JustArrivedBundle(
  bundle: Bundle,
  navigate: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  // Read once for the row: the age does not tick while the home is open
  val now = remember(bundle) { Instant.now() }
  CarouselLargeBundle(
    bundle = bundle,
    navigate = navigate,
    spaceBy = 32,
    modifier = modifier,
    artLabel = { app ->
      val added = app.addedDate()
      val label = remember(added, now) {
        newLabel(addedDaysAgo(added, now))
      }
      label?.let {
        NewLabelTag(
          label = it,
          // Top start: the AppCoins gift is at the top end
          modifier = Modifier
            .align(Alignment.TopStart)
            .padding(start = 8.dp, top = 8.dp),
        )
      }
    },
    idleLine = { app -> JustArrivedFactsLine(facts = app.justArrivedFacts()) },
  )
}

/** "New · N days ago", on the brand's colour, as a small label on the art. */
@Composable
internal fun NewLabelTag(
  label: NewLabel,
  modifier: Modifier = Modifier,
) {
  Text(
    text = when (label) {
      NewLabel.Today -> stringResource(R.string.home_just_arrived_new_today)
      is NewLabel.DaysAgo -> pluralStringResource(
        R.plurals.home_just_arrived_new_days_ago,
        label.days,
        label.days,
      )
    },
    style = AGTypography.BodyBold,
    color = FixedColors.Dark,
    maxLines = 1,
    overflow = TextOverflow.Ellipsis,
    modifier = modifier
      .background(color = Palette.Primary, shape = RewardBadgeShape)
      .padding(horizontal = 6.dp, vertical = 4.dp)
  )
}

/**
 * The rating, size and developer of an app in one line, in the style of today's rating line,
 * each only when there is one. The developer comes last and is the part cut when the line is
 * too long. An app with none draws an empty line of the same height.
 */
@Composable
internal fun JustArrivedFactsLine(
  facts: JustArrivedFacts,
  modifier: Modifier = Modifier,
) {
  Row(
    modifier = modifier,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    if (facts.rating != null) {
      Icon(
        imageVector = getRatingStar(Palette.Black),
        contentDescription = null,
        modifier = Modifier
          .padding(end = 2.dp)
          .size(12.dp),
      )
    }
    Text(
      text = listOfNotNull(
        facts.rating?.let(TextFormatter::formatDecimal),
        facts.size?.let(TextFormatter::formatBytes),
        facts.developer,
      ).joinToString(FACTS_SEPARATOR),
      maxLines = 1,
      style = AGTypography.InputsXS,
      overflow = TextOverflow.Ellipsis,
    )
  }
}

private const val FACTS_SEPARATOR = " · "

@PreviewAll
@Composable
private fun JustArrivedItemPartsPreview() {
  AptoideTheme {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
      NewLabelTag(label = NewLabel.Today)
      NewLabelTag(label = NewLabel.DaysAgo(1))
      NewLabelTag(label = NewLabel.DaysAgo(30))
      Column(modifier = Modifier.width(130.dp)) {
        JustArrivedFactsLine(
          facts = JustArrivedFacts(rating = 4.4, size = 62_000_000, developer = "Aptoide"),
        )
        JustArrivedFactsLine(
          facts = JustArrivedFacts(
            rating = 3.8,
            size = 1_000_000_000,
            developer = "A Developer With A Very Long Name",
          ),
        )
        JustArrivedFactsLine(
          facts = JustArrivedFacts(rating = null, size = 560_000_000, developer = null),
        )
        JustArrivedFactsLine(facts = JustArrivedFacts(rating = null, size = null, developer = null))
      }
    }
  }
}
