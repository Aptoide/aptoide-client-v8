package com.aptoide.android.aptoidegames.home

import cm.aptoide.pt.feature_home.domain.Type
import cm.aptoide.pt.test.gherkin.scenario
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource

// The rows of a home of the new services that the home of v7 draws its own way are drawn as
// it draws them: the charts in a grid, Just Arrived large, Editors' Choice as the brand does.
internal class NamedRowLayoutsTest {

  @ParameterizedTest
  @CsvSource(
    "trending, APP_GRID, CAROUSEL",
    "top-apps, APP_GRID, CAROUSEL",
    "top-games, APP_GRID, CAROUSEL",
    "just-arrived, CAROUSEL_LARGE, APP_GRID",
    "christmas-time, APP_GRID, APP_GRID",
    "top-royale, CAROUSEL, CAROUSEL",
  )
  fun `A named row is drawn as today's home draws it, another by its kind`(
    name: String,
    type: Type,
    kind: Type,
  ) = scenario {
    m Given "a row named $name of a section drawn by its kind as $kind"
    m When "its layout is asked"
    val layout = NAMED_ROW_LAYOUTS.layoutOf(name, kindDefault = kind)

    m Then "it is $type"
    assertEquals(type, layout)
  }

  @ParameterizedTest
  @CsvSource("APP_GRID", "CAROUSEL")
  fun `Editors' Choice is drawn as the brand's home draws it`(kind: Type) = scenario {
    m Given "the Editors' Choice row of a section drawn by its kind as $kind"
    m When "its layout is asked"
    val layout = NAMED_ROW_LAYOUTS.layoutOf(EDITORS_CHOICE_ROW, kindDefault = kind)

    m Then "it is the brand's"
    assertEquals(EDITORS_CHOICE_LAYOUT, layout)
  }
}
