package com.aptoide.android.aptoidegames.home

import cm.aptoide.pt.feature_home.domain.Type
import cm.aptoide.pt.test.gherkin.scenario
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

// The Editors' Choice row of a home of the new services is drawn as the brand's home of v7
// draws it.
internal class EditorsChoiceLayoutTest {

  @Test
  fun `Editors' Choice is drawn as the brand's home of v7 draws it`() = scenario {
    m Given "the brand of this build"
    m When "the layout of its Editors' Choice row is asked"
    val layout = EDITORS_CHOICE_LAYOUT

    m Then "Aptoide draws it as a carousel of large cards, as its v7 layout BRICK"
    assertEquals(Type.CAROUSEL_LARGE, layout)
  }
}
