package com.aptoide.android.aptoidegames.ads.competitive.presentation

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import cm.aptoide.pt.feature_home.domain.BundleSource
import com.aptoide.android.aptoidegames.ads.competitive.CompetitiveAd
import com.aptoide.android.aptoidegames.ads.competitive.showsCompetitiveCard
import com.aptoide.android.aptoidegames.ads.competitive.utmInfo
import com.aptoide.android.aptoidegames.ads.native_ads.rememberHostResumed
import com.aptoide.android.aptoidegames.analytics.dto.BundleMeta
import com.aptoide.android.aptoidegames.analytics.presentation.OverrideAnalyticsBundleMeta
import com.aptoide.android.aptoidegames.appview.buildAppViewRoute
import com.aptoide.android.aptoidegames.experiments.ExperimentSlot
import com.aptoide.android.aptoidegames.experiments.competitiveAd
import com.aptoide.android.aptoidegames.mmp.WithUTM

/** What an ad place draws. One thing: there is no state with the card and today's ad. */
internal sealed interface CompetitiveSlotContent {
  data object Nothing : CompetitiveSlotContent
  data object Ordinary : CompetitiveSlotContent
  data class Card(val ad: CompetitiveAd) : CompetitiveSlotContent
}

/**
 * What a place in the test draws in [arm]. While the card is looked for nothing is drawn, and
 * not today's ad: it would report an impression and then be taken away.
 */
internal fun competitiveSlotContent(arm: String, card: CompetitiveCard): CompetitiveSlotContent =
  when {
    !showsCompetitiveCard(arm) -> CompetitiveSlotContent.Ordinary
    card is CompetitiveCard.Found -> CompetitiveSlotContent.Card(card.ad)
    card is CompetitiveCard.Looking -> CompetitiveSlotContent.Nothing
    else -> CompetitiveSlotContent.Ordinary
  }

/** Whether [visible] pixels of a card [height] pixels high are enough for it to be seen. */
internal fun isHalfVisible(visible: Float, height: Int): Boolean =
  height > 0 && visible * 2 >= height

/**
 * An ad place that shows the card of a promoted game or [ordinary], today's ad, and never both:
 * the one not shown is not composed, so it asks for nothing and reports nothing.
 *
 * Where no rule applies, [ordinary] is drawn as if this were not here. Where one does, the
 * place is in the A/B test, and everything installed from it names the arm. The mark that
 * counts the user is a line one pixel high above either arm, and not what they draw: today's
 * ad has no height until it loads, and the users it never loads for would not be counted.
 * The same line is there from before the place is decided: a list passes over an item with no
 * height and holds on to the next one, and the card would then grow above what is on screen.
 *
 * @param competitive the place: null where the feature is not there.
 * @param surface where the place is, as the exposure to the test reports it.
 * @param card draws the card. Its modifier is how the card knows it was seen.
 */
@Composable
internal fun CompetitiveAdSlot(
  competitive: CompetitiveAdViewModel?,
  surface: String,
  navigate: (String) -> Unit,
  card: @Composable (CompetitiveAd, CompetitiveCardActions, Modifier) -> Unit,
  ordinary: @Composable (navigate: (String) -> Unit) -> Unit,
) {
  if (competitive == null) {
    ordinary(navigate)
    return
  }
  val place by competitive.place.collectAsState()
  when (place) {
    CompetitivePlace.DECIDING -> PlaceLine()

    CompetitivePlace.ORDINARY -> ordinary(navigate)

    CompetitivePlace.IN_TEST -> ExperimentSlot(
      experiment = competitiveAd,
      surface = surface,
      navigate = navigate,
      placeholder = { PlaceLine() },
    ) { arm, navigateTo, seen ->
      if (showsCompetitiveCard(arm)) {
        LaunchedEffect(competitive) { competitive.lookForCard() }
      }
      val state by competitive.card.collectAsState()
      Column {
        PlaceLine(modifier = seen)
        when (val content = competitiveSlotContent(arm, state)) {
          CompetitiveSlotContent.Nothing -> Unit

          CompetitiveSlotContent.Ordinary -> ordinary(navigateTo)

          is CompetitiveSlotContent.Card -> CardInPlace(
            ad = content.ad,
            competitive = competitive,
            navigate = navigateTo,
            card = card,
          )
        }
      }
    }
  }
}

/** Holds the place of the ad: one pixel high, and nothing to see. */
@Composable
private fun PlaceLine(modifier: Modifier = Modifier) = Spacer(
  modifier = modifier
    .fillMaxWidth()
    .height(with(LocalDensity.current) { 1.toDp() })
)

/** What the card can do. */
internal class CompetitiveCardActions(
  val onClick: () -> Unit,
  val onInstallStarted: () -> Unit,
)

/** The card with the attribution its installs carry, counted when it is seen. */
@Composable
private fun CardInPlace(
  ad: CompetitiveAd,
  competitive: CompetitiveAdViewModel,
  navigate: (String) -> Unit,
  card: @Composable (CompetitiveAd, CompetitiveCardActions, Modifier) -> Unit,
) {
  var halfVisible by remember { mutableStateOf(false) }
  val resumed = rememberHostResumed()
  LaunchedEffect(ad, halfVisible, resumed) {
    if (halfVisible && resumed) competitive.onShown(ad)
  }
  OverrideAnalyticsBundleMeta(
    bundleMeta = BundleMeta(
      tag = "competitive-${ad.trigger.surface.tag}",
      bundleSource = BundleSource.MANUAL.name,
    ),
    navigate = navigate,
  ) { bundleNavigate ->
    WithUTM(utmInfo = ad.utmInfo, navigate = bundleNavigate) { utmNavigate ->
      card(
        ad,
        CompetitiveCardActions(
          onClick = {
            competitive.onTouched(ad)
            utmNavigate(buildAppViewRoute(ad.app))
          },
          onInstallStarted = { competitive.onInstallStarted(ad) },
        ),
        Modifier.onGloballyPositioned {
          halfVisible = it.isAttached && isHalfVisible(it.boundsInWindow().height, it.size.height)
        },
      )
    }
  }
}
