package com.aptoide.android.aptoidegames.home

import android.net.Uri.encode
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import cm.aptoide.pt.extensions.PreviewAll
import cm.aptoide.pt.feature_apps.data.App
import cm.aptoide.pt.feature_apps.data.randomApp
import cm.aptoide.pt.feature_apps.presentation.AppsListUiState
import cm.aptoide.pt.feature_campaigns.toAptoideMMPCampaign
import cm.aptoide.pt.feature_home.domain.Bundle
import cm.aptoide.pt.feature_home.domain.Type
import com.aptoide.android.aptoidegames.R
import com.aptoide.android.aptoidegames.analytics.presentation.AnalyticsContext
import com.aptoide.android.aptoidegames.analytics.presentation.OverrideAnalyticsBundleMeta
import com.aptoide.android.aptoidegames.analytics.presentation.rememberGeneralAnalytics
import com.aptoide.android.aptoidegames.analytics.presentation.withBundleMeta
import com.aptoide.android.aptoidegames.analytics.presentation.withItemPosition
import com.aptoide.android.aptoidegames.appview.buildAppViewRoute
import com.aptoide.android.aptoidegames.design_system.SelectableChips
import com.aptoide.android.aptoidegames.error_views.RetryButton
import com.aptoide.android.aptoidegames.error_views.errorContentColor
import com.aptoide.android.aptoidegames.experiments.ExperimentSlot
import com.aptoide.android.aptoidegames.experiments.homeGenres
import com.aptoide.android.aptoidegames.feature_apps.presentation.AppItem
import com.aptoide.android.aptoidegames.feature_apps.presentation.buildSeeMoreRoute
import com.aptoide.android.aptoidegames.feature_apps.presentation.rememberBundleAnalytics
import com.aptoide.android.aptoidegames.feature_apps.presentation.rememberBundleAppsAndReload
import com.aptoide.android.aptoidegames.home.analytics.meta
import com.aptoide.android.aptoidegames.installer.presentation.InstallViewShort
import com.aptoide.android.aptoidegames.mmp.UTMContext
import com.aptoide.android.aptoidegames.mmp.WithUTM
import com.aptoide.android.aptoidegames.mmp.getBundleHomeUTMInfo
import com.aptoide.android.aptoidegames.theme.AGTypography
import com.aptoide.android.aptoidegames.theme.AptoideTheme
import kotlinx.coroutines.launch

// A line of the See All list (AppItem): 64 dp of icon and 16 dp above and below
private val GENRE_APP_HEIGHT = 96.dp
private val GENRE_APPS_HEIGHT = GENRE_APP_HEIGHT * GENRE_APPS

/**
 * A genre row of a home that has the genres experiment, in the slot of [homeGenres]: the row
 * as today in every arm, so that it is there while the arm is read, and what is installed from
 * it names the arm once it is.
 *
 * @param row draws the row with the navigation and the modifier it is given.
 */
@Composable
internal fun GenreRowSlot(
  navigate: (String) -> Unit,
  row: @Composable (navigate: (String) -> Unit, modifier: Modifier) -> Unit,
) = ExperimentSlot(
  experiment = homeGenres,
  surface = GENRES_SURFACE,
  navigate = navigate,
  placeholder = { row(navigate, Modifier) },
) { _, navigateTo, seen ->
  // A genre row is drawn only in a home of today's rows: whatever the arm, it is the row
  row(navigateTo, seen)
}

/**
 * The module of the selector arm of [homeGenres], in its slot: drawn only in a home the arm
 * has already grouped.
 */
@Composable
internal fun GenreSelectorSlot(
  genres: List<Bundle>,
  navigate: (String) -> Unit,
) = ExperimentSlot(
  experiment = homeGenres,
  surface = GENRES_SURFACE,
  navigate = navigate,
) { _, navigateTo, seen ->
  GenreSelectorView(genres = genres, navigate = navigateTo, seen = seen)
}

/**
 * One module for the genre rows of the home: a chip per genre and three apps of the chosen
 * one. All that is tapped or installed from it is told as coming from the chosen genre's row,
 * with its tag and its UTM, as a tap on that row is.
 *
 * @param seen goes on the module while it reads the chosen genre's apps and once it shows them,
 *   and not when it has none or cannot read them: the states in which a genre row counts.
 */
@Composable
internal fun GenreSelectorView(
  genres: List<Bundle>,
  navigate: (String) -> Unit,
  modifier: Modifier = Modifier,
  seen: Modifier = Modifier,
) {
  var chosen by rememberSaveable { mutableStateOf<String?>(null) }
  val selected = genres.selectedGenre(chosen)
  val homeAnalytics = rememberHomeAnalytics()

  Column(modifier = modifier.fillMaxWidth()) {
    WithUTM(
      utmInfo = getBundleHomeUTMInfo(selected.tag, selected.type),
      navigate = navigate,
    ) { navigateWithUtm ->
      OverrideAnalyticsBundleMeta(selected.meta, navigateWithUtm) { navigateTo ->
        val analyticsContext = AnalyticsContext.current
        val (apps, reload) = rememberBundleAppsAndReload(selected)
        GenreSelectorContent(
          genres = genres,
          selected = selected,
          apps = apps,
          onRetry = reload,
          seen = seen,
          onSelect = { position, genre ->
            val key = genre.genreKey()
            if (key != null && genre.tag != selected.tag) {
              homeAnalytics.sendGenreChipClick(
                genre = key,
                row = genre.meta,
                position = position,
                analyticsContext = analyticsContext,
              )
              chosen = key
            }
          },
          navigate = navigateTo,
        )
      }
    }
    // With the 16 dp under the last app, the 32 dp every row leaves before the next
    Spacer(Modifier.size(16.dp))
  }
}

@Composable
private fun GenreSelectorContent(
  genres: List<Bundle>,
  selected: Bundle,
  apps: AppsListUiState,
  onSelect: (Int, Bundle) -> Unit,
  navigate: (String) -> Unit,
  modifier: Modifier = Modifier,
  seen: Modifier = Modifier,
  onRetry: () -> Unit = {},
) {
  Column(modifier = if (apps.countsAsSeen()) modifier.then(seen) else modifier) {
    val selectedName = genreTitle(selected)
    val seeAllTag = selected.genreSeeAllTag()
    BundleHeader(
      title = stringResource(R.string.home_genres_title),
      icon = null,
      hasMoreAction = seeAllTag != null,
      onClick = rememberGenreSeeAll(
        row = selected,
        seeAllTag = seeAllTag.orEmpty(),
        title = selectedName,
        navigate = navigate,
      ),
    )
    GenreChips(genres = genres, selected = selected, onSelect = onSelect)
    // As tall as three lines whatever it holds, and as the tallest apps it has shown, which a
    // large text makes taller than that: choosing a genre moves nothing below
    var tallest by remember { mutableIntStateOf(0) }
    val shownHeight = with(LocalDensity.current) { tallest.toDp() }
    Box(
      modifier = Modifier
        .fillMaxWidth()
        .heightIn(min = maxOf(GENRE_APPS_HEIGHT, shownHeight))
        .onSizeChanged { if (it.height > tallest) tallest = it.height }
    ) {
      when (apps) {
        is AppsListUiState.Idle -> GenreApps(
          apps = apps.apps.take(GENRE_APPS),
          navigate = navigate,
        )

        AppsListUiState.Loading -> LoadingBundleView(height = GENRE_APPS_HEIGHT)

        // A genre with no app: nothing, in the space the apps would take
        AppsListUiState.Empty -> Unit

        AppsListUiState.Error -> GenreAppsUnread(
          message = stringResource(R.string.error_message_generic_title),
          onRetry = onRetry,
        )

        AppsListUiState.NoConnection -> {
          val generalAnalytics = rememberGeneralAnalytics()
          GenreAppsUnread(
            message = stringResource(R.string.error_message_no_internet_title),
            onRetry = {
              generalAnalytics.sendNoNetworkRetry()
              onRetry()
            },
          )
        }
      }
    }
  }
}

// The apps of the chosen genre could not be read: why, and the way to try again, in the space
// they would take. The chips stay, so another genre can be chosen instead
@Composable
private fun GenreAppsUnread(
  message: String,
  onRetry: () -> Unit,
) {
  Column(
    modifier = Modifier
      .fillMaxWidth()
      .height(GENRE_APPS_HEIGHT)
      .padding(horizontal = 16.dp),
    verticalArrangement = Arrangement.Center,
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    Text(
      text = message,
      style = AGTypography.DescriptionGames,
      color = errorContentColor(),
      textAlign = TextAlign.Center,
    )
    Spacer(Modifier.size(16.dp))
    RetryButton(onClick = onRetry)
  }
}

@Composable
private fun GenreChips(
  genres: List<Bundle>,
  selected: Bundle,
  onSelect: (Int, Bundle) -> Unit,
) {
  val state = rememberLazyListState()
  val scope = rememberCoroutineScope()
  SelectableChips(
    options = genres,
    selected = selected,
    key = { it.tag },
    title = { genreTitle(it) },
    onSelect = { position, genre ->
      onSelect(position, genre)
      scope.launch { state.reveal(position) }
    },
    state = state,
  )
}

// Scrolls the chip at [index] whole into the row, when an edge cuts it
private suspend fun LazyListState.reveal(index: Int) {
  val info = layoutInfo
  val item = info.visibleItemsInfo.firstOrNull { it.index == index }
    ?: return animateScrollToItem(index)
  val delta = chipScrollDelta(
    start = item.offset,
    end = item.offset + item.size,
    visibleStart = 0,
    visibleEnd = info.viewportEndOffset - info.afterContentPadding,
  )
  if (delta != 0) animateScrollBy(delta.toFloat())
}

// The apps as the See All list draws them, the list "See All" opens
@Composable
private fun GenreApps(
  apps: List<App>,
  navigate: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  val analyticsContext = AnalyticsContext.current
  val utmContext = UTMContext.current
  val bundleAnalytics = rememberBundleAnalytics()

  Column(modifier = modifier.padding(horizontal = 16.dp)) {
    apps.forEachIndexed { index, app ->
      key(app.packageName) {
        val onClick = {
          app.campaigns?.toAptoideMMPCampaign()?.sendClickEvent(utmContext)
          bundleAnalytics.sendAppPromoClick(
            app = app,
            analyticsContext = analyticsContext.copy(itemPosition = index)
          )
          navigate(
            buildAppViewRoute(
              appSource = app,
              utmCampaign = app.campaigns?.campaignId,
            )
              .withItemPosition(index)
          )
        }
        AppItem(
          app = app,
          onClick = onClick,
        ) {
          InstallViewShort(app, onNavigateToAppView = onClick)
        }
      }
    }
  }
}

/**
 * Opens the whole list of [row], as "See All" of a row does: the screen reads the list kept
 * under [seeAllTag] (see [genreSeeAllTag]). It is told as a "See All" of the row.
 */
@Composable
private fun rememberGenreSeeAll(
  row: Bundle,
  seeAllTag: String,
  title: String,
  navigate: (String) -> Unit,
): () -> Unit {
  val analyticsContext = AnalyticsContext.current
  val bundleAnalytics = rememberBundleAnalytics()
  return {
    bundleAnalytics.sendSeeAllClick(analyticsContext)
    navigate(
      buildSeeMoreRoute(encode(title), seeAllTag)
        .withBundleMeta(row.meta.copy(tag = "${row.tag}$MORE_SUFFIX"))
    )
  }
}

@Composable
private fun genreTitle(genre: Bundle): String =
  when (val name = genreName(genre.genreKey().orEmpty())) {
    is GenreName.Known -> stringResource(name.res)
    is GenreName.Made -> name.name
  }

private const val MORE_SUFFIX = "-more"

@PreviewAll
@Composable
private fun GenreSelectorPreview() {
  val genres = listOf("action", "rpg", "strategy", "casual", "tower-defense").map {
    Bundle(title = it, actions = emptyList(), type = Type.APP_GRID, tag = "apps-group-$it-games")
  }
  AptoideTheme {
    Column {
      GenreSelectorContent(
        genres = genres,
        selected = genres[1],
        apps = AppsListUiState.Idle(List(GENRE_APPS) { randomApp }),
        onSelect = { _, _ -> },
        navigate = {},
      )
    }
  }
}

@PreviewAll
@Composable
private fun GenreSelectorLoadingPreview() {
  val genres = listOf("simulation", "horror", "anime-inspired").map {
    Bundle(title = it, actions = emptyList(), type = Type.APP_GRID, tag = "apps-group-$it-games")
  }
  AptoideTheme {
    Column {
      GenreSelectorContent(
        genres = genres,
        selected = genres[0],
        apps = AppsListUiState.Loading,
        onSelect = { _, _ -> },
        navigate = {},
      )
    }
  }
}
