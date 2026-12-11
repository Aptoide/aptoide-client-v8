package cm.aptoide.pt.feature_search.presentation

import cm.aptoide.pt.feature_apps.data.App
import cm.aptoide.pt.feature_search.domain.model.SearchSuggestions

sealed class SearchUiState {

  object FirstLoading : SearchUiState()

  object ResultsLoading : SearchUiState()

  object NoConnection : SearchUiState()

  object Error : SearchUiState()

  /**
   * The results read so far. [hasMore] says there are others after them, to be asked for as
   * the list nears its end, and [loadingMore] that they are on their way.
   */
  data class Results(
    val searchResults: List<App>,
    val hasMore: Boolean = false,
    val loadingMore: Boolean = false,
  ) : SearchUiState()

  data class Suggestions(
    val searchSuggestions: SearchSuggestions,
  ) : SearchUiState()
}
