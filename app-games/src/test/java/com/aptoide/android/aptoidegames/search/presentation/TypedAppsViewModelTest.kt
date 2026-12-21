package com.aptoide.android.aptoidegames.search.presentation

import cm.aptoide.pt.feature_apps.data.App
import cm.aptoide.pt.feature_apps.data.randomApp
import cm.aptoide.pt.feature_search.domain.repository.SearchRepository
import cm.aptoide.pt.feature_search.domain.repository.SearchRepository.AutoCompleteResult
import cm.aptoide.pt.feature_search.domain.repository.SearchRepository.PopularAppSearchResult
import cm.aptoide.pt.feature_search.domain.repository.SearchRepository.SearchAppResult
import cm.aptoide.pt.test.gherkin.coScenario
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.IOException

// The apps shown while a search is typed: looked for once the typing pauses on three
// characters or more, never those of a text typed after the one on screen, kept while the
// next ones are on their way, saying the text they were found for, and none when there are
// none to show.
@ExperimentalCoroutinesApi
internal class TypedAppsViewModelTest {

  @AfterEach
  fun tearDown() = Dispatchers.resetMain()

  @Test
  fun `Nothing is looked for under three characters`() = coScenario { scope ->
    m Given "a search that finds apps for anything"
    val search = Search(scope, answers = mapOf("mob" to apps("a"), "mo" to apps("a")))
    val viewModel = search.viewModel()

    m When "one character is typed, then two, then two with spaces around them, then three"
    val shownUnderThree = listOf("m", "mo", "  mo  ").map {
      viewModel.onTyped(it)
      scope.advanceTimeBy(1_000)
      scope.runCurrent()
      viewModel.shown.value.apps
    }
    val askedUnderThree = search.asked.toList()
    viewModel.onTyped("mob")
    scope.advanceTimeBy(1_000)
    scope.runCurrent()

    m Then "nothing was looked for, and no app was shown, until the third character"
    assertTrue(askedUnderThree.isEmpty())
    assertTrue(shownUnderThree.all { it.isEmpty() })
    m And "then the three characters were looked for"
    assertEquals(listOf("mob:3@3300"), search.asked)
  }

  @Test
  fun `Apps are looked for once the typing pauses 300 ms, and a key restarts the wait`() =
    coScenario { scope ->
      m Given "a search that finds apps for 'mobi'"
      val search = Search(scope, answers = mapOf("mobi" to apps("a")))
      val viewModel = search.viewModel()

      m When "'mob' is typed, 'i' 299 ms later, and the typing then pauses"
      viewModel.onTyped("mob")
      scope.advanceTimeBy(299)
      scope.runCurrent()
      val askedBeforeKey = search.asked.toList()
      viewModel.onTyped("mobi")
      scope.advanceTimeBy(299)
      scope.runCurrent()
      val askedJustBefore = search.asked.toList()
      scope.advanceTimeBy(1)
      scope.runCurrent()

      m Then "nothing was looked for before 300 ms passed after the last key"
      assertTrue(askedBeforeKey.isEmpty())
      assertTrue(askedJustBefore.isEmpty())
      m And "then only 'mobi' was looked for, three apps of it, 300 ms after its key"
      assertEquals(listOf("mobi:3@599"), search.asked)
      assertEquals(listOf("a"), viewModel.shown.value.apps.map { it.packageName })
    }

  @Test
  fun `What is looked for is the text without the spaces around it`() = coScenario { scope ->
    m Given "a search that finds apps for 'mob'"
    val search = Search(scope, answers = mapOf("mob" to apps("a")))
    val viewModel = search.viewModel()

    m When "' mob ' is typed and the typing pauses"
    viewModel.onTyped(" mob ")
    scope.advanceTimeBy(300)
    scope.runCurrent()

    m Then "'mob' was looked for"
    assertEquals(listOf("mob:3@300"), search.asked)
  }

  @Test
  fun `A late answer for an older text never replaces the answer for the text on screen`() =
    coScenario { scope ->
      m Given "a search whose answers for 'mob' and 'mobi' are both slow"
      val late = CompletableDeferred<List<App>>()
      val onTime = CompletableDeferred<List<App>>()
      val search = Search(scope, pending = mapOf("mob" to late, "mobi" to onTime))
      val viewModel = search.viewModel()

      m When "'mob' is looked for, then 'mobi', and 'mob' answers after 'mobi'"
      viewModel.onTyped("mob")
      scope.advanceTimeBy(300)
      scope.runCurrent()
      viewModel.onTyped("mobi")
      scope.advanceTimeBy(300)
      scope.runCurrent()
      onTime.complete(apps("mobi.app"))
      scope.runCurrent()
      late.complete(apps("mob.app"))
      scope.runCurrent()

      m Then "both were looked for"
      assertEquals(listOf("mob:3@300", "mobi:3@600"), search.asked)
      m And "the apps shown are those of 'mobi'"
      assertEquals(listOf("mobi.app"), viewModel.shown.value.apps.map { it.packageName })
    }

  @Test
  fun `The apps shown stay while the next ones are on their way`() = coScenario { scope ->
    m Given "a search that answers 'mob' at once and 'mobi' slowly"
    val slow = CompletableDeferred<List<App>>()
    val search =
      Search(scope, answers = mapOf("mob" to apps("a")), pending = mapOf("mobi" to slow))
    val viewModel = search.viewModel()

    m When "'mob' is answered, then 'mobi' is typed and looked for"
    viewModel.onTyped("mob")
    scope.advanceTimeBy(300)
    scope.runCurrent()
    viewModel.onTyped("mobi")
    scope.advanceTimeBy(1_000)
    scope.runCurrent()
    val meanwhile = viewModel.shown.value.apps.map { it.packageName }
    slow.complete(apps("b"))
    scope.runCurrent()

    m Then "the apps of 'mob' were shown while 'mobi' was on its way"
    assertEquals(listOf("a"), meanwhile)
    m And "they were replaced when it landed"
    assertEquals(listOf("b"), viewModel.shown.value.apps.map { it.packageName })
  }

  @Test
  fun `An empty answer shows no app`() = coScenario { scope ->
    m Given "a search that finds an app for 'mob' and none for 'mobx'"
    val search = Search(scope, answers = mapOf("mob" to apps("a"), "mobx" to emptyList()))
    val viewModel = search.viewModel()

    m When "'mob' is answered, then 'mobx'"
    viewModel.onTyped("mob")
    scope.advanceTimeBy(300)
    scope.runCurrent()
    val shownFirst = viewModel.shown.value.apps.map { it.packageName }
    viewModel.onTyped("mobx")
    scope.advanceTimeBy(300)
    scope.runCurrent()

    m Then "the app of 'mob' was shown, and then no app is"
    assertEquals(listOf("a"), shownFirst)
    assertEquals(emptyList<App>(), viewModel.shown.value.apps)
  }

  @Test
  fun `A failed search shows no app`() = coScenario { scope ->
    m Given "a search that finds an app for 'mob' and cannot be reached for 'mobi'"
    val search = Search(scope, answers = mapOf("mob" to apps("a")), failing = setOf("mobi"))
    val viewModel = search.viewModel()

    m When "'mob' is answered, then 'mobi' fails"
    viewModel.onTyped("mob")
    scope.advanceTimeBy(300)
    scope.runCurrent()
    val shownFirst = viewModel.shown.value.apps.map { it.packageName }
    viewModel.onTyped("mobi")
    scope.advanceTimeBy(300)
    scope.runCurrent()

    m Then "the app of 'mob' was shown, and then no app is"
    assertEquals(listOf("a"), shownFirst)
    assertEquals(emptyList<App>(), viewModel.shown.value.apps)
    m And "'mobi' was looked for"
    assertEquals(listOf("mob:3@300", "mobi:3@600"), search.asked)
  }

  @Test
  fun `At most three apps are shown, in the order found`() = coScenario { scope ->
    m Given "a search that finds five apps for 'mob'"
    val search = Search(scope, answers = mapOf("mob" to apps("a", "b", "c", "d", "e")))
    val viewModel = search.viewModel()

    m When "'mob' is typed and the typing pauses"
    viewModel.onTyped("mob")
    scope.advanceTimeBy(300)
    scope.runCurrent()

    m Then "the first three are shown"
    assertEquals(listOf("a", "b", "c"), viewModel.shown.value.apps.map { it.packageName })
  }

  @Test
  fun `Emptying the text takes the apps away at once`() = coScenario { scope ->
    m Given "a search that finds an app for 'mob'"
    val search = Search(scope, answers = mapOf("mob" to apps("a")))
    val viewModel = search.viewModel()

    m When "'mob' is answered and the text is then emptied"
    viewModel.onTyped("mob")
    scope.advanceTimeBy(300)
    scope.runCurrent()
    val shownFirst = viewModel.shown.value.apps.map { it.packageName }
    viewModel.onTyped("")
    scope.runCurrent()

    m Then "the app was shown, and is gone, with nothing more looked for"
    assertEquals(listOf("a"), shownFirst)
    assertEquals(emptyList<App>(), viewModel.shown.value.apps)
    assertEquals(listOf("mob:3@300"), search.asked)
  }

  @Test
  fun `Back on the screen with the same text, its apps are there and not looked for again`() =
    coScenario { scope ->
      m Given "a search that finds an app for 'mob'"
      val search = Search(scope, answers = mapOf("mob" to apps("a")))
      val viewModel = search.viewModel()

      m When "'mob' is answered, the screen is left for the app's page and shown again"
      viewModel.onTyped("mob")
      scope.advanceTimeBy(300)
      scope.runCurrent()
      val carriedOver = viewModel.carriedOver("mob")
      viewModel.onTyped("mob")
      scope.advanceTimeBy(1_000)
      scope.runCurrent()

      m Then "the app is shown, as the screen's own, and it was looked for once"
      assertEquals(listOf("a"), viewModel.shown.value.apps.map { it.packageName })
      assertEquals(null, carriedOver)
      assertEquals(listOf("mob:3@300"), search.asked)
    }

  @Test
  fun `Back on the screen with another text, the apps of the old one are carried over`() =
    coScenario { scope ->
      m Given "a search that finds an app for 'mob'"
      val search = Search(scope, answers = mapOf("mob" to apps("a")))
      val viewModel = search.viewModel()

      m When "nothing is typed yet, then 'mob' is answered and the screen comes back with 'roblox'"
      val carriedAtFirst = viewModel.carriedOver("mob")
      viewModel.onTyped("mob")
      scope.advanceTimeBy(300)
      scope.runCurrent()
      val carriedOver = viewModel.carriedOver("roblox")

      m Then "nothing was carried over at first, and the apps of 'mob' are, for 'roblox'"
      assertEquals(null, carriedAtFirst)
      assertEquals("mob", carriedOver?.foundFor)
      assertEquals(listOf("a"), carriedOver?.apps?.map { it.packageName })
      m And "they are the ones shown, which is how the screen knows them"
      assertSame(viewModel.shown.value, carriedOver)
    }

  @Test
  fun `The apps shown say the text they were found for, not the one on its way`() =
    coScenario { scope ->
      m Given "a search that finds an app for 'mob' and is slow for 'mobi'"
      val slow = CompletableDeferred<List<App>>()
      val search =
        Search(scope, answers = mapOf("mob" to apps("a")), pending = mapOf("mobi" to slow))
      val viewModel = search.viewModel()

      m When "'mob' is answered, then 'mobi' is typed and later answered"
      viewModel.onTyped("  mob ")
      scope.advanceTimeBy(300)
      scope.runCurrent()
      viewModel.onTyped("mobi")
      scope.advanceTimeBy(300)
      scope.runCurrent()
      val whileOnItsWay = viewModel.shown.value
      slow.complete(apps("b"))
      scope.runCurrent()

      m Then "the app of 'mob' said 'mob' while 'mobi' was on its way"
      assertEquals(TypedApps("mob", whileOnItsWay.apps), whileOnItsWay)
      assertEquals(listOf("a"), whileOnItsWay.apps.map { it.packageName })
      m And "the app of 'mobi' says 'mobi'"
      assertEquals("mobi", viewModel.shown.value.foundFor)
    }

  @Test
  fun `A search that failed is made again when the same text is said again`() =
    coScenario { scope ->
      m Given "a search that fails for 'mob' once, then finds an app"
      val search =
        Search(scope, answers = mapOf("mob" to apps("a")), failingOnce = mutableSetOf("mob"))
      val viewModel = search.viewModel()

      m When "'mob' fails, and the screen is shown again with 'mob'"
      viewModel.onTyped("mob")
      scope.advanceTimeBy(300)
      scope.runCurrent()
      val shownAfterFailure = viewModel.shown.value
      viewModel.onTyped("mob")
      scope.advanceTimeBy(300)
      scope.runCurrent()

      m Then "no app was shown after the failure, and the app is after the second search"
      assertEquals(NoTypedApps, shownAfterFailure)
      assertEquals(TypedApps("mob", viewModel.shown.value.apps), viewModel.shown.value)
      assertEquals(listOf("a"), viewModel.shown.value.apps.map { it.packageName })
      assertEquals(listOf("mob:3@300", "mob:3@600"), search.asked)
    }

  @Test
  fun `The same text said again while its apps are on their way starts nothing over`() =
    coScenario { scope ->
      m Given "a search that is slow for 'mobi'"
      val slow = CompletableDeferred<List<App>>()
      val search = Search(scope, pending = mapOf("mobi" to slow))
      val viewModel = search.viewModel()

      m When "'mobi' is on its way and is said again, as when the phone is turned"
      viewModel.onTyped("mobi")
      scope.advanceTimeBy(300)
      scope.runCurrent()
      viewModel.onTyped("mobi")
      scope.advanceTimeBy(1_000)
      scope.runCurrent()
      m And "then with a space after it, which is the same search"
      viewModel.onTyped("mobi ")
      scope.advanceTimeBy(1_000)
      scope.runCurrent()
      slow.complete(apps("b"))
      scope.runCurrent()

      m Then "it was looked for once, and its app is shown"
      assertEquals(listOf("mobi:3@300"), search.asked)
      assertEquals(listOf("b"), viewModel.shown.value.apps.map { it.packageName })
    }

  @Test
  fun `Apps are the screen's own when it is shown again with the text they are for`() =
    coScenario { scope ->
      m Given "a search that finds an app for 'mob' and is slow for 'mobi'"
      val slow = CompletableDeferred<List<App>>()
      val search =
        Search(scope, answers = mapOf("mob" to apps("a")), pending = mapOf("mobi" to slow))
      val viewModel = search.viewModel()

      m When "'mob' is answered and the screen is shown again with a space after it"
      viewModel.onTyped("mob")
      scope.advanceTimeBy(300)
      scope.runCurrent()
      val carriedWithSpace = viewModel.carriedOver("mob ")
      m And "'mobi' is on its way when the phone is turned"
      viewModel.onTyped("mobi")
      scope.advanceTimeBy(300)
      scope.runCurrent()
      val carriedWhenTurned = viewModel.carriedOver("mobi")

      m Then "the apps of 'mob' were carried over neither time: they stay on screen"
      assertEquals(null, carriedWithSpace)
      assertEquals(null, carriedWhenTurned)
      assertEquals(listOf("a"), viewModel.shown.value.apps.map { it.packageName })
    }

  private fun apps(vararg packages: String) = packages.map { randomApp.copy(packageName = it) }

  /** A search that answers what it is told, at the virtual time of [scope]. */
  private class Search(
    private val scope: TestScope,
    private val answers: Map<String, List<App>> = emptyMap(),
    private val pending: Map<String, CompletableDeferred<List<App>>> = emptyMap(),
    private val failing: Set<String> = emptySet(),
    private val failingOnce: MutableSet<String> = mutableSetOf(),
  ) : SearchRepository {
    val asked = mutableListOf<String>()

    fun viewModel(): TypedAppsViewModel {
      Dispatchers.setMain(StandardTestDispatcher(scope.testScheduler))
      return TypedAppsViewModel(this)
    }

    override fun searchFirstApps(keyword: String, limit: Int): Flow<List<App>> = flow {
      asked += "$keyword:$limit@${scope.testScheduler.currentTime}"
      if (keyword in failing || failingOnce.remove(keyword)) throw IOException("timeout")
      emit(pending[keyword]?.await() ?: answers[keyword].orEmpty())
    }

    override fun searchApp(keyword: String): Flow<SearchAppResult> = emptyFlow()

    override fun getSearchHistory(): Flow<List<String>> = emptyFlow()

    override suspend fun addAppToSearchHistory(appName: String) = Unit

    override suspend fun removeAppFromSearchHistory(appName: String) = Unit

    override fun getAutoCompleteSuggestions(keyword: String): Flow<AutoCompleteResult> =
      emptyFlow()

    override fun getTopSearchedApps(): Flow<PopularAppSearchResult> = emptyFlow()
  }
}
