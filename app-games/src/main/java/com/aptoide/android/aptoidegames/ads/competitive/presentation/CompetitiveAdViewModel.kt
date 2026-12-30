package com.aptoide.android.aptoidegames.ads.competitive.presentation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import cm.aptoide.pt.extensions.runPreviewable
import com.aptoide.android.aptoidegames.ads.COMPETITIVE_ADS_AVAILABLE
import com.aptoide.android.aptoidegames.ads.competitive.CompetitiveAd
import com.aptoide.android.aptoidegames.ads.competitive.CompetitiveAds
import com.aptoide.android.aptoidegames.ads.competitive.CompetitiveTrigger
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Whether the ad place of a screen is in the A/B test of the card. */
internal enum class CompetitivePlace {
  DECIDING,

  /** No rule applies: the place is what it was before the test, with nothing around it. */
  ORDINARY,
  IN_TEST;

  /**
   * Whether the screen has a place of its own for the card. An ordinary one has none: a list
   * passes over an item with no height, and an ad that came late to it would be drawn above
   * what is on screen instead of at the top.
   */
  val isHeld: Boolean get() = this != ORDINARY
}

/** The card of a place that is in the test. */
internal sealed interface CompetitiveCard {
  data object Looking : CompetitiveCard
  data class Found(val ad: CompetitiveAd) : CompetitiveCard
  data object None : CompetitiveCard
}

/**
 * The ad place of one screen, decided once for as long as the screen lives: scrolling away,
 * rotating, or opening an app and coming back, shows the same.
 */
@Stable
internal class CompetitiveAdViewModel(
  val trigger: CompetitiveTrigger,
  private val ads: CompetitiveAds,
  private val decidesOn: CoroutineDispatcher = Dispatchers.Default,
) : ViewModel() {

  private val _place = MutableStateFlow(CompetitivePlace.DECIDING)
  val place: StateFlow<CompetitivePlace> = _place.asStateFlow()

  private val _card = MutableStateFlow<CompetitiveCard>(CompetitiveCard.Looking)
  val card: StateFlow<CompetitiveCard> = _card.asStateFlow()

  private var looked = false
  private var shown = false

  init {
    viewModelScope.launch {
      val inTest = withContext(decidesOn) { ads.isInTest(trigger) }
      _place.value = if (inTest) CompetitivePlace.IN_TEST else CompetitivePlace.ORDINARY
    }
  }

  /** Looks for the card. Only its arm asks: the control costs no request. */
  fun lookForCard() {
    if (looked) return
    looked = true
    viewModelScope.launch {
      val ad = withContext(decidesOn) { ads.cardFor(trigger) }
      _card.value = ad?.let(CompetitiveCard::Found) ?: CompetitiveCard.None
    }
  }

  /** The card was seen: counted once for this screen, however often it is scrolled past. */
  fun onShown(ad: CompetitiveAd) {
    if (shown) return
    shown = true
    ads.shown(ad)
  }

  fun onTouched(ad: CompetitiveAd) = ads.touched(ad)

  fun onInstallStarted(ad: CompetitiveAd) = ads.installStarted(ad)
}

@HiltViewModel
internal class CompetitiveAdsProvider @Inject constructor(
  val ads: CompetitiveAds,
) : ViewModel()

/**
 * The ad place of the screen for [trigger], which starts being decided when this is first
 * called. Null where there is no such place: once no rule is known to apply, in a preview and
 * in a build without the feature.
 */
@Composable
internal fun rememberCompetitiveAd(trigger: CompetitiveTrigger): CompetitiveAdViewModel? =
  runPreviewable(
    preview = { null },
    real = {
      if (COMPETITIVE_ADS_AVAILABLE) {
        val provider = hiltViewModel<CompetitiveAdsProvider>()
        val competitive: CompetitiveAdViewModel = viewModel(
          key = "competitiveAd/$trigger",
          factory = object : ViewModelProvider.Factory {
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
              @Suppress("UNCHECKED_CAST")
              return CompetitiveAdViewModel(trigger, provider.ads) as T
            }
          },
        )
        val place by competitive.place.collectAsState()
        competitive.takeIf { place.isHeld }
      } else {
        null
      }
    },
  )
