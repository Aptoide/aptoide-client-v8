package com.aptoide.android.aptoidegames.feature_apps.presentation

import cm.aptoide.pt.feature_apps.data.App
import com.aptoide.android.aptoidegames.appview.showsDownloads
import com.aptoide.android.aptoidegames.appview.showsRating
import com.aptoide.android.aptoidegames.appview.showsSize

/**
 * What a line under an app's name says of it: each fact only when the app has it.
 *
 * @property rating the average rating, when there is one above zero.
 * @property downloads the downloads, when they are asked for and known.
 * @property size the size in bytes, when it is known and above zero.
 * @property bonus whether the app gives the AppCoins bonus.
 * @property trusted whether the line says the app was scanned and found trusted.
 */
internal data class AppFacts(
  val rating: Double? = null,
  val downloads: Int? = null,
  val size: Long? = null,
  val bonus: Boolean = false,
  val trusted: Boolean = false,
) {
  /** Whether the line has nothing to say. */
  val isEmpty: Boolean get() = this == AppFacts()
}

/**
 * The facts of this app. One it does not carry is left out: never shown as a dash or a zero.
 * The scan verdict says trusted as the v7 services send it, `TRUSTED`, in whatever case; the
 * new services send none.
 *
 * @param withDownloads whether the line states the downloads.
 * @param showsTrusted whether the line may say the app is trusted.
 */
internal fun App.facts(withDownloads: Boolean, showsTrusted: Boolean): AppFacts = AppFacts(
  rating = pRating.avgRating.takeIf { showsRating && it > 0.0 },
  downloads = pDownloads.takeIf { withDownloads && showsDownloads && it > 0 },
  size = appSize.takeIf { showsSize && it > 0 },
  bonus = isAppCoins,
  trusted = showsTrusted && malware.equals(TRUSTED_VERDICT, ignoreCase = true),
)

private const val TRUSTED_VERDICT = "trusted"
