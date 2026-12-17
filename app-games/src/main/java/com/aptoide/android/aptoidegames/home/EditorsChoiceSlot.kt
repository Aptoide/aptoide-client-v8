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
import com.aptoide.android.aptoidegames.feature_apps.presentation.EditorsChoiceBundle
import com.aptoide.android.aptoidegames.feature_apps.presentation.EditorsChoiceHighlightBundle
import com.aptoide.android.aptoidegames.feature_apps.presentation.drawsEditorsChoiceHighlight

/**
 * The Editor's Choice row, in the arm of the home_editors_choice test this user sees: today's
 * carousel (control, and any arm this build does not know) or one highlighted pick with a
 * strip of the others. While the arm is decided, the space the carousel takes as it loads.
 */
@Composable
internal fun EditorsChoiceSlot(
  bundle: Bundle,
  navigate: (String) -> Unit,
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
      EditorsChoiceBundle(
        bundle = bundle,
        navigate = navigateTo,
        spaceBy = 32,
        modifier = seen,
      )
    }
  }
}
