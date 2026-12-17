package com.aptoide.android.aptoidegames.home

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import cm.aptoide.pt.feature_home.domain.Bundle
import com.aptoide.android.aptoidegames.experiments.ExperimentSlot
import com.aptoide.android.aptoidegames.experiments.homeEditorsChoice
import com.aptoide.android.aptoidegames.feature_apps.presentation.EditorsChoiceHighlightBundle
import com.aptoide.android.aptoidegames.feature_apps.presentation.drawsEditorsChoiceHighlight

/**
 * The Editor's Choice row, in the arm of the home_editors_choice test this user sees: today's
 * row (control, and any arm this build does not know) or one highlighted pick with a strip of
 * the others. While the arm is decided, the space a row takes as it loads.
 *
 * @param today today's row, which is not the same in every store: Aptoide Games gets the row
 *   as a pager of one card, Aptoide as a carousel of large cards. It is given the slot's
 *   navigation and the modifier that counts the exposure, for its outermost node.
 */
@Composable
internal fun EditorsChoiceSlot(
  bundle: Bundle,
  navigate: (String) -> Unit,
  today: @Composable (navigate: (String) -> Unit, modifier: Modifier) -> Unit,
) {
  ExperimentSlot(
    experiment = homeEditorsChoice,
    surface = "home",
    navigate = navigate,
    placeholder = {
      Column {
        LoadingBundleView(height = 184.dp)
        Spacer(Modifier.size(32.dp))
      }
    },
  ) { arm, navigateTo, seen ->
    if (drawsEditorsChoiceHighlight(arm)) {
      EditorsChoiceHighlightBundle(
        bundle = bundle,
        navigate = navigateTo,
        spaceBy = 32,
        modifier = seen,
      )
    } else {
      today(navigateTo, seen)
    }
  }
}
