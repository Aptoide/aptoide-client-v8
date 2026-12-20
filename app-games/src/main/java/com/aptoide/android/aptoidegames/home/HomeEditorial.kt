package com.aptoide.android.aptoidegames.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import cm.aptoide.pt.feature_apps.data.App
import cm.aptoide.pt.feature_editorial.domain.Article
import cm.aptoide.pt.feature_editorial.domain.ArticleMeta
import cm.aptoide.pt.feature_home.domain.Bundle
import cm.aptoide.pt.feature_home.domain.BundleContent
import cm.aptoide.pt.feature_home.domain.Type
import com.aptoide.android.aptoidegames.analytics.presentation.withItemPosition
import com.aptoide.android.aptoidegames.appview.buildAppViewRoute
import com.aptoide.android.aptoidegames.appview.showsRating
import com.aptoide.android.aptoidegames.appview.showsSize
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import timber.log.Timber

/**
 * The arm of the editorial experiment that shows the row's first article as one card, with
 * the app it is about and that app's Install button.
 */
internal const val HOME_EDITORIAL_APP_CARD = "app_card"

/** Where the row is, as its exposure reports it. */
internal const val HOME_EDITORIAL_SURFACE = "home"

/**
 * Whether this is the Editorial row of the experiment: a row of articles with a title and a
 * See All, of v7 or of a home answered whole, and not a promo card or a single article placed
 * as a card. With one card the other articles stay reachable only through the See All, which
 * is part of the title's line: a row without a See All, or drawn without its title, is drawn
 * as it is, with no experiment. Asked of the row as it is drawn, so after a title is hidden.
 */
internal fun Bundle.isEditorialCardRow(): Boolean =
  type == Type.EDITORIAL &&
    content !is BundleContent.Promo &&
    hasMoreAction &&
    title.isNotBlank()

/** The app [article] is about: that of the first paragraph that has one, else null. */
internal fun firstAppOf(article: Article): App? = article.content.firstNotNullOfOrNull { it.app }

/**
 * What the article of this card is read by, as its screen reads it once its route opens it:
 * by its slug when the new services listed it, by the id of its v7 card otherwise.
 */
internal fun ArticleMeta.articleSource(): String = slug?.let { "slug=$it" } ?: "id=$id"

/** The page of the card's [app], opened as the first item of the row. */
internal fun editorialAppRoute(app: App): String = buildAppViewRoute(app).withItemPosition(0)

/**
 * What the card tells under the app's name: its rating and size, each only when the app has
 * one to show. A rating of nothing is not told, as in the Just Arrived facts.
 */
internal fun App.editorialAppFacts(): JustArrivedFacts = JustArrivedFacts(
  rating = pRating.avgRating.takeIf { showsRating && it > 0.0 },
  size = appSize.takeIf { showsSize && it > 0 },
  developer = null,
)

/** The app of the card's article. */
internal sealed interface EditorialAppUiState {
  /** The article is being read. */
  data object Loading : EditorialAppUiState

  /** The article is about [app]. */
  data class Found(val app: App) : EditorialAppUiState

  /** The article names no app, or could not be read: the card has no app line. */
  data object None : EditorialAppUiState
}

/**
 * Reads the article of [source] once, for the app it is about. Reading it counts nothing and
 * sends no event: those belong to the article's screen. A failure is not retried.
 */
internal class EditorialAppViewModel(
  source: String,
  getDetails: suspend (source: String) -> Article,
) : ViewModel() {
  private val state = MutableStateFlow<EditorialAppUiState>(EditorialAppUiState.Loading)
  val uiState: StateFlow<EditorialAppUiState> = state.asStateFlow()

  init {
    viewModelScope.launch {
      state.value = try {
        firstAppOf(getDetails(source))
          ?.let { EditorialAppUiState.Found(it) }
          ?: EditorialAppUiState.None
      } catch (e: Exception) {
        if (e is CancellationException) throw e
        Timber.w(e)
        EditorialAppUiState.None
      }
    }
  }
}
