package com.aptoide.android.aptoidegames.appview

import androidx.lifecycle.viewModelScope
import cm.aptoide.pt.device_api.error.DeviceApiException
import cm.aptoide.pt.feature_account.domain.DisplayName
import cm.aptoide.pt.feature_account.domain.DisplayNames
import cm.aptoide.pt.feature_account.domain.SignedOutException
import cm.aptoide.pt.feature_apps.data.OwnReviewsRepository
import cm.aptoide.pt.feature_apps.domain.OwnReview
import cm.aptoide.pt.feature_apps.domain.OwnReviewDraft
import cm.aptoide.pt.feature_apps.domain.OwnReviewState
import cm.aptoide.pt.test.gherkin.scenario
import com.aptoide.android.aptoidegames.analytics.AnalyticsSender
import com.aptoide.android.aptoidegames.analytics.GenericAnalytics
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import java.io.IOException

/**
 * The reader's own review on the screen of an app, and the form it is written in: stars
 * are needed and a text is not, the first write asks for a name, and what stops a review
 * says what it was and keeps what was typed.
 */
@ExperimentalCoroutinesApi
internal class OwnReviewViewModelsTest {

  private class Reviews(told: OwnReviewState) : OwnReviewsRepository {
    val told = MutableStateFlow(told)
    val written = mutableListOf<Pair<String, OwnReviewDraft>>()
    val deleted = mutableListOf<String>()
    var failure: Exception? = null
    var before: suspend () -> Unit = {}

    override val changes: Flow<String> = emptyFlow()

    override fun of(packageName: String): Flow<OwnReviewState> = told

    override suspend fun write(packageName: String, draft: OwnReviewDraft) {
      before()
      failure?.let { throw it }
      written += packageName to draft
    }

    override suspend fun delete(packageName: String) {
      before()
      failure?.let { throw it }
      // What the app is told of the review comes later, as from the real one
      deleted += packageName
    }
  }

  private class Names(name: DisplayName) : DisplayNames {
    override val name = MutableStateFlow(name)
    var failure: Exception? = null

    override suspend fun choose(name: String?) {
      failure?.let { throw it }
      this.name.value =
        name?.takeIf { it.isNotBlank() }?.let { DisplayName.Named(it) } ?: DisplayName.Anonymous
    }

    override suspend fun forget() {
      name.value = DisplayName.NotAsked
    }
  }

  private class Form(
    told: OwnReviewState = OwnReviewState.None,
    name: DisplayName = DisplayName.Anonymous,
  ) {
    val reviews = Reviews(told)
    val names = Names(name)
    val events = mutableListOf<Pair<String, Map<String, Any?>?>>()
    val viewModel = ReviewFormViewModel(
      packageName = GAME,
      ownReviews = reviews,
      names = { names },
      analytics = GenericAnalytics(
        object : AnalyticsSender {
          override fun logEvent(name: String, params: Map<String, Any?>?) {
            events += name to params
          }
        }
      ),
    )
    val state get() = viewModel.uiState.value
  }

  private fun written(rating: Int = 4, title: String? = null, body: String = "Good") =
    OwnReviewState.Written(
      OwnReview(rating = rating, title = title, body = body, author = "Maria", date = "")
    )

  @BeforeEach
  fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

  @AfterEach
  fun tearDown() = Dispatchers.resetMain()

  @Test
  fun `The app shows what the reader may do about a review, as it changes`() = scenario {
    m Given "a build that binds no review writing, and a reader who is signed out"
    val unbound = OwnReviewViewModel(GAME, ownReviews = null)
    val reviews = Reviews(OwnReviewState.SignedOut)
    val viewModel = OwnReviewViewModel(GAME, reviews)
    val seen = mutableListOf(viewModel.uiState.value.own)

    m When "they sign in, having reviewed the app"
    reviews.told.value = OwnReviewState.Loading
    seen += viewModel.uiState.value.own
    reviews.told.value = written()
    seen += viewModel.uiState.value.own

    m Then "the app followed, and the build without it has nothing to show"
    assertEquals(listOf(OwnReviewState.SignedOut, OwnReviewState.Loading, written()), seen)
    assertEquals(OwnReviewUiState(own = OwnReviewState.Unavailable), unbound.uiState.value)
  }

  @Test
  fun `A review is deleted once, and one that could not be says so and stays`() = scenario {
    m Given "a reader shown their review, and another whose service fails"
    val reviews = Reviews(written())
    val viewModel = OwnReviewViewModel(GAME, reviews)
    val failing = Reviews(written()).apply { failure = IOException("offline") }
    val unlucky = OwnReviewViewModel(GAME, failing)

    m When "the first taps delete twice before the answer, and the second once"
    val answer = CompletableDeferred<Unit>()
    reviews.before = { answer.await() }
    viewModel.delete()
    viewModel.delete()
    val during = viewModel.uiState.value
    answer.complete(Unit)
    unlucky.delete()

    m Then "one delete was made, shown as on its way, and the review is gone"
    assertEquals(OwnReviewUiState(own = written(), deleting = true), during)
    assertEquals(listOf(GAME), reviews.deleted)
    assertEquals(OwnReviewUiState(own = OwnReviewState.None), viewModel.uiState.value)
    m And "the one that failed says so, with the review still there"
    assertEquals(
      OwnReviewUiState(own = written(), deleteFailed = true),
      unlucky.uiState.value,
    )
  }

  @Test
  fun `The form opens empty for a first review, and with the review to change`() = scenario {
    m Given "a reader with no review of the app, and one with a review of four stars"
    val first = Form(OwnReviewState.None)
    val again = Form(written(rating = 4, body = "Good"))

    m When "each opens the form"
    val opened = listOf(first.state, again.state)

    m Then "the first has nothing in it, and the second what was written"
    assertEquals(
      listOf(
        ReviewFormUiState.Editing(),
        ReviewFormUiState.Editing(rating = 4, body = "Good", changes = true),
      ),
      opened,
    )
  }

  @Test
  fun `Where nothing can be written the form closes, and it waits for what it cannot read`() =
    scenario {
      m Given "a build with no review writing, nobody signed in, and a review still unread"
      val unbound = ReviewFormViewModel(
        packageName = GAME,
        ownReviews = null,
        names = { null },
        analytics = GenericAnalytics(object : AnalyticsSender {}),
      )
      val forms = listOf(
        Form(OwnReviewState.Unavailable),
        Form(OwnReviewState.SignedOut),
        Form(OwnReviewState.Loading),
      )

      m When "the form is opened in each"
      val opened = listOf(unbound.uiState.value) + forms.map { it.state }

      m Then "the first three close, and the last waits"
      assertEquals(
        listOf(
          ReviewFormUiState.Closed,
          ReviewFormUiState.Closed,
          ReviewFormUiState.Closed,
          ReviewFormUiState.Loading,
        ),
        opened,
      )
    }

  @Test
  fun `A review that could not be read is not written over unseen`() = scenario {
    m Given "a reader whose review could not be read"
    val form = Form(OwnReviewState.Unknown)
    val failed = form.state

    m When "they try again, and it is read"
    form.reviews.told.value = written(rating = 2, body = "Meh")
    form.viewModel.load()

    // An empty form here would replace a review the reader was never shown
    m Then "the form said it failed, and opens with the review once it is known"
    assertEquals(ReviewFormUiState.LoadFailed, failed)
    assertEquals(
      ReviewFormUiState.Editing(rating = 2, body = "Meh", changes = true),
      form.state,
    )
  }

  @Test
  fun `Stars are needed, and a text is not`() = scenario {
    m Given "an empty form"
    val form = Form()

    m When "it is sent without stars, and then with three and no text"
    form.viewModel.send()
    val without = form.reviews.written.toList()
    form.viewModel.rate(3)
    form.viewModel.send()

    m Then "nothing went the first time, and three stars went the second"
    assertEquals(emptyList<Pair<String, OwnReviewDraft>>(), without)
    assertEquals(
      listOf(GAME to OwnReviewDraft(rating = 3, title = null, body = "")),
      form.reviews.written,
    )
    assertEquals(ReviewFormUiState.Sent, form.state)
    // That it happened, and nothing of what was said or by whom
    m And "that a review was sent is counted, with nothing of it"
    assertEquals(
      listOf<Pair<String, Map<String, Any?>?>>("review_sent" to emptyMap()),
      form.events,
    )
  }

  @Test
  fun `The first write asks for a name, and goes once one is chosen`() = scenario {
    m Given "a reader who was never asked for a name, with a review ready"
    val form = Form(name = DisplayName.NotAsked)
    form.viewModel.rate(5)
    form.viewModel.write("Loved it")

    m When "they send it, close the question, send it again, and answer Maria"
    form.viewModel.send()
    val asked = form.state
    form.viewModel.nameDismissed()
    val dismissed = form.state
    val sentUnnamed = form.reviews.written.toList()
    form.viewModel.send()
    form.viewModel.nameChosen("Maria")

    m Then "the question came, and closing it sent nothing and kept the review"
    assertEquals(
      ReviewFormUiState.Editing(rating = 5, body = "Loved it", asksName = true),
      asked,
    )
    assertEquals(ReviewFormUiState.Editing(rating = 5, body = "Loved it"), dismissed)
    assertEquals(emptyList<Pair<String, OwnReviewDraft>>(), sentUnnamed)
    m And "the name was kept and the review went"
    assertEquals(DisplayName.Named("Maria"), form.names.name.value)
    assertEquals(
      listOf(GAME to OwnReviewDraft(rating = 5, title = null, body = "Loved it")),
      form.reviews.written,
    )
    assertEquals(ReviewFormUiState.Sent, form.state)
  }

  @Test
  fun `A name that cannot be kept stops the review, which stays as typed`() = scenario {
    m Given "a reader asked for a name, on a phone that cannot keep one"
    val form = Form(name = DisplayName.NotAsked)
    form.names.failure = IOException("disk")
    form.viewModel.rate(5)
    form.viewModel.write("Loved it")
    form.viewModel.send()

    m When "they answer Maria"
    form.viewModel.nameChosen("Maria")

    // Sent all the same, it would go without the name they were just asked for
    m Then "nothing was sent, and the form says something went wrong"
    assertEquals(emptyList<Pair<String, OwnReviewDraft>>(), form.reviews.written)
    assertEquals(
      ReviewFormUiState.Editing(
        rating = 5,
        body = "Loved it",
        failure = ReviewFormFailure.UNEXPECTED,
      ),
      form.state,
    )
  }

  @Test
  fun `Stars are from one to five, whatever is asked`() = scenario {
    m Given "an empty form"
    val form = Form()

    m When "none and nine stars are given"
    form.viewModel.rate(0)
    val none = form.state
    form.viewModel.rate(9)

    m Then "they are one and five"
    assertEquals(
      listOf(ReviewFormUiState.Editing(rating = 1), ReviewFormUiState.Editing(rating = 5)),
      listOf(none, form.state),
    )
  }

  @Test
  fun `Changing a review keeps the title it had`() = scenario {
    m Given "a review written elsewhere, with a title this form does not show"
    val form = Form(written(rating = 4, title = "Great game", body = "Good"))

    m When "the stars are changed and it is sent"
    form.viewModel.rate(5)
    form.viewModel.send()

    m Then "the title went with it"
    assertEquals(
      listOf(GAME to OwnReviewDraft(rating = 5, title = "Great game", body = "Good")),
      form.reviews.written,
    )
  }

  @Test
  fun `What stops a review says what it was, and keeps what was typed`() = scenario {
    m Given "the limit of a day, a session ended or refused, no connection, and a surprise"
    val failures = listOf(
      DeviceApiException.RateLimited(null),
      SignedOutException(),
      DeviceApiException.Unauthorized(null),
      IOException("offline"),
      IllegalStateException("surprise"),
    )
    val forms = failures.map { failure -> Form().apply { reviews.failure = failure } }

    m When "a review is sent into each"
    forms.forEach {
      it.viewModel.rate(4)
      it.viewModel.write("Good")
      it.viewModel.send()
    }

    m Then "each says what stopped it, with the review as it was typed"
    assertEquals(
      listOf(
        ReviewFormFailure.DAILY_LIMIT,
        ReviewFormFailure.SIGNED_OUT,
        ReviewFormFailure.SIGNED_OUT,
        ReviewFormFailure.NO_CONNECTION,
        ReviewFormFailure.UNEXPECTED,
      ).map { ReviewFormUiState.Editing(rating = 4, body = "Good", failure = it) },
      forms.map { it.state },
    )
    m And "nothing was counted as sent"
    assertEquals(0, forms.sumOf { it.events.size })
  }

  @Test
  fun `A text is cut at what the service takes, by characters`() = scenario {
    m Given "a text of 4,100 letters, and one of 3,999 letters and two emoji"
    val long = "a".repeat(4_100)
    val emoji = "a".repeat(3_999) + "😀😀"
    val forms = listOf(Form(), Form())

    m When "each is typed"
    forms[0].viewModel.write(long)
    forms[1].viewModel.write(emoji)

    // The service counts an emoji as one: cut by the units of a string, half of one could stay
    m Then "the first keeps 4,000 letters, and the second its letters and one whole emoji"
    assertEquals(
      listOf("a".repeat(4_000), "a".repeat(3_999) + "😀"),
      forms.map { (it.state as ReviewFormUiState.Editing).body },
    )
  }

  @Test
  fun `While a review is on its way it is not sent again, nor changed`() = scenario {
    m Given "a review being sent, the answer not yet in"
    val form = Form()
    val answer = CompletableDeferred<Unit>()
    form.reviews.before = { answer.await() }
    form.viewModel.rate(4)
    form.viewModel.write("Good")
    form.viewModel.send()

    m When "send is tapped again and the review changed, and then the answer comes"
    form.viewModel.send()
    form.viewModel.rate(1)
    form.viewModel.write("Bad")
    val during = form.state
    answer.complete(Unit)

    m Then "it shows as on its way, unchanged, and one review went"
    assertEquals(ReviewFormUiState.Editing(rating = 4, body = "Good", busy = true), during)
    assertEquals(
      listOf(GAME to OwnReviewDraft(rating = 4, title = null, body = "Good")),
      form.reviews.written,
    )
  }

  @Test
  fun `A reader who leaves while a review is on its way still has it counted`() = scenario {
    m Given "a review being sent, the answer not yet in"
    val form = Form()
    val answer = CompletableDeferred<Unit>()
    form.reviews.before = { answer.await() }
    form.viewModel.rate(4)
    form.viewModel.send()

    m When "they leave the form, and the answer comes"
    form.viewModel.viewModelScope.cancel()
    answer.complete(Unit)

    m Then "the review went, and was counted"
    assertEquals(
      listOf(GAME to OwnReviewDraft(rating = 4, title = null, body = "")),
      form.reviews.written,
    )
    assertEquals(listOf("review_sent"), form.events.map { it.first })
  }

  private companion object {
    const val GAME = "com.some.game"
  }
}
