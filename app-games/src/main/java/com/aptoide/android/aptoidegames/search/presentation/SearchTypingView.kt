package com.aptoide.android.aptoidegames.search.presentation

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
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
import com.aptoide.android.aptoidegames.feature_apps.presentation.AppItem
import com.aptoide.android.aptoidegames.feature_apps.presentation.rememberBundleAnalytics
import com.aptoide.android.aptoidegames.gamegenie.presentation.composables.AskGameGenieEntry
import com.aptoide.android.aptoidegames.installer.presentation.InstallViewShort
import com.aptoide.android.aptoidegames.installer.presentation.reportingCampaignClick
import com.aptoide.android.aptoidegames.mmp.WithUTM
import com.aptoide.android.aptoidegames.search.SearchType
import com.aptoide.android.aptoidegames.theme.AptoideTheme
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
  val apps = rememberTypedApps(typed)

  LazyColumn(modifier = modifier.fillMaxSize()) {
    if (apps.isNotEmpty()) {
      item(key = "typed_apps") {
        TypedApps(apps = apps, typed = typed, navigate = navigate)
      }
    }
    onAskGameGenie?.let {
      item(key = "ask_game_genie") {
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
private fun rememberTypedApps(typed: String): List<App> = runPreviewable(
  preview = { List(TYPED_APPS_MAX) { randomApp } },
  real = {
    val viewModel = hiltViewModel<TypedAppsViewModel>()
    LaunchedEffect(viewModel, typed) { viewModel.onTyped(typed) }
    DisposableEffect(viewModel) { onDispose { viewModel.onLeft() } }
    val apps by viewModel.apps.collectAsState()
    apps
  }
)

/**
 * The apps found for [typed], each a line of the search results, with the part of its name
 * that shows what is typed marked. Under their own placement, each with its place and with
 * the text typed as its search.
 */
@Composable
private fun TypedApps(
  apps: List<App>,
  typed: String,
  navigate: (String) -> Unit,
) {
  WithUTM(
    content = TYPED_APPS_UTM_CONTENT,
    term = typedAppSearchMeta(typed).searchKeyword,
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
        apps.forEachIndexed { index, app ->
          // An install from the button reports the app's place and the text typed
          OverrideAnalyticsContext(
            transform = { it.forTypedApp(index, typed) },
            navigate = navigateNamed,
          ) { navigateFromLine ->
            val openAppView = {
              openTypedApp(app, index, typed, analyticsContext, bundleAnalytics, navigateFromLine)
            }
            AppItem(
              modifier = Modifier.padding(horizontal = 16.dp),
              app = app,
              onClick = openAppView,
              title = markedName(app.name, typed, Palette.Primary),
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
