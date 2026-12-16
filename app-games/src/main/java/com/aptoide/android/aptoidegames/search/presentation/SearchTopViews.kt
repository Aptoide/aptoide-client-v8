package com.aptoide.android.aptoidegames.search.presentation

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import cm.aptoide.pt.aptoide_ui.textformatter.TextFormatter
import cm.aptoide.pt.extensions.PreviewAll
import cm.aptoide.pt.extensions.formatDownloads
import cm.aptoide.pt.feature_apps.data.App
import cm.aptoide.pt.feature_apps.data.randomApp
import cm.aptoide.pt.feature_search.presentation.SearchUiState
import com.aptoide.android.aptoidegames.AptoideAsyncImage
import com.aptoide.android.aptoidegames.AptoideFeatureGraphicImage
import com.aptoide.android.aptoidegames.R
import com.aptoide.android.aptoidegames.design_system.PrimarySmallButton
import com.aptoide.android.aptoidegames.drawables.icons.getBonusIconRight
import com.aptoide.android.aptoidegames.drawables.icons.getRatingStar
import com.aptoide.android.aptoidegames.feature_apps.presentation.BONUS_PERCENT
import com.aptoide.android.aptoidegames.feature_rtb.data.RTBApp
import com.aptoide.android.aptoidegames.feature_rtb.data.randomRTBApp
import com.aptoide.android.aptoidegames.installer.presentation.AppIconWProgress
import com.aptoide.android.aptoidegames.installer.presentation.InstallViewShort
import com.aptoide.android.aptoidegames.installer.presentation.reportingCampaignClick
import com.aptoide.android.aptoidegames.paging.moreRow
import com.aptoide.android.aptoidegames.paging.moreRowItem
import com.aptoide.android.aptoidegames.theme.AGTypography
import com.aptoide.android.aptoidegames.theme.AptoideTheme
import com.aptoide.android.aptoidegames.theme.FixedColors
import com.aptoide.android.aptoidegames.theme.MatchCardShape
import com.aptoide.android.aptoidegames.theme.Palette
import com.aptoide.android.aptoidegames.theme.RewardBadgeShape
import com.aptoide.android.aptoidegames.theme.SponsoredResultShape
import java.util.Locale

// A third of the card's width or so: the art is a strip above the name, not a second screen
private val MATCH_CARD_ART_HEIGHT = 120.dp

/**
 * The results of the match_first arm of [searchTop]: the dominant match on top as a card, the
 * sponsored result right below it as a compact row, then the other results as today. With no
 * dominant match, the sponsored row comes first and the results follow as the server sent
 * them.
 *
 * @param top the results with their match taken out: [rememberSearchTop].
 * @param onItemClick a result was clicked: the result and where it was.
 */
@Composable
internal fun MatchFirstSearchResultsView(
  results: SearchUiState.Results,
  top: SearchTop<App>,
  onItemClick: (App, SearchResultPlace) -> Unit,
  onItemInstallStarted: (App) -> Unit,
  sponsoredApp: RTBApp?,
  onLoadMore: () -> Unit,
  navigate: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  val dominant = top.dominant

  LazyColumn(
    state = rememberSearchResultsListState(results, onLoadMore),
    modifier = modifier.padding(start = 16.dp, end = 16.dp),
    contentPadding = PaddingValues(bottom = 72.dp),
  ) {
    if (dominant != null) {
      item(key = "dominant_match") {
        DominantMatchCard(
          app = dominant,
          onClick = { onItemClick(dominant, top.placeOfDominant()) },
          onInstallStarted = { onItemInstallStarted(dominant) },
        )
      }
    }
    if (sponsoredApp != null) {
      item(key = "sponsored") {
        SponsoredSearchResult(sponsoredApp = sponsoredApp, navigate = navigate) { onClick ->
          SearchSponsoredRow(
            rtbApp = sponsoredApp,
            onClick = onClick,
          )
        }
      }
    }
    itemsIndexed(items = top.rest) { index, app ->
      SearchResultItem(
        app = app,
        large = false,
        onClick = { onItemClick(app, top.placeOfRest(index)) },
        onInstallStarted = { onItemInstallStarted(app) },
      )
    }
    moreRowItem(
      row = moreRow(results.loadingMore, results.loadMoreFailed),
      onRetry = onLoadMore,
    )
  }
}

/**
 * These results with their dominant match taken out, for the text that was searched. Only
 * the first page of results decides the match: a page read later never moves the list under
 * the user's finger. The size of that page is kept for as long as these results are on
 * screen, and across going to an app and back; a new search starts anew, since the loading
 * in between takes this out of the screen.
 *
 * @param searchedText the text these results answer, not what is being typed over them.
 */
@Composable
internal fun rememberSearchTop(results: List<App>, searchedText: String): SearchTop<App> {
  val firstPage by rememberSaveable(searchedText) { mutableIntStateOf(results.size) }
  return remember(results, searchedText, firstPage) {
    results.searchTop(searchedText, firstPage) { it.asSearchCandidate() }
  }
}

/**
 * The result the user was looking for, as a card: a tag that says so, its art where the
 * brand shows it and the result has some, its icon, its name, who makes it, what is known of
 * it, and across the card the install button that the rows below have.
 *
 * @param facts what the card says of [app]: the result's own, except in a preview.
 */
@Composable
internal fun DominantMatchCard(
  app: App,
  onClick: () -> Unit,
  onInstallStarted: () -> Unit,
  modifier: Modifier = Modifier,
  facts: MatchCardFacts = app.matchCardFacts(),
) {
  Column(
    modifier = modifier
      .padding(top = 16.dp, bottom = 16.dp)
      .fillMaxWidth()
      .clip(MatchCardShape)
      .background(Palette.GreyDark)
      .clickable(onClick = onClick),
  ) {
    facts.art?.let {
      Box {
        AptoideFeatureGraphicImage(
          modifier = Modifier
            .fillMaxWidth()
            .height(MATCH_CARD_ART_HEIGHT),
          data = it,
          contentDescription = null,
        )
        BestMatchTag(modifier = Modifier.padding(8.dp))
      }
    }
    // The card keeps its margins when a download leaves it with no button to draw
    Column(modifier = Modifier.padding(12.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Box(contentAlignment = Alignment.TopEnd) {
          AppIconWProgress(
            app = app,
            contentDescription = null,
            modifier = Modifier.size(64.dp),
          )
          if (app.isAppCoins) {
            Image(
              imageVector = getBonusIconRight(
                iconColor = Palette.Primary,
                outlineColor = FixedColors.Dark,
                backgroundColor = Palette.Secondary
              ),
              contentDescription = null,
              modifier = Modifier.size(32.dp),
            )
          }
        }
        Column(
          modifier = Modifier
            .padding(start = 12.dp)
            .weight(1f),
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          // On the art when there is art, else above the name: said before the name either way
          if (facts.art == null) BestMatchTag()
          Text(
            text = app.name,
            style = AGTypography.InputsL,
            color = Palette.White,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
          )
          facts.developer?.let {
            Text(
              text = it,
              style = AGTypography.InputsXS,
              color = Palette.GreyLight,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
          MatchCardFactsLine(facts = facts)
        }
      }
      InstallViewShort(
        app = app,
        onInstallStarted = onInstallStarted,
        onNavigateToAppView = onClick.reportingCampaignClick(app),
        modifier = Modifier
          .padding(top = 12.dp)
          .fillMaxWidth(),
      )
    }
  }
}

/**
 * Says that the card is what was searched for. Its colours are the same in every theme and
 * over any art: it must read on a picture as on the card.
 */
@Composable
private fun BestMatchTag(modifier: Modifier = Modifier) {
  Text(
    text = stringResource(R.string.search_best_match_label),
    modifier = modifier
      .clip(RewardBadgeShape)
      .background(FixedColors.Dark)
      .padding(horizontal = 8.dp, vertical = 4.dp),
    style = AGTypography.InputsXS,
    color = FixedColors.White,
    maxLines = 1,
    overflow = TextOverflow.Ellipsis,
  )
}

// A fact that does not fit beside the others goes to the next line: large fonts, long words
@Composable
private fun MatchCardFactsLine(facts: MatchCardFacts) {
  FlowRow(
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
            .size(12.dp),
        )
        Text(
          text = String.format(Locale.US, "%.1f", it),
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
  }
}

/**
 * The sponsored result as a row of the list: 64 dp or what its text needs, outlined, labelled
 * as sponsored. Its button is a label, as on today's banner: it installs nothing, and the
 * whole row opens what the banner opens. A screen reader hears one button, "Sponsored" and
 * the name, with no promise of an install.
 */
@Composable
internal fun SearchSponsoredRow(
  rtbApp: RTBApp,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val app = rtbApp.app
  val sponsored = stringResource(R.string.search_sponsored_label)
  Box(
    modifier = modifier
      .fillMaxWidth()
      .heightIn(min = 64.dp)
      .clip(SponsoredResultShape)
      .border(width = 1.dp, color = Palette.GreyDark, shape = SponsoredResultShape)
      .clearAndSetSemantics {
        contentDescription = "$sponsored, ${app.name}"
        role = Role.Button
        onClick(label = null) {
          onClick()
          true
        }
      },
    contentAlignment = Alignment.Center,
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 12.dp, vertical = 8.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Box(contentAlignment = Alignment.TopEnd) {
        AptoideAsyncImage(
          modifier = Modifier.size(40.dp),
          data = app.icon,
          contentDescription = null,
        )
        if (app.isAppCoins) {
          Image(
            imageVector = getBonusIconRight(
              iconColor = Palette.Primary,
              outlineColor = FixedColors.Dark,
              backgroundColor = Palette.Secondary
            ),
            contentDescription = null,
            modifier = Modifier.size(20.dp),
          )
        }
      }
      Column(
        modifier = Modifier
          .padding(horizontal = 12.dp)
          .weight(1f),
      ) {
        Text(
          text = sponsored,
          style = AGTypography.InputsXXS,
          color = Palette.GreyLight,
          maxLines = 1,
        )
        Text(
          text = app.name,
          style = AGTypography.DescriptionGames,
          color = Palette.White,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )
      }
      PrimarySmallButton(
        onClick = onClick,
        title = stringResource(R.string.search_sponsored_install),
      )
    }
    // The whole row is the one thing to tap, its button included
    Box(
      modifier = Modifier
        .matchParentSize()
        .clickable(onClick = onClick)
    )
  }
}

@PreviewAll
@Composable
private fun DominantMatchCardPreview() {
  AptoideTheme(darkTheme = isSystemInDarkTheme()) {
    DominantMatchCard(app = randomApp, onClick = {}, onInstallStarted = {})
  }
}

@PreviewAll
@Composable
private fun DominantMatchCardBarePreview() {
  AptoideTheme(darkTheme = isSystemInDarkTheme()) {
    DominantMatchCard(
      app = randomApp,
      onClick = {},
      onInstallStarted = {},
      facts = MatchCardFacts(null, null, null, false, null, null),
    )
  }
}

@PreviewAll
@Composable
private fun SearchSponsoredRowPreview() {
  AptoideTheme(darkTheme = isSystemInDarkTheme()) {
    SearchSponsoredRow(rtbApp = randomRTBApp, onClick = {})
  }
}
