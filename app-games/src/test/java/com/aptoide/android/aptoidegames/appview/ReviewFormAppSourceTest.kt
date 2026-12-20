package com.aptoide.android.aptoidegames.appview

import cm.aptoide.pt.feature_apps.data.randomApp
import cm.aptoide.pt.feature_apps.presentation.AppUiState
import cm.aptoide.pt.feature_apps.presentation.AppUnavailable
import cm.aptoide.pt.test.gherkin.scenario
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * The review form shows the app it is about. It asks for that app by package name in the
 * build's store, which is the key an app view opened by package name reads it under, and it
 * asks again for an app whose read had failed.
 *
 * That the two keys meet is seen on a phone, not here: the app view takes its own from a
 * navigation argument.
 */
internal class ReviewFormAppSourceTest {

  @Test
  fun `The form asks for the app by package name in the store of the build`() = scenario {
    m Given "an app, and a build whose store is written with capitals"
    val packageName = "com.example.game"

    m When "the review form of that app says which app it shows"
    val source = reviewFormAppSource(packageName = packageName, marketName = "Aptoide-Games")

    m Then "it names the package and the store, in small letters"
    assertEquals("package_name=com.example.game/store_name=aptoide-games", source)
  }

  @Test
  fun `The wallet is asked for without a store, as the app view asks for it`() = scenario {
    m Given "the wallet, which is not read from the build's store"
    val packageName = "com.appcoins.wallet"

    m When "its review form says which app it shows"
    val source = reviewFormAppSource(packageName = packageName, marketName = "apps")

    m Then "the key names the package alone"
    assertEquals("package_name=com.appcoins.wallet", source)
  }

  @Test
  fun `An app whose read failed is asked for again`() = scenario {
    m Given "the ways a read of the app can have ended badly"
    val failed = listOf(
      AppUiState.NoConnection,
      AppUiState.Error,
      AppUiState.Unavailable(AppUnavailable.NotFound),
    )

    m When "the form is entered"
    val again = failed.map { it.isWorthAnotherRead() }

    m Then "each is read once more"
    assertTrue(again.all { it })
  }

  @Test
  fun `An app that was read, or is being read, is not asked for again`() = scenario {
    m Given "an app that answered and one still on its way"
    val settled = listOf(AppUiState.Idle(randomApp), AppUiState.Loading)

    m When "the form is entered"
    val again = settled.map { it.isWorthAnotherRead() }

    m Then "neither is read again"
    assertFalse(again.any { it })
  }
}
