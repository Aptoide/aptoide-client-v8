package com.aptoide.android.aptoidegames.search.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import cm.aptoide.pt.feature_search.domain.repository.SearchRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableSharedFlow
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
 * until the next ones land, so that the screen does not empty at every key, and say the text
 * they were found for; a shorter text takes them away at once. None when none are found or
 * they cannot be read, and such a text is looked for again the next time it is said.
 */
@HiltViewModel
internal class TypedAppsViewModel @Inject constructor(
  private val searchRepository: SearchRepository,
) : ViewModel() {

  // What the search field holds, each time the screen says it: the same text said again is
  // told apart from no news, which a state would take it for
  private val typed = MutableSharedFlow<String>(
    replay = 1,
    onBufferOverflow = BufferOverflow.DROP_OLDEST,
  )

  private val _shown = MutableStateFlow(NoTypedApps)
  val shown: StateFlow<TypedApps> = _shown.asStateFlow()

  // The text the screen last said it holds, as typed
  private var lastTyped: String? = null

  // The text whose apps are on their way, the wait before the search included
  private var asking: String? = null

  init {
    viewModelScope.launch {
      typed.collectLatest { text ->
        val term = text.trim()
        when {
          !asksForApps(term) -> _shown.value = NoTypedApps

          term != _shown.value.foundFor -> try {
            asking = term
            delay(TYPED_APPS_WAIT_MILLIS)
            val found = searchRepository.searchFirstApps(term, TYPED_APPS_MAX)
              .catch { if (it is CancellationException) throw it else emit(emptyList()) }
              .firstOrNull()
              .orEmpty()
            // An answer that lands after a newer text was typed is not shown
            currentCoroutineContext().ensureActive()
            _shown.value = keptTypedApps(found)
              .takeIf { it.isNotEmpty() }
              ?.let { TypedApps(foundFor = term, apps = it) }
              ?: NoTypedApps
          } finally {
            asking = null
          }
        }
      }
    }
  }

  /**
   * What is typed now, as the search field holds it. The screen says it whenever it is shown,
   * so the same text comes again when the screen is turned or come back to, and a space after
   * it is the same search: it is then looked for only when it has no apps and none on their
   * way, as after a search that failed.
   */
  fun onTyped(text: String) {
    val term = text.trim()
    val saidAgain = term == lastTyped?.trim()
    lastTyped = text
    if (saidAgain && (term == _shown.value.foundFor || term == asking)) return
    typed.tryEmit(text)
  }

  /**
   * The apps shown, when the screen is shown again holding another text than it last said and
   * than the one they were found for: as after a search made from it and changed on the
   * results. They belong to that other text, and the screen keeps them out until they are
   * replaced ([shownFor]). Null when the screen is shown for the first time, with the text it
   * had, or with the text of its apps.
   */
  fun carriedOver(typed: String): TypedApps? = _shown.value.takeIf {
    lastTyped != null && lastTyped != typed && it.foundFor != typed.trim()
  }
}
