package com.aptoide.android.aptoidegames.feature_apps.presentation

import android.view.accessibility.AccessibilityManager
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CollectionInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.collectionInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import cm.aptoide.pt.aptoide_ui.textformatter.TextFormatter
import cm.aptoide.pt.download_view.presentation.DownloadUiState
import cm.aptoide.pt.download_view.presentation.rememberDownloadState
import cm.aptoide.pt.extensions.PreviewDark
import cm.aptoide.pt.extensions.PreviewLight
import cm.aptoide.pt.feature_apps.data.App
import cm.aptoide.pt.feature_apps.presentation.AppsListUiState
import cm.aptoide.pt.feature_apps.presentation.previewAppsListIdleState
import cm.aptoide.pt.feature_apps.presentation.rememberAppsByTag
import cm.aptoide.pt.feature_home.domain.Bundle
import com.aptoide.android.aptoidegames.AptoideFeatureGraphicImage
import com.aptoide.android.aptoidegames.R
import com.aptoide.android.aptoidegames.analytics.presentation.AnalyticsContext
import com.aptoide.android.aptoidegames.analytics.presentation.OverrideAnalyticsContext
import com.aptoide.android.aptoidegames.analytics.presentation.SwipeListener
import com.aptoide.android.aptoidegames.analytics.presentation.withItemPosition
import com.aptoide.android.aptoidegames.appview.buildAppViewRoute
import com.aptoide.android.aptoidegames.drawables.icons.getBonusIconRight
import com.aptoide.android.aptoidegames.drawables.icons.getRatingStar
import com.aptoide.android.aptoidegames.home.BundleHeader
import com.aptoide.android.aptoidegames.home.LoadingBundleView
import com.aptoide.android.aptoidegames.home.getSeeMoreRouteNavigation
import com.aptoide.android.aptoidegames.home.rememberHomeAnalytics
import com.aptoide.android.aptoidegames.installer.presentation.AppIconWProgress
import com.aptoide.android.aptoidegames.installer.presentation.InstallViewShort
import com.aptoide.android.aptoidegames.installer.presentation.ProgressText
import com.aptoide.android.aptoidegames.installer.presentation.reportingCampaignClick
import com.aptoide.android.aptoidegames.theme.AGTypography
import com.aptoide.android.aptoidegames.theme.AptoideTheme
import com.aptoide.android.aptoidegames.theme.FixedColors
import com.aptoide.android.aptoidegames.theme.Palette
import kotlin.math.abs
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * The highlight arm of the Editor's Choice row (APT-323): the same header as today's carousel,
 * one pick at a time with its art, icon, facts and install button, and under it a strip with
 * the icon of every pick. The highlight changes by itself every few seconds until the user
 * touches the row; after that it stays where the user left it for as long as the home lives.
 *
 * Loading, empty and failed lists look as they do in today's carousel.
 */
@Composable
fun EditorsChoiceHighlightBundle(
  bundle: Bundle,
  navigate: (String) -> Unit,
  modifier: Modifier = Modifier,
  spaceBy: Int = 0,
) {
  val (uiState, _) = rememberAppsByTag(bundle.tag, bundle.timestamp)
  val state = viewModel<EditorsChoiceHighlightState>(key = "editorsChoiceHighlight/${bundle.tag}")
  val shown = state.shown
  val stopped = state.stopped
  // Stable, so that what listens for touches is not restarted by every recomposition
  val onShown = remember(state) { { pick: Int -> state.shown = pick } }
  val onStop = remember(state) { { state.stopped = true } }

  Column(modifier = modifier) {
    when (uiState) {
      is AppsListUiState.Idle -> if (uiState.apps.isNotEmpty()) {
        BundleHeader(
          title = bundle.title,
          icon = bundle.bundleIcon,
          hasMoreAction = bundle.hasAppsListMoreAction,
          onClick = getSeeMoreRouteNavigation(bundle = bundle, navigate = navigate),
          titleColor = Palette.White,
        )
        EditorsChoiceHighlightList(
          apps = uiState.apps,
          saved = shown,
          stopped = stopped,
          onShown = onShown,
          onStop = onStop,
          navigate = navigate,
        )
        Spacer(Modifier.size(spaceBy.dp))
      }

      AppsListUiState.Empty,
      AppsListUiState.Error,
      AppsListUiState.NoConnection,
        -> Unit

      AppsListUiState.Loading -> {
        LoadingBundleView(height = 184.dp)
        Spacer(Modifier.size(spaceBy.dp))
      }
    }
  }
}

/**
 * The pick shown and whether a touch stopped the turning, for as long as the home is kept:
 * through a rotation of the phone, another tab and a trip to an app's page. The home is drawn
 * anew after a rotation and what its rows saved with Compose is not given back to them, so
 * the two are kept here, as the row's list is.
 */
internal class EditorsChoiceHighlightState : ViewModel() {
  var shown by mutableIntStateOf(0)
  var stopped by mutableStateOf(false)
}

@Composable
private fun EditorsChoiceHighlightList(
  apps: List<App>,
  saved: Int,
  stopped: Boolean,
  onShown: (Int) -> Unit,
  onStop: () -> Unit,
  navigate: (String) -> Unit,
) {
  val analyticsContext = AnalyticsContext.current
  val bundleAnalytics = rememberBundleAnalytics()
  val homeAnalytics = rememberHomeAnalytics()
  val scope = rememberCoroutineScope()
  val count = apps.size

  val pagerState = rememberPagerState(
    initialPage = shownEditorsChoicePick(saved = saved, count = count),
    pageCount = { count },
  )
  val currentOnShown by rememberUpdatedState(onShown)
  LaunchedEffect(pagerState) {
    snapshotFlow { pagerState.settledPage }.collect { currentOnShown(it) }
  }

  // A drag of the pager is a touch: the highlight stays where the user leaves it
  val dragged by pagerState.interactionSource.collectIsDraggedAsState()
  LaunchedEffect(dragged) {
    if (dragged) onStop()
  }

  // One step at a time, restarted by every change of pick, and only while the home is on
  // screen and nobody holds the pager
  val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateFlow.collectAsState()
  val resumed = lifecycleState.isAtLeast(Lifecycle.State.RESUMED)
  // Who has the screen read to them picks by themselves: nothing changes under their finger
  val context = LocalContext.current
  val screenRead = remember(context, resumed) {
    context.getSystemService(AccessibilityManager::class.java)?.isTouchExplorationEnabled == true
  }
  val settled = pagerState.settledPage
  LaunchedEffect(settled, count, stopped, resumed, dragged, screenRead) {
    if (!resumed || dragged) return@LaunchedEffect
    val next = nextEditorsChoicePick(
      shown = settled,
      count = count,
      stopped = stopped || screenRead,
    )
    if (next == settled) return@LaunchedEffect
    delay(EDITORS_CHOICE_ROTATION_MILLIS)
    // In the row's scope, not this effect's: a touch during the change stops the next change
    // and lets this one end on its pick
    scope.launch {
      pagerState.animateScrollToPage(page = next, animationSpec = tween(durationMillis = 500))
    }
  }
  // A change cut short, by leaving the home half-way through it, ends on a pick and never
  // between two. The way back to the pick runs on its own: a touch that cuts it short ends
  // that one and not the watch, which goes on for the next
  LaunchedEffect(pagerState) {
    snapshotFlow { pagerState.isScrollInProgress }.collect { scrolling ->
      if (!scrolling && abs(pagerState.currentPageOffsetFraction) > SETTLED_FRACTION) {
        scope.launch { pagerState.animateScrollToPage(pagerState.currentPage) }
      }
    }
  }

  SwipeListener(interactionSource = pagerState.interactionSource)
  HorizontalPager(
    state = pagerState,
    contentPadding = PaddingValues(horizontal = 16.dp),
    pageSpacing = 16.dp,
    beyondViewportPageCount = 1,
    modifier = Modifier
      .fillMaxWidth()
      .semantics { collectionInfo = CollectionInfo(1, count) },
  ) { index ->
    val app = apps[index]
    // What is installed from this page reports the pick's place, as the app page does
    OverrideAnalyticsContext(
      transform = { it.copy(itemPosition = index) },
      navigate = navigate,
    ) { _ ->
      val onClick = {
        onStop()
        bundleAnalytics.sendAppPromoClick(
          app = app,
          analyticsContext = analyticsContext.copy(itemPosition = index)
        )
        navigate(buildAppViewRoute(app).withItemPosition(index))
      }
      EditorsChoiceHighlightCard(
        app = app,
        onClick = onClick,
        onButtonTouched = onStop,
      )
    }
  }

  if (showsEditorsChoiceStrip(count)) {
    EditorsChoiceStrip(
      apps = apps,
      selected = pagerState.currentPage,
      onPick = { index ->
        onStop()
        // The pick a change is on its way to counts as picked: a second tap on it is no pick
        if (index != pagerState.targetPage) {
          homeAnalytics.sendEditorsChoiceStripClick(
            position = index,
            analyticsContext = analyticsContext,
          )
          scope.launch {
            pagerState.animateScrollToPage(page = index, animationSpec = tween(500))
          }
        }
      },
      modifier = Modifier.padding(top = 16.dp),
    )
  }
}

/** One pick: its art, and under it its icon, name, facts and install button. */
@Composable
private fun EditorsChoiceHighlightCard(
  app: App,
  onClick: () -> Unit,
  onButtonTouched: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier = modifier
      .fillMaxWidth()
      .semantics(mergeDescendants = true) {
        contentDescription = app.name
      }
      .clickable(onClick = onClick)
  ) {
    AptoideFeatureGraphicImage(
      modifier = Modifier
        .fillMaxWidth()
        .aspectRatio(328f / 160f),
      data = app.featureGraphic,
      contentDescription = null,
    )
    Row(
      modifier = Modifier.padding(top = 8.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Box(contentAlignment = Alignment.TopEnd) {
        AppIconWProgress(
          app = app,
          contentDescription = null,
          modifier = Modifier.size(56.dp),
        )
        if (app.isAppCoins) {
          AppCoinsGift(modifier = Modifier.size(28.dp))
        }
      }
      Column(
        modifier = Modifier
          .padding(horizontal = 8.dp)
          .weight(1f),
      ) {
        Text(
          text = app.name,
          modifier = Modifier.clearAndSetSemantics {},
          color = Palette.White,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          style = AGTypography.DescriptionGames,
        )
        EditorsChoiceFactsOrProgress(app = app)
      }
      Box(modifier = Modifier.touchedBy(onButtonTouched)) {
        InstallViewShort(app = app, onNavigateToAppView = onClick.reportingCampaignClick(app))
      }
    }
  }
}

/**
 * The line under the name: the facts while nothing happens to the app, and, as today's rows
 * do, the progress while it is downloaded, installed or removed.
 */
@Composable
private fun EditorsChoiceFactsOrProgress(app: App) {
  when (rememberDownloadState(app = app)) {
    is DownloadUiState.Waiting,
    is DownloadUiState.Downloading,
    is DownloadUiState.ReadyToInstall,
    is DownloadUiState.Installing,
    is DownloadUiState.Uninstalling,
    is DownloadUiState.Error,
      -> ProgressText(app = app, showVersionName = false)

    else -> EditorsChoiceFactsLine(facts = editorsChoiceFacts(app))
  }
}

/** Rating, size and bonus, joined by " · ". One line, empty when there is nothing to say. */
@Composable
private fun EditorsChoiceFactsLine(facts: List<EditorsChoiceFact>) {
  val bonus = stringResource(R.string.bonus_tag_percentage, BONUS_PERCENT)
  val bonusColor = Palette.SecondaryAccentText
  val text = buildAnnotatedString {
    facts.forEachIndexed { index, fact ->
      if (index > 0) append(FACTS_SEPARATOR)
      when (fact) {
        is EditorsChoiceFact.Rating -> {
          appendInlineContent(STAR_ID, "★")
          append(" ")
          append(
            if (fact.average == 0.0) "--" else TextFormatter.formatDecimal(fact.average)
          )
        }

        is EditorsChoiceFact.Size -> append(TextFormatter.formatBytes(fact.bytes))
        EditorsChoiceFact.Bonus -> withStyle(SpanStyle(color = bonusColor)) { append(bonus) }
      }
    }
  }
  val starColor = Palette.GreyLight
  val inline = mapOf(
    STAR_ID to InlineTextContent(
      Placeholder(1.em, 1.em, PlaceholderVerticalAlign.TextCenter)
    ) {
      Image(
        imageVector = getRatingStar(starColor),
        contentDescription = null,
        modifier = Modifier.fillMaxSize(),
      )
    }
  )
  Text(
    text = text,
    inlineContent = inline,
    style = AGTypography.InputsS,
    color = Palette.GreyLight,
    maxLines = 1,
    overflow = TextOverflow.Ellipsis,
  )
}

/**
 * The icons of every pick, in order. The highlighted one is outlined; a tap on another makes
 * it the highlight. The strip follows the highlight so that its icon is always in view.
 */
@Composable
private fun EditorsChoiceStrip(
  apps: List<App>,
  selected: Int,
  onPick: (Int) -> Unit,
  modifier: Modifier = Modifier,
) {
  val listState = rememberLazyListState()
  LaunchedEffect(selected) {
    val visible = listState.layoutInfo.let { info ->
      info.visibleItemsInfo.find { it.index == selected }?.let {
        it.offset >= info.viewportStartOffset &&
          it.offset + it.size <= info.viewportEndOffset - info.afterContentPadding
      }
    }
    if (visible != true) listState.animateScrollToItem(selected)
  }
  LazyRow(
    state = listState,
    modifier = modifier
      .fillMaxWidth()
      .selectableGroup(),
    contentPadding = PaddingValues(horizontal = 16.dp),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    itemsIndexed(apps) { index, app ->
      EditorsChoiceStripIcon(
        app = app,
        selected = index == selected,
        onClick = { onPick(index) },
      )
    }
  }
}

@Composable
private fun EditorsChoiceStripIcon(
  app: App,
  selected: Boolean,
  onClick: () -> Unit,
) {
  Box(
    modifier = Modifier
      .size(48.dp)
      .selectable(selected = selected, role = Role.Tab, onClick = onClick)
      .semantics(mergeDescendants = true) { contentDescription = app.name },
    contentAlignment = Alignment.TopEnd,
  ) {
    AppIconWProgress(
      app = app,
      contentDescription = null,
      modifier = Modifier.fillMaxSize(),
    )
    if (selected) {
      Box(
        modifier = Modifier
          .matchParentSize()
          .border(width = 2.dp, color = Palette.Primary, shape = StripIconShape)
      )
    }
    if (app.isAppCoins) {
      AppCoinsGift(modifier = Modifier.size(24.dp))
    }
  }
}

@Composable
private fun AppCoinsGift(modifier: Modifier) {
  Image(
    imageVector = getBonusIconRight(
      iconColor = Palette.Primary,
      outlineColor = FixedColors.Dark,
      backgroundColor = Palette.Secondary
    ),
    contentDescription = null,
    modifier = modifier,
  )
}

/** Calls [onTouched] on a tap inside, without taking the tap from what is drawn there. */
private fun Modifier.touchedBy(onTouched: () -> Unit): Modifier = pointerInput(onTouched) {
  awaitEachGesture {
    awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
    if (waitForUpOrCancellation(pass = PointerEventPass.Initial) != null) onTouched()
  }
}

private const val STAR_ID = "star"

// How far from a pick the pager may rest and still be on it
private const val SETTLED_FRACTION = 0.001f
private const val FACTS_SEPARATOR = " · "

@PreviewDark
@Composable
private fun EditorsChoiceHighlightDarkPreview() {
  AptoideTheme {
    EditorsChoiceHighlightList(
      apps = previewAppsListIdleState.apps,
      saved = 0,
      stopped = true,
      onShown = {},
      onStop = {},
      navigate = {},
    )
  }
}

@PreviewLight
@Composable
private fun EditorsChoiceHighlightLightPreview() {
  AptoideTheme(darkTheme = false) {
    EditorsChoiceHighlightList(
      apps = previewAppsListIdleState.apps,
      saved = 1,
      stopped = true,
      onShown = {},
      onStop = {},
      navigate = {},
    )
  }
}

@PreviewDark
@Composable
private fun EditorsChoiceFactsLinePreview() {
  AptoideTheme {
    Column {
      EditorsChoiceFactsLine(
        facts = listOf(
          EditorsChoiceFact.Rating(4.2),
          EditorsChoiceFact.Size(148_000_000),
          EditorsChoiceFact.Bonus,
        )
      )
      EditorsChoiceFactsLine(facts = emptyList())
    }
  }
}
