package com.aptoide.android.aptoidegames.feature_apps.presentation

import androidx.compose.foundation.Image
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import cm.aptoide.pt.aptoide_ui.textformatter.TextFormatter
import cm.aptoide.pt.extensions.PreviewAll
import cm.aptoide.pt.extensions.formatDownloads
import com.aptoide.android.aptoidegames.R
import com.aptoide.android.aptoidegames.drawables.icons.getRatingStar
import com.aptoide.android.aptoidegames.drawables.icons.getTrustedIcon
import com.aptoide.android.aptoidegames.theme.AGTypography
import com.aptoide.android.aptoidegames.theme.AptoideTheme
import com.aptoide.android.aptoidegames.theme.Palette

// The icons of the line are as tall as its text, so that a line is as tall with them as without
private val LINE_ICON_SIZE = 12.dp

/**
 * What is known of an app, in one line under its name: its rating, downloads, size, bonus and
 * trusted mark, each only when [facts] has it, set apart by space. A fact that does not fit
 * beside the others goes whole to the next line (large fonts, long words): none is cut.
 *
 * @param keepsLineWhenEmpty whether a line with nothing to say still takes the height of one,
 *   so that a list of rows does not change height from one app to the next.
 */
@Composable
internal fun AppFactsLine(
  facts: AppFacts,
  modifier: Modifier = Modifier,
  keepsLineWhenEmpty: Boolean = false,
) {
  if (facts.isEmpty && keepsLineWhenEmpty) {
    Text(text = "", modifier = modifier, style = AGTypography.InputsXS, maxLines = 1)
    return
  }
  FlowRow(
    modifier = modifier,
    horizontalArrangement = Arrangement.spacedBy(8.dp),
    verticalArrangement = Arrangement.spacedBy(4.dp),
    itemVerticalAlignment = Alignment.CenterVertically,
  ) {
    facts.rating?.let {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Image(
          imageVector = getRatingStar(Palette.GreyLight),
          contentDescription = null,
          modifier = Modifier
            .padding(end = 2.dp)
            .size(LINE_ICON_SIZE),
        )
        Text(
          // As every rating line of the app writes it: one decimal, in the phone's language
          text = TextFormatter.formatDecimal(it),
          style = AGTypography.InputsXS,
          color = Palette.GreyLight,
          maxLines = 1,
        )
      }
    }
    facts.downloads?.let {
      Text(
        text = stringResource(R.string.downloads_number_title, it.formatDownloads()),
        style = AGTypography.InputsXS,
        color = Palette.GreyLight,
        maxLines = 1,
      )
    }
    facts.size?.let {
      Text(
        text = TextFormatter.formatBytes(it),
        style = AGTypography.InputsXS,
        color = Palette.GreyLight,
        maxLines = 1,
      )
    }
    if (facts.bonus) {
      Text(
        text = stringResource(R.string.bonus_tag_percentage, BONUS_PERCENT),
        style = AGTypography.InputsXS,
        // The colour of what a user earns, not of the install button: readable in every theme
        color = Palette.SecondaryAccentText,
        maxLines = 1,
      )
    }
    if (facts.trusted) TrustedMark(iconSize = LINE_ICON_SIZE)
  }
}

/**
 * Says that the app was scanned and found trusted: the trusted icon and the word, in green.
 *
 * @param iconSize the size of the icon: 16 dp on a badge, the height of the text in a line.
 */
@Composable
fun TrustedMark(
  modifier: Modifier = Modifier,
  iconSize: Dp = 16.dp,
) {
  Row(
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(2.dp),
    modifier = modifier,
  ) {
    Image(
      imageVector = getTrustedIcon(Palette.Green),
      contentDescription = null,
      modifier = Modifier.size(iconSize)
    )
    Text(
      text = stringResource(R.string.trusted_badge),
      color = Palette.Green,
      style = AGTypography.InputsXS,
      maxLines = 1,
    )
  }
}

@PreviewAll
@Composable
private fun AppFactsLinePreview() {
  AptoideTheme(darkTheme = isSystemInDarkTheme()) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
      AppFactsLine(facts = AppFacts(4.3, null, 210_000_000L, bonus = true, trusted = true))
      AppFactsLine(facts = AppFacts(4.5, 1_000_000, 2_000_000L, bonus = true))
      // Too narrow for every fact: the last ones go whole to a second line
      AppFactsLine(
        facts = AppFacts(4.3, null, 210_000_000L, bonus = true, trusted = true),
        modifier = Modifier.width(160.dp),
      )
      AppFactsLine(facts = AppFacts(), keepsLineWhenEmpty = true)
    }
  }
}
