package com.aptoide.android.aptoidegames.search.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import cm.aptoide.pt.feature_apps.data.App
import cm.aptoide.pt.feature_search.domain.repository.SearchRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * The apps shown while a search is typed, in the arm with apps. Made only in that arm, so that
 * today's screen asks for nothing more than it did.
 *
 * Apps are looked for once the text has [TYPED_APPS_MIN_LENGTH] characters and the typing has
 * paused for [TYPED_APPS_WAIT_MILLIS]: a new key starts the wait again and drops a search
 * still on its way, whose answer would be for a text no longer on screen. The apps shown stay
 * until the next ones land, so that the screen does not empty at every key; a shorter text
 * takes them away at once. None when none are found or they cannot be read.
 */
@HiltViewModel
internal class TypedAppsViewModel @Inject constructor(
  private val searchRepository: SearchRepository,
) : ViewModel() {

  private val typed = MutableStateFlow("")

  private val _apps = MutableStateFlow<List<App>>(emptyList())
  val apps: StateFlow<List<App>> = _apps.asStateFlow()

  // The text the apps shown were found for, without the spaces around it
  private var foundFor: String? = null

  // Whether the screen was left since it last said what is typed
  private var left = false

  init {
    viewModelScope.launch {
      typed.collectLatest { text ->
        val term = text.trim()
        when {
          !asksForApps(term) -> show(foundFor = null, apps = emptyList())

          term != foundFor -> {
            delay(TYPED_APPS_WAIT_MILLIS)
            val found = searchRepository.searchFirstApps(term, TYPED_APPS_MAX)
              .catch { if (it is CancellationException) throw it else emit(emptyList()) }
              .firstOrNull()
              .orEmpty()
            show(foundFor = term, apps = keptTypedApps(found))
          }
        }
      }
    }
  }

  /** What is typed now, as the search field holds it. */
  fun onTyped(text: String) {
    // Back on the screen with a text other than the one the apps were found for, as after a
    // search was made from it: those apps belong to another search, and are not shown
    if (left && text.trim() != foundFor) show(foundFor = null, apps = emptyList())
    left = false
    typed.value = text
  }

  /** The screen is no longer shown: its apps are kept for when it is shown again. */
  fun onLeft() {
    left = true
  }

  private fun show(foundFor: String?, apps: List<App>) {
    this.foundFor = foundFor
    _apps.value = apps
  }
}
