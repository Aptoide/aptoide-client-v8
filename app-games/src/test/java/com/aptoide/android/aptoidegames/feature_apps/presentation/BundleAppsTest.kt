package com.aptoide.android.aptoidegames.feature_apps.presentation

import cm.aptoide.pt.feature_apps.data.randomApp
import cm.aptoide.pt.feature_apps.presentation.AppsListUiState
import cm.aptoide.pt.feature_home.domain.Bundle
import cm.aptoide.pt.feature_home.domain.BundleContent
import cm.aptoide.pt.feature_home.domain.Type
import cm.aptoide.pt.test.gherkin.scenario
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

// A row of apps shows the apps its home said, and reads its own only when it said none.
internal class BundleAppsTest {

  private fun row(content: BundleContent? = null) = Bundle(
    title = "Row",
    actions = emptyList(),
    type = Type.APP_GRID,
    tag = "home-app_collection-1",
    content = content,
  )

  @Test
  fun `A row that holds its apps shows them, with no more to read`() = scenario {
    m Given "a row whose home said its two apps"
    val apps = listOf(randomApp, randomApp)

    m When "what it holds is asked"
    val held = row(BundleContent.Apps(apps)).heldApps()

    m Then "it is those apps, as a list that is all there"
    assertEquals(AppsListUiState.Idle(apps = apps), held)
  }

  @Test
  fun `A row of v7 holds nothing, and neither does one that holds something else`() = scenario {
    m Given "a row of v7, and a row that holds an app put forward"
    m When "what apps each holds is asked"
    val ofV7 = row().heldApps()
    val featured = row(BundleContent.Featured(randomApp, tagline = null, image = null)).heldApps()

    m Then "neither holds a list of apps"
    assertNull(ofV7)
    assertNull(featured)
  }
}
