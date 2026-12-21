package cm.aptoide.pt.feature_search.presentation

import androidx.compose.runtime.Composable
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import cm.aptoide.pt.feature_search.domain.repository.SearchRepository
import cm.aptoide.pt.feature_search.domain.usecase.SearchUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.updateAndGet
import kotlinx.coroutines.launch
import java.io.IOException
import javax.inject.Inject

class SingleSearchViewModel(
  private val query: String? = null,
  private val searchUseCase: SearchUseCase,
) : ViewModel() {

  private var resultsState: SearchUiState? = null

  // Set once the backend says it serves this search in pages
  private var pagedResults: PagedSearchResults? = null

  // The read of the first results, while it is under way
  private var firstRead: Job? = null

  // The read of the suggestions for what is in the field now. Each keystroke ends the one
  // before it: an answer that lands late would put the suggestions of an earlier word over
  // those of the word on screen
  private var suggestionsRead: Job? = null

  private val viewModelState = MutableStateFlow<SearchUiState>(SearchUiState.FirstLoading)

  val uiState = viewModelState
    .stateIn(
      viewModelScope,
      SharingStarted.Eagerly,
      viewModelState.value
    )

  init {
    loadDefaultSuggestions()
  }

  private fun loadDefaultSuggestions() {
    suggestionsRead?.cancel()
    suggestionsRead = viewModelScope.launch {
      searchUseCase.getSearchSuggestions()
        .catch { viewModelState.update { SearchUiState.Error } }
        .collect { searchSuggestions ->
          if (viewModelState.value !is SearchUiState.ResultsLoading) {
            viewModelState.update {
              SearchUiState.Suggestions(searchSuggestions = searchSuggestions)
            }
          }
        }
    }
  }

  fun onRemoveSearchSuggestion(searchSuggestion: String) {
    viewModelScope.launch {
      searchUseCase.removeSearchHistoryApp(searchSuggestion)
    }
  }

  fun onSearchInputValueChanged(input: String) {
    if (input.isEmpty()) {
      loadDefaultSuggestions()
      return
    }
    suggestionsRead?.cancel()
    suggestionsRead = viewModelScope.launch {
      searchUseCase.getAutoCompleteSuggestions(input)
        .catch { viewModelState.update { SearchUiState.Error } }
        .collect { autoCompleteSuggestions ->
          viewModelState.update {
            SearchUiState.Suggestions(searchSuggestions = autoCompleteSuggestions)
          }
        }
    }
  }

  fun hasResults() = resultsState != null

  fun loadResults() {
    // The results take the screen: suggestions still on their way are no longer wanted, and
    // would take it back when they land
    suggestionsRead?.cancel()
    viewModelState.update { SearchUiState.ResultsLoading }
    // What the search found is shown again as it is, nothing found included: the screen of a
    // search with no results that comes back from another one does not search again. A new
    // search would keep the loading on screen, and the screen would start over: it would say
    // "no results" to the BI a second time
    resultsState
      ?.let { it as? SearchUiState.Results }
      ?.let { results -> viewModelState.update { results } }
      ?: fetchResults()
  }

  /**
   * Reads the results after the ones shown, when there are any and none are on their way
   * already: for the list to call as it nears its end. A failure leaves the list as it is
   * and says so in it, and the next call asks for the same results again.
   */
  fun loadMore() {
    val paged = pagedResults ?: return
    val shown = resultsState as? SearchUiState.Results ?: return
    if (!shown.hasMore || shown.loadingMore) return
    remember(shown.copy(loadingMore = true, loadMoreFailed = false))
    viewModelScope.launch {
      val next = try {
        paged.more()
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        e.printStackTrace()
        shown.copy(loadMoreFailed = true)
      }
      remember(next)
    }
  }

  // The results stay behind the suggestions while the user types: what lands meanwhile is
  // kept for when they come back, and does not take the screen
  private fun remember(results: SearchUiState.Results) {
    resultsState = results
    viewModelState.update { if (it is SearchUiState.Results) results else it }
  }

  private fun fetchResults() {
    if (query != null) {
      viewModelState.update { SearchUiState.ResultsLoading }
      // Asked for again before it landed: the read under way answers. A second one would
      // leave the list of one search to be continued by the pages of the other
      if (firstRead?.isActive == true) return
      firstRead = viewModelScope.launch {
        val paged = try {
          searchUseCase.searchPager(query)?.let(::PagedSearchResults)
        } catch (e: CancellationException) {
          throw e
        } catch (e: Exception) {
          return@launch show(e.asState())
        }
        pagedResults = paged
        if (paged == null) fetchAllResults(query) else fetchFirstResults(paged)
      }
    }
  }

  private suspend fun fetchFirstResults(paged: PagedSearchResults) {
    val first = try {
      paged.more()
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      e.asState()
    }
    show(first)
  }

  // From a backend that answers a search with its whole list
  private suspend fun fetchAllResults(query: String) {
    searchUseCase.searchApp(query)
      .catch { throwable -> show(throwable.asState()) }
      .collect { searchAppResult ->
        show(
          when (searchAppResult) {
            is SearchRepository.SearchAppResult.Success -> {
              SearchUiState.Results(searchAppResult.data)
            }

            is SearchRepository.SearchAppResult.Error -> {
              searchAppResult.error.printStackTrace()
              SearchUiState.Error
            }
          }
        )
      }
  }

  private fun show(state: SearchUiState) {
    resultsState = viewModelState.updateAndGet { state }
  }

  private fun Throwable.asState(): SearchUiState {
    printStackTrace()
    return when (this) {
      is IOException -> SearchUiState.NoConnection
      else -> SearchUiState.Error
    }
  }
}

@HiltViewModel
class InjectionsProvider @Inject constructor(
  val searchUseCase: SearchUseCase,
) : ViewModel()

@Composable
fun singleSearchViewModel(query: String? = null): SingleSearchViewModel {
  val injectionsProvider = hiltViewModel<InjectionsProvider>()
  return viewModel(
    key = "search/$query",
    factory = object : ViewModelProvider.Factory {
      override fun <T : ViewModel> create(modelClass: Class<T>): T {
        @Suppress("UNCHECKED_CAST")
        return SingleSearchViewModel(
          query = query,
          searchUseCase = injectionsProvider.searchUseCase,
        ) as T
      }
    }
  )
}
