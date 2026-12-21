package com.aptoide.android.aptoidegames.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CollectionInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.collectionInfo
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import cm.aptoide.pt.extensions.PreviewAll
import cm.aptoide.pt.feature_apps.data.MyGamesApp
import com.aptoide.android.aptoidegames.AptoideAsyncImage
import com.aptoide.android.aptoidegames.analytics.presentation.AnalyticsContext
import com.aptoide.android.aptoidegames.analytics.presentation.SwipeListener
import com.aptoide.android.aptoidegames.experiments.ExperimentSlot
import com.aptoide.android.aptoidegames.experiments.homeMyGames
import com.aptoide.android.aptoidegames.feature_apps.presentation.MyGamesBundleUiState
import com.aptoide.android.aptoidegames.feature_apps.presentation.buildSeeAllMyGamesRoute
import com.aptoide.android.aptoidegames.feature_apps.presentation.rememberAppIconDrawable
import com.aptoide.android.aptoidegames.feature_apps.presentation.rememberBundleAnalytics
import com.aptoide.android.aptoidegames.feature_apps.presentation.rememberMyGamesBundleUIState
import com.aptoide.android.aptoidegames.gamegenie.analytics.GameGenieEntryPoint
import com.aptoide.android.aptoidegames.gamegenie.presentation.composables.GameGenieMyGamesEntry
import com.aptoide.android.aptoidegames.gamegenie.presentation.rememberAskGameGenie
import com.aptoide.android.aptoidegames.installer.analytics.rememberInstallAnalytics
import com.aptoide.android.aptoidegames.theme.AGTypography
import com.aptoide.android.aptoidegames.theme.AptoideTheme
import com.aptoide.android.aptoidegames.theme.Palette

/**
 * The My Games row in the slot of [homeMyGames]. [row] draws today's block when `strip` is
 * false: in control, for a user outside the test and while the arm is read, so nothing
 * disappears meanwhile.
 */
@Composable
internal fun MyGamesSlot(
  navigate: (String) -> Unit,
  row: @Composable (strip: Boolean, navigate: (String) -> Unit, modifier: Modifier) -> Unit,
) = ExperimentSlot(
  experiment = homeMyGames,
  surface = MY_GAMES_SURFACE,
  navigate = navigate,
  placeholder = { row(false, navigate, Modifier) },
) { arm, navigateTo, seen ->
  row(arm == MY_GAMES_STRIP, navigateTo, seen)
}

/**
 * The strip arm of the My Games row: the installed games as small icons under a one-line
 * header, in a band 96 dp high. The taps, routes and events are today's block's.
 *
 * [modifier] goes on a node that has a size in every state, so the row counts as seen in the
 * same states as today's block.
 */
@Composable
internal fun MyGamesStripBundle(
  title: String,
  icon: String?,
  navigate: (String) -> Unit,
  spaceBy: Int,
  modifier: Modifier = Modifier,
) {
  val analyticsContext = AnalyticsContext.current
  val bundleAnalytics = rememberBundleAnalytics()
  val installAnalytics = rememberInstallAnalytics()
  // Retry is not used: with no game installed the strip draws nothing to retry from
  val (uiState, _, openApp) = rememberMyGamesBundleUIState()
  val askGameGenie = rememberAskGameGenie(navigate)

  MyGamesStripContent(
    title = title,
    icon = icon,
    shows = stripShows(uiState),
    onSeeAllClick = {
      bundleAnalytics.sendSeeAllClick(analyticsContext)
      navigate(buildSeeAllMyGamesRoute(title))
    },
    onAppClick = { packageName ->
      installAnalytics.sendOpenClick(packageName, null, analyticsContext)
      openApp(packageName)
    },
    gameGenieEntry = askGameGenie?.let { ask ->
      { GameGenieMyGamesEntry(onClick = { ask(GameGenieEntryPoint.MY_GAMES, "") }) }
    },
    spaceBy = spaceBy,
    modifier = modifier,
  )
}

@Composable
internal fun MyGamesStripContent(
  title: String,
  icon: String?,
  shows: StripContent,
  onSeeAllClick: () -> Unit,
  onAppClick: (String) -> Unit,
  gameGenieEntry: (@Composable () -> Unit)?,
  spaceBy: Int,
  modifier: Modifier = Modifier,
) {
  when (shows) {
    // A user with no game is in the test in both arms: today's block shows them a 208 dp box,
    // the strip nothing. This node, one pixel high and with no colour, is what lets the strip
    // count them as seen where today's block does. No spacer: the rows around close up.
    StripContent.Hidden -> Spacer(
      modifier = modifier
        .fillMaxWidth()
        .height(with(LocalDensity.current) { 1.toDp() })
    )

    // The band's place is held, empty, so the rows below do not jump when the games arrive.
    // Where the build has the GameGenie line, the band grows by it then, as today's block does
    StripContent.Placeholder -> Column(modifier = modifier) {
      StripBand {
        Spacer(modifier = Modifier.height(MY_GAMES_STRIP_HEIGHT_DP.dp))
      }
      Spacer(modifier = Modifier.size(spaceBy.dp))
    }

    is StripContent.Band -> Column(modifier = modifier) {
      StripBand {
        Spacer(modifier = Modifier.height(MY_GAMES_STRIP_TOP_DP.dp))
        StripHeader(title = title, icon = icon, onSeeAllClick = onSeeAllClick)
        Spacer(modifier = Modifier.height(MY_GAMES_STRIP_GAP_DP.dp))
        StripIcons(games = shows.games, onAppClick = onAppClick)
        if (gameGenieEntry == null) {
          Spacer(modifier = Modifier.height(MY_GAMES_STRIP_BOTTOM_DP.dp))
        } else {
          // Today's block gives the line 12 dp above and 12 dp below
          Spacer(modifier = Modifier.height(GAME_GENIE_LINE_SPACE))
          gameGenieEntry()
          Spacer(modifier = Modifier.height(GAME_GENIE_LINE_SPACE))
        }
      }
      Spacer(modifier = Modifier.size(spaceBy.dp))
    }
  }
}

// Placed as today's block: 16 dp from the start, to the end edge, on the same grey
@Composable
private fun StripBand(content: @Composable () -> Unit) {
  Column(
    modifier = Modifier
      .padding(start = 16.dp)
      .fillMaxWidth()
      .background(Palette.GreyDark),
  ) {
    content()
  }
}

/**
 * The title and "See All" of today's header in a line 24 dp high. The texts are measured
 * whatever their height and centred on the line, so a large font overflows it rather than
 * being cut, and "See All" takes touches over the band's spacing above and below the line: a
 * node 48 dp high, of which the lowest 4 dp are over the icons and go to them.
 */
@Composable
private fun StripHeader(
  title: String,
  icon: String?,
  onSeeAllClick: () -> Unit,
) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .height(MY_GAMES_STRIP_HEADER_DP.dp)
      .padding(horizontal = 16.dp),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Row(
      modifier = Modifier
        .weight(1f, fill = false)
        .wrapContentHeight(unbounded = true)
        .semantics(mergeDescendants = true) { heading() },
      verticalAlignment = Alignment.CenterVertically,
    ) {
      icon?.let {
        AptoideAsyncImage(
          modifier = Modifier
            .padding(end = 8.dp)
            .size(24.dp),
          data = icon,
          contentDescription = null,
        )
      }
      Text(
        text = title,
        maxLines = 1,
        style = AGTypography.InputsL,
        color = Palette.White,
        overflow = TextOverflow.Ellipsis,
      )
    }
    SeeMoreView(
      modifier = Modifier
        .wrapContentHeight(unbounded = true)
        .heightIn(min = 48.dp)
        .widthIn(min = 48.dp),
      onClick = onSeeAllClick,
      iconColor = Palette.Primary,
    )
  }
}

// Today's list, its swipe events and its size for accessibility, with small icons and no names
@Composable
private fun StripIcons(
  games: List<MyGamesApp>,
  onAppClick: (String) -> Unit,
) {
  val localContext = LocalContext.current
  val lazyListState = rememberLazyListState()
  SwipeListener(interactionSource = lazyListState.interactionSource)
  LazyRow(
    modifier = Modifier
      .semantics { collectionInfo = CollectionInfo(1, games.size) }
      .fillMaxWidth()
      .height(MY_GAMES_STRIP_ICON_DP.dp),
    state = lazyListState,
    contentPadding = PaddingValues(horizontal = 16.dp),
    horizontalArrangement = Arrangement.spacedBy(MY_GAMES_STRIP_ICON_SPACING_DP.dp),
  ) {
    items(items = games, key = { it.packageName }) { game ->
      AptoideAsyncImage(
        modifier = Modifier
          .size(MY_GAMES_STRIP_ICON_DP.dp)
          .clickable(role = Role.Button) { onAppClick(game.packageName) },
        data = rememberAppIconDrawable(packageName = game.packageName, localContext),
        contentDescription = game.name,
      )
    }
  }
}

// The space today's block gives the GameGenie line, above and below it
private val GAME_GENIE_LINE_SPACE = 12.dp

@PreviewAll
@Composable
private fun MyGamesStripPreview() {
  AptoideTheme {
    Column {
      listOf(
        StripContent.Band(
          List(8) { MyGamesApp(name = "Game $it", packageName = "game.$it", versionName = null) }
        ),
        StripContent.Placeholder,
        StripContent.Hidden,
      ).forEach { shows ->
        MyGamesStripContent(
          title = "My Games",
          icon = "random",
          shows = shows,
          onSeeAllClick = {},
          onAppClick = {},
          gameGenieEntry = null,
          spaceBy = 32,
        )
      }
    }
  }
}
