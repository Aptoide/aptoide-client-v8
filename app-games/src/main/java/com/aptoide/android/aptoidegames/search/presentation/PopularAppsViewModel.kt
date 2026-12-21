package com.aptoide.android.aptoidegames.search.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import cm.aptoide.pt.feature_apps.data.App
import cm.aptoide.pt.feature_search.domain.repository.SearchRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * The popular apps of the search start screen, read once when the screen first shows them.
 * Null until they are read; none when they could not be.
 */
@HiltViewModel
internal class PopularAppsViewModel @Inject constructor(
  private val searchRepository: SearchRepository,
) : ViewModel() {

  private val _apps = MutableStateFlow<List<App>?>(null)
  val apps: StateFlow<List<App>?> = _apps.asStateFlow()

  init {
    viewModelScope.launch {
      searchRepository.getPopularApps()
        .catch { if (it is CancellationException) throw it else emit(emptyList()) }
        .collect { _apps.value = it }
    }
  }
}
