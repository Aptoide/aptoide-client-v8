package com.aptoide.android.aptoidegames.search.presentation

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import cm.aptoide.pt.extensions.PreviewAll
import cm.aptoide.pt.extensions.runPreviewable
import cm.aptoide.pt.feature_apps.data.App
import cm.aptoide.pt.feature_apps.data.randomApp
import com.aptoide.android.aptoidegames.R
import com.aptoide.android.aptoidegames.analytics.presentation.AnalyticsContext
import com.aptoide.android.aptoidegames.analytics.presentation.OverrideAnalyticsBundleMeta
import com.aptoide.android.aptoidegames.analytics.presentation.OverrideAnalyticsContext
import com.aptoide.android.aptoidegames.drawables.icons.getBonusIconRight
import com.aptoide.android.aptoidegames.feature_apps.presentation.rememberBundleAnalytics
import com.aptoide.android.aptoidegames.gamegenie.presentation.composables.AskGameGenieEntry
import com.aptoide.android.aptoidegames.installer.presentation.AppIconWProgress
import com.aptoide.android.aptoidegames.installer.presentation.InstallViewShort
import com.aptoide.android.aptoidegames.installer.presentation.ProgressText
import com.aptoide.android.aptoidegames.installer.presentation.reportingCampaignClick
import com.aptoide.android.aptoidegames.mmp.WithUTM
import com.aptoide.android.aptoidegames.search.SearchType
import com.aptoide.android.aptoidegames.theme.AGTypography
import com.aptoide.android.aptoidegames.theme.AptoideTheme
import com.aptoide.android.aptoidegames.theme.FixedColors
import com.aptoide.android.aptoidegames.theme.Palette

/**
 * The screen shown while a search is typed, in the arm with apps: the first apps the search
 * finds for what is typed, to install from where they are, then GameGenie and today's
 * suggested and popular search terms. One list, as today's is.
 *
 * @param typed what the search field holds.
 * @param navigate the navigation of the slot it is drawn in: everything opened from here goes
 *   through it.
 */
@Composable
internal fun SearchTypingView(
  typed: String,
  suggestions: List<String>,
  popularSearch: List<String>,
  onSelectSearchSuggestion: (String, SearchType, Int) -> Unit,
  navigate: (String) -> Unit,
  modifier: Modifier = Modifier,
  onAskGameGenie: (() -> Unit)? = null,
) {
  val shown = rememberTypedApps(typed)

  // No keys: a list that follows its first row by key would keep it at the top when the apps
  // land above it, and they would land out of sight
  LazyColumn(modifier = modifier.fillMaxSize()) {
    if (shown.apps.isNotEmpty()) {
      item {
        TypedAppsBlock(shown = shown, typed = typed, navigate = navigate)
      }
    }
    onAskGameGenie?.let {
      item {
        AskGameGenieEntry(
          onClick = it,
          modifier = Modifier.padding(bottom = 8.dp),
        )
      }
    }
    autoCompleteSuggestionItems(
      suggestions = suggestions,
      popularSearch = popularSearch,
      onSelectSearchSuggestion = onSelectSearchSuggestion,
    )
  }
}

@Composable
private fun rememberTypedApps(typed: String): TypedApps = runPreviewable(
  preview = { TypedApps(foundFor = typed.trim(), apps = List(TYPED_APPS_MAX) { randomApp }) },
  real = {
    val viewModel = hiltViewModel<TypedAppsViewModel>()
    // Read before the screen says what it holds: the apps of another text, from before the
    // screen was left, are never drawn, not even for the frame it takes to say it
    val carriedOver = remember(viewModel) { viewModel.carriedOver(typed) }
    LaunchedEffect(viewModel, typed) { viewModel.onTyped(typed) }
    val shown by viewModel.shown.collectAsState()
    shown.shownFor(typed, carriedOver)
  }
)

/**
 * The apps found while typing, each a short line of the search results, with the part of its name
 * that shows the text they were found for marked. Under their own placement, each with its
 * place and with the search that found it: the text they were found for, which is not always
 * the one [typed] by now.
 */
@Composable
private fun TypedAppsBlock(
  shown: TypedApps,
  typed: String,
  navigate: (String) -> Unit,
) {
  val foundFor = shown.foundFor
  WithUTM(
    content = TYPED_APPS_UTM_CONTENT,
    term = foundFor,
    navigate = navigate,
  ) { navigateWithUtm ->
    OverrideAnalyticsBundleMeta(
      bundleMeta = TYPED_APPS_META,
      navigate = navigateWithUtm,
    ) { navigateNamed ->
      val analyticsContext = AnalyticsContext.current
      val bundleAnalytics = rememberBundleAnalytics()
      Column {
        SearchSuggestionHeader(title = stringResource(R.string.search_typing_apps_title))
        shown.apps.forEachIndexed { index, app ->
          key(app.packageName) {
            // An install from the button reports the app's place and the search that found it
            OverrideAnalyticsContext(
              transform = { it.forTypedApp(index, typed, foundFor) },
              navigate = navigateNamed,
            ) { navigateFromLine ->
              val openAppView = {
                openTypedApp(
                  app = app,
                  index = index,
                  typed = typed,
                  foundFor = foundFor,
                  analyticsContext = analyticsContext,
                  bundleAnalytics = bundleAnalytics,
                  navigate = navigateFromLine,
                )
              }
              TypedAppLine(
                app = app,
                name = markedName(app.name, foundFor, Palette.Primary),
                onClick = openAppView,
              ) {
                InstallViewShort(
                  app,
                  onNavigateToAppView = openAppView.reportingCampaignClick(app),
                )
              }
            }
          }
        }
      }
    }
  }
}

/**
 * A line of the apps found while typing: the line of the search results made shorter, so that
 * three of them leave the suggested searches in sight above the keyboard.
 */
@Composable
private fun TypedAppLine(
  app: App,
  name: AnnotatedString,
  onClick: () -> Unit,
  installButton: @Composable RowScope.() -> Unit,
) {
  Row(
    modifier = Modifier
      .clickable(onClick = onClick)
      .fillMaxWidth()
      .defaultMinSize(minHeight = 64.dp)
      .padding(horizontal = 16.dp, vertical = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Box(contentAlignment = Alignment.TopEnd) {
      AppIconWProgress(
        app = app,
        contentDescription = null,
        modifier = Modifier.size(48.dp),
      )
      if (app.isAppCoins) {
        Image(
          imageVector = getBonusIconRight(
            iconColor = Palette.Primary,
            outlineColor = FixedColors.Dark,
            backgroundColor = Palette.Secondary
          ),
          contentDescription = null,
          modifier = Modifier.size(24.dp),
        )
      }
    }
    Column(
      modifier = Modifier
        .padding(horizontal = 16.dp)
        .weight(1f),
    ) {
      Text(
        text = name,
        style = AGTypography.DescriptionGames,
        overflow = TextOverflow.Ellipsis,
        maxLines = 1,
        color = Palette.White
      )
      ProgressText(app = app)
    }
    installButton()
  }
}

/** [name] with the part of it that shows [typed] in [color]; as it is when it shows none. */
@Composable
private fun markedName(name: String, typed: String, color: Color): AnnotatedString =
  remember(name, typed, color) {
    buildAnnotatedString {
      append(name)
      typedRange(name, typed)?.let {
        addStyle(SpanStyle(color = color), start = it.first, end = it.last + 1)
      }
    }
  }

@PreviewAll
@Composable
private fun SearchTypingViewPreview() {
  AptoideTheme {
    SearchTypingView(
      typed = "mob",
      suggestions = listOf("mobile legends", "mobile games offline"),
      popularSearch = listOf("Roblox", "Free Fire MAX"),
      onSelectSearchSuggestion = { _, _, _ -> },
      navigate = {},
      onAskGameGenie = {},
    )
  }
}

@PreviewAll
@Composable
private fun TypedAppNamePreview() {
  AptoideTheme {
    Text(text = markedName("Mobile Legends: Bang Bang", "mob", Palette.Primary))
  }
}
