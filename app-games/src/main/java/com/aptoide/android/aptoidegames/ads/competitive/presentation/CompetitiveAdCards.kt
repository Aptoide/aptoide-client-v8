package com.aptoide.android.aptoidegames.ads.competitive.presentation

import androidx.annotation.StringRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import cm.aptoide.pt.extensions.PreviewAll
import cm.aptoide.pt.feature_apps.data.App
import cm.aptoide.pt.feature_apps.data.randomApp
import com.aptoide.android.aptoidegames.AptoideAsyncImage
import com.aptoide.android.aptoidegames.R
import com.aptoide.android.aptoidegames.ads.competitive.CompetitiveAd
import com.aptoide.android.aptoidegames.ads.competitive.CompetitiveHeadline
import com.aptoide.android.aptoidegames.ads.competitive.CompetitiveRule
import com.aptoide.android.aptoidegames.ads.competitive.CompetitiveSurface
import com.aptoide.android.aptoidegames.ads.competitive.CompetitiveTrigger
import com.aptoide.android.aptoidegames.drawables.icons.getBonusIconRight
import com.aptoide.android.aptoidegames.feature_apps.presentation.AppFactsLine
import com.aptoide.android.aptoidegames.installer.presentation.AppIconWProgress
import com.aptoide.android.aptoidegames.installer.presentation.InstallViewShort
import com.aptoide.android.aptoidegames.search.presentation.searchRowFacts
import com.aptoide.android.aptoidegames.theme.AGTypography
import com.aptoide.android.aptoidegames.theme.AptoideTheme
import com.aptoide.android.aptoidegames.theme.CardShape
import com.aptoide.android.aptoidegames.theme.FixedColors
import com.aptoide.android.aptoidegames.theme.Palette
import com.aptoide.android.aptoidegames.theme.PromotedCardAccentWidth
import com.aptoide.android.aptoidegames.theme.RewardBadgeShape
import java.util.Locale

private val GRAPHIC_HEIGHT = 180.dp
private const val NAME_PLACE = "%1\$s"

/** The card in the results of a search: the sentence, and under it the game with its button. */
@Composable
internal fun CompetitiveSearchCard(
  ad: CompetitiveAd,
  actions: CompetitiveCardActions,
  modifier: Modifier = Modifier,
) {
  Row(
    modifier = modifier
      .fillMaxWidth()
      .height(IntrinsicSize.Min)
      .clip(CardShape)
      .background(Palette.GreyDark)
      .clickable(onClick = actions.onClick),
  ) {
    // The edge of the brand that has square cards; the other's is zero wide
    Box(
      modifier = Modifier
        .fillMaxHeight()
        .width(PromotedCardAccentWidth)
        .background(Palette.Primary)
    )
    Column(
      modifier = Modifier.padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Headline(
          ad = ad,
          style = AGTypography.InputsL,
          maxLines = 1,
          modifier = Modifier.weight(1f),
        )
        AdBadge(modifier = Modifier.padding(start = 8.dp))
      }
      GameRow(ad = ad, actions = actions, iconSize = 64.dp, showsDeveloper = false)
    }
  }
}

/** The card on an app's page: the sentence as a title of the page, then the game's art. */
@Composable
internal fun CompetitiveAppViewCard(
  ad: CompetitiveAd,
  actions: CompetitiveCardActions,
  modifier: Modifier = Modifier,
) {
  val graphic = ad.app.featureGraphic.takeIf { it.isNotBlank() }
  Column(modifier = modifier.fillMaxWidth()) {
    Row(
      modifier = Modifier.padding(bottom = 16.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Headline(
        ad = ad,
        style = AGTypography.Title,
        maxLines = 2,
        modifier = Modifier.weight(1f),
      )
      // The card always says it is an ad, on the art or, with none, here
      if (graphic == null) AdBadge(modifier = Modifier.padding(start = 8.dp))
    }
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .clip(CardShape)
        .background(Palette.GreyDark)
        .clickable(onClick = actions.onClick),
    ) {
      graphic?.let {
        Box {
          // Not AptoideFeatureGraphicImage: that one rounds every corner where the brand has
          // round ones, and the art ends straight where the game's row begins
          AptoideAsyncImage(
            modifier = Modifier
              .fillMaxWidth()
              .height(GRAPHIC_HEIGHT),
            data = "$it?w=512&h=250",
            contentDescription = null,
          )
          AdBadge(modifier = Modifier.padding(8.dp))
        }
      }
      Box(modifier = Modifier.padding(12.dp)) {
        GameRow(ad = ad, actions = actions, iconSize = 56.dp, showsDeveloper = true)
      }
    }
  }
}

/** The game: its icon, its name, the line under it and its install button. */
@Composable
private fun GameRow(
  ad: CompetitiveAd,
  actions: CompetitiveCardActions,
  iconSize: Dp,
  showsDeveloper: Boolean,
) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    GameIcon(app = ad.app, size = iconSize)
    Column(
      modifier = Modifier
        .padding(horizontal = 12.dp)
        .weight(1f),
      verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
      Text(
        text = ad.app.name,
        style = AGTypography.DescriptionGames,
        color = Palette.White,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      val tagline = taglineFor(ad.rule.tagline, LocalConfiguration.current.locales[0])
      if (tagline == null) {
        AppFactsLine(facts = ad.app.searchRowFacts())
      } else {
        Text(
          text = tagline,
          style = AGTypography.Body,
          color = Palette.GreyLight,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )
      }
      ad.app.developerName?.takeIf { showsDeveloper && it.isNotBlank() }?.let {
        Text(
          text = it,
          style = AGTypography.InputsXSRegular,
          color = Palette.GreyLight,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }
    InstallViewShort(
      app = ad.app,
      onInstallStarted = actions.onInstallStarted,
      // Where the button only opens the page, no install starts: it is a touch of the card
      onNavigateToAppView = actions.onClick,
    )
  }
}

@Composable
private fun GameIcon(app: App, size: Dp) = Box(contentAlignment = Alignment.TopEnd) {
  AppIconWProgress(
    app = app,
    contentDescription = null,
    modifier = Modifier.size(size),
  )
  if (app.isAppCoins) {
    Image(
      imageVector = getBonusIconRight(
        iconColor = Palette.Primary,
        outlineColor = FixedColors.Dark,
        backgroundColor = Palette.Secondary,
      ),
      contentDescription = null,
      modifier = Modifier.size(size / 2),
    )
  }
}

/** Says that the card is an ad. Its colours are fixed: it must read on any art. */
@Composable
private fun AdBadge(modifier: Modifier = Modifier) {
  val sponsored = stringResource(R.string.native_ad_title)
  Text(
    text = stringResource(R.string.native_ad_badge),
    modifier = modifier
      .clip(RewardBadgeShape)
      .background(FixedColors.Dark)
      .padding(horizontal = 8.dp, vertical = 4.dp)
      .clearAndSetSemantics { contentDescription = sponsored },
    style = AGTypography.InputsS,
    color = Palette.Primary,
    maxLines = 1,
  )
}

@Composable
private fun Headline(
  ad: CompetitiveAd,
  style: TextStyle,
  maxLines: Int,
  modifier: Modifier = Modifier,
) {
  val sentence = ad.rule.headline?.sentence ?: return
  Text(
    text = competitiveHeadline(
      sentence = stringResource(sentence),
      competitor = ad.rule.competitorName,
      competitorColor = Palette.Primary,
    ),
    modifier = modifier,
    style = style,
    color = Palette.White,
    maxLines = maxLines,
    overflow = TextOverflow.Ellipsis,
  )
}

@get:StringRes
private val CompetitiveHeadline.sentence: Int
  get() = when (this) {
    CompetitiveHeadline.SWITCH -> R.string.competitive_ad_headline_switch
    CompetitiveHeadline.LIKE -> R.string.competitive_ad_headline_like
    CompetitiveHeadline.ALTERNATIVE -> R.string.competitive_ad_headline_alternative
  }

/** [sentence] with the name of the [competitor], in its own colour, where the sentence has it. */
internal fun competitiveHeadline(
  sentence: String,
  competitor: String,
  competitorColor: Color = Color.Unspecified,
): AnnotatedString = buildAnnotatedString {
  append(sentence.substringBefore(NAME_PLACE))
  if (NAME_PLACE in sentence) {
    withStyle(SpanStyle(color = competitorColor)) { append(competitor) }
    append(sentence.substringAfter(NAME_PLACE))
  }
}

/** The line of [taglines] for [locale]: its own, its language's, or English. Null for none. */
internal fun taglineFor(taglines: Map<String, String>, locale: Locale): String? =
  listOf(locale.toLanguageTag(), locale.language, "en")
    .firstNotNullOfOrNull { taglines[it]?.trim()?.takeIf(String::isNotEmpty) }

private val previewActions = CompetitiveCardActions({}, {})

private fun previewAd(headline: CompetitiveHeadline) = CompetitiveAd(
  rule = CompetitiveRule(
    id = "preview",
    campaign = "preview",
    priority = 1,
    promotedPackage = "preview",
    competitorName = "Block Blast",
    packages = emptyList(),
    terms = emptyList(),
    surfaces = CompetitiveSurface.entries.toSet(),
    headline = headline,
    tagline = mapOf("en" to "Classic block puzzle with 1v1 duels. Play & Earn rewards."),
    share = 100,
    includedGeos = emptySet(),
    excludedGeos = emptySet(),
    startsAt = null,
    endsAt = null,
    minStoreBuild = 0,
  ),
  trigger = CompetitiveTrigger.Search("block blast"),
  app = randomApp,
)

@PreviewAll
@Composable
private fun CompetitiveSearchCardPreview() {
  AptoideTheme(darkTheme = isSystemInDarkTheme()) {
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
      CompetitiveHeadline.entries.forEach {
        CompetitiveSearchCard(ad = previewAd(it), actions = previewActions)
      }
    }
  }
}

@PreviewAll
@Composable
private fun CompetitiveAppViewCardPreview() {
  AptoideTheme(darkTheme = isSystemInDarkTheme()) {
    CompetitiveAppViewCard(
      ad = previewAd(CompetitiveHeadline.LIKE),
      actions = previewActions,
    )
  }
}
