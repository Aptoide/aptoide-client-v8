package com.aptoide.android.aptoidegames.search.presentation

import cm.aptoide.pt.feature_apps.data.App
import com.aptoide.android.aptoidegames.feature_apps.presentation.AppFacts
import com.aptoide.android.aptoidegames.feature_apps.presentation.facts

/**
 * The facts under the name of an ordinary search result in the facts arm of [searchRows]: no
 * downloads, and the trusted mark where the brand shows it.
 *
 * @param showsTrusted whether the line may say the result is trusted:
 *   [SEARCH_ROWS_SHOW_TRUSTED], by brand.
 */
internal fun App.searchRowFacts(showsTrusted: Boolean = SEARCH_ROWS_SHOW_TRUSTED): AppFacts =
  facts(withDownloads = false, showsTrusted = showsTrusted)
