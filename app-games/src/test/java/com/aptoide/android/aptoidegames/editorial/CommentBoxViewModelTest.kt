package com.aptoide.android.aptoidegames.editorial

import androidx.lifecycle.viewModelScope
import cm.aptoide.pt.device_api.error.DeviceApiException
import cm.aptoide.pt.feature_account.domain.DisplayName
import cm.aptoide.pt.feature_account.domain.DisplayNames
import cm.aptoide.pt.feature_account.domain.SignedOutException
import cm.aptoide.pt.feature_editorial.data.ArticleCommentWriter
import cm.aptoide.pt.feature_editorial.data.CommentWriting
import cm.aptoide.pt.feature_editorial.domain.ArticleComment
import cm.aptoide.pt.feature_editorial.presentation.ArticleCommentsUiState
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
 * Where a reader writes under an article: something must be said, the first comment asks
 * for a name, and what stops a comment says what it was and keeps what was typed.
 */
@ExperimentalCoroutinesApi
internal class CommentBoxViewModelTest {

  private class Writer(writing: CommentWriting = CommentWriting.READY) : ArticleCommentWriter {
    override val writing = MutableStateFlow(writing)
    override val changes: Flow<String> = emptyFlow()
    val posted = mutableListOf<Pair<String, String>>()
    var failure: Exception? = null
    var before: suspend () -> Unit = {}

    override suspend fun post(slug: String, body: String) {
      before()
      failure?.let { throw it }
      posted += slug to body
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

  private class Box(
    writing: CommentWriting = CommentWriting.READY,
    name: DisplayName = DisplayName.Anonymous,
  ) {
    val writer = Writer(writing)
    val names = Names(name)
    val events = mutableListOf<Pair<String, Map<String, Any?>?>>()
    val viewModel = CommentBoxViewModel(
      slug = ARTICLE,
      writer = writer,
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

  private fun comment(id: String) =
    ArticleComment(id = id, author = null, body = "Body of $id", date = "", edited = false)

  @BeforeEach
  fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

  @AfterEach
  fun tearDown() = Dispatchers.resetMain()

  @Test
  fun `The box follows whether the reader may write, and a build without it has none`() =
    scenario {
      m Given "a build that binds no comment writing, and a reader who is signed out"
      val unbound = CommentBoxViewModel(
        slug = ARTICLE,
        writer = null,
        names = { null },
        analytics = GenericAnalytics(object : AnalyticsSender {}),
      )
      val box = Box(CommentWriting.SIGNED_OUT)
      val before = box.state

      m When "they sign in"
      box.writer.writing.value = CommentWriting.READY

      m Then "the box went from asking for a sign-in to ready, and the other has none"
      assertEquals(CommentBoxUiState(writing = CommentWriting.SIGNED_OUT), before)
      assertEquals(CommentBoxUiState(writing = CommentWriting.READY), box.state)
      assertEquals(CommentBoxUiState(writing = CommentWriting.UNAVAILABLE), unbound.uiState.value)
    }

  @Test
  fun `Something must be said, and what was sent leaves the box empty`() = scenario {
    m Given "an empty box"
    val box = Box()

    m When "it is sent empty, with spaces only, and then with a comment"
    box.viewModel.send()
    box.viewModel.write("   ")
    box.viewModel.send()
    val nothing = box.writer.posted.toList()
    box.viewModel.write("Running great")
    box.viewModel.send()

    m Then "nothing went the first two times, and the comment went the third"
    assertEquals(emptyList<Pair<String, String>>(), nothing)
    assertEquals(listOf(ARTICLE to "Running great"), box.writer.posted)
    // Should the comments fail to be read again, this is all that tells it went
    m And "the box is empty again and says the comment went, until another is started"
    assertEquals(CommentBoxUiState(writing = CommentWriting.READY, sent = true), box.state)
    box.viewModel.write("And")
    assertEquals(CommentBoxUiState(writing = CommentWriting.READY, body = "And"), box.state)
    // That it happened, and nothing of what was said, where, or by whom
    m And "that a comment was sent is counted, with nothing of it"
    assertEquals(
      listOf<Pair<String, Map<String, Any?>?>>("comment_sent" to emptyMap()),
      box.events,
    )
  }

  @Test
  fun `The first comment asks for a name, and goes once one is chosen`() = scenario {
    m Given "a reader who was never asked for a name, with a comment typed"
    val box = Box(name = DisplayName.NotAsked)
    box.viewModel.write("First!")

    m When "they send it, twice, close the question, send it again, and answer Maria"
    box.viewModel.send()
    box.viewModel.send()
    val asked = box.state
    box.viewModel.nameDismissed()
    val dismissed = box.state
    val sentUnnamed = box.writer.posted.toList()
    box.viewModel.send()
    box.viewModel.nameChosen("Maria")

    m Then "the question came, and closing it sent nothing and kept the comment"
    assertEquals(
      CommentBoxUiState(writing = CommentWriting.READY, body = "First!", asksName = true),
      asked,
    )
    assertEquals(CommentBoxUiState(writing = CommentWriting.READY, body = "First!"), dismissed)
    assertEquals(emptyList<Pair<String, String>>(), sentUnnamed)
    m And "the name was kept and the comment went"
    assertEquals(DisplayName.Named("Maria"), box.names.name.value)
    assertEquals(listOf(ARTICLE to "First!"), box.writer.posted)
  }

  @Test
  fun `No name is an answer too, and the comment goes without one`() = scenario {
    m Given "two readers asked for a name, each with a comment typed"
    val boxes = listOf(Box(name = DisplayName.NotAsked), Box(name = DisplayName.NotAsked))
    boxes.forEach {
      it.viewModel.write("First!")
      it.viewModel.send()
    }

    m When "one saves an empty name, and the other none at all"
    boxes[0].viewModel.nameChosen("  ")
    boxes[1].viewModel.nameChosen(null)

    m Then "both are anonymous from now on, and both comments went"
    assertEquals(List(2) { DisplayName.Anonymous }, boxes.map { it.names.name.value })
    assertEquals(List(2) { listOf(ARTICLE to "First!") }, boxes.map { it.writer.posted })
  }

  @Test
  fun `What was typed goes with a reader who signs out`() = scenario {
    m Given "a reader with a comment typed, and one told of the limit of a day"
    val typed = Box().apply { viewModel.write("Mine alone") }
    val limited = Box().apply {
      writer.failure = DeviceApiException.RateLimited(null)
      viewModel.write("Mine alone")
      viewModel.send()
    }

    m When "each signs out, and someone signs in"
    val after = listOf(typed, limited).map {
      it.writer.writing.value = CommentWriting.SIGNED_OUT
      val signedOut = it.state
      it.writer.writing.value = CommentWriting.READY
      signedOut to it.state
    }

    // Kept, it would be shown to whoever signs in next on this phone
    m Then "the box asked for a sign-in, and came back empty"
    assertEquals(
      List(2) {
        CommentBoxUiState(writing = CommentWriting.SIGNED_OUT) to
          CommentBoxUiState(writing = CommentWriting.READY)
      },
      after,
    )
  }

  @Test
  fun `A session that ends under a comment leaves it for when they sign in again`() =
    scenario {
      m Given "a comment sent into a session that ended: told before, and after, it failed"
      val before = Box().apply {
        writer.before = {
          writer.writing.value = CommentWriting.SIGNED_OUT
          throw SignedOutException()
        }
      }
      val after = Box().apply { writer.failure = DeviceApiException.Unauthorized(null) }
      listOf(before, after).forEach {
        it.viewModel.write("Running great")
        it.viewModel.send()
      }
      after.writer.writing.value = CommentWriting.SIGNED_OUT

      m When "the reader signs in again"
      listOf(before, after).forEach { it.writer.writing.value = CommentWriting.READY }

      m Then "the comment is there as typed, with nothing said of what stopped it"
      assertEquals(
        List(2) { CommentBoxUiState(writing = CommentWriting.READY, body = "Running great") },
        listOf(before, after).map { it.state },
      )
    }

  @Test
  fun `A reader who leaves while a comment is on its way still has it counted`() = scenario {
    m Given "a comment being sent, the answer not yet in"
    val box = Box()
    val answer = CompletableDeferred<Unit>()
    box.writer.before = { answer.await() }
    box.viewModel.write("First!")
    box.viewModel.send()

    m When "they leave the article, and the answer comes"
    box.viewModel.viewModelScope.cancel()
    answer.complete(Unit)

    m Then "the comment went, and was counted"
    assertEquals(listOf(ARTICLE to "First!"), box.writer.posted)
    assertEquals(listOf("comment_sent"), box.events.map { it.first })
  }

  @Test
  fun `A name that cannot be kept stops the comment, which stays as typed`() = scenario {
    m Given "a reader asked for a name, on a phone that cannot keep one"
    val box = Box(name = DisplayName.NotAsked)
    box.names.failure = IOException("disk")
    box.viewModel.write("First!")
    box.viewModel.send()

    m When "they answer Maria"
    box.viewModel.nameChosen("Maria")

    // Sent all the same, it would go without the name they were just asked for
    m Then "nothing was sent, and the box says something went wrong"
    assertEquals(emptyList<Pair<String, String>>(), box.writer.posted)
    assertEquals(
      CommentBoxUiState(
        writing = CommentWriting.READY,
        body = "First!",
        failure = CommentFailure.UNEXPECTED,
      ),
      box.state,
    )
  }

  @Test
  fun `What stops a comment says what it was, and keeps what was typed`() = scenario {
    m Given "the limit of a day, a session ended or refused, no connection, and a surprise"
    val failures = listOf(
      DeviceApiException.RateLimited(null),
      SignedOutException(),
      DeviceApiException.Unauthorized(null),
      IOException("offline"),
      IllegalStateException("surprise"),
    )
    val boxes = failures.map { failure -> Box().apply { writer.failure = failure } }

    m When "a comment is sent into each"
    boxes.forEach {
      it.viewModel.write("First!")
      it.viewModel.send()
    }

    m Then "each says what stopped it, with the comment as it was typed"
    assertEquals(
      listOf(
        CommentFailure.DAILY_LIMIT,
        CommentFailure.SIGNED_OUT,
        CommentFailure.SIGNED_OUT,
        CommentFailure.NO_CONNECTION,
        CommentFailure.UNEXPECTED,
      ).map {
        CommentBoxUiState(writing = CommentWriting.READY, body = "First!", failure = it)
      },
      boxes.map { it.state },
    )
    m And "nothing was counted as sent"
    assertEquals(0, boxes.sumOf { it.events.size })
  }

  @Test
  fun `A comment is cut at what the service takes, by characters`() = scenario {
    m Given "a text of 2,100 letters, and one of 1,999 letters and two emoji"
    val boxes = listOf(Box(), Box())

    m When "each is typed"
    boxes[0].viewModel.write("a".repeat(2_100))
    boxes[1].viewModel.write("a".repeat(1_999) + "😀😀")

    // The service counts an emoji as one: cut by the units of a string, half of one could stay
    m Then "the first keeps 2,000 letters, and the second its letters and one whole emoji"
    assertEquals(
      listOf("a".repeat(2_000), "a".repeat(1_999) + "😀"),
      boxes.map { it.state.body },
    )
  }

  @Test
  fun `While a comment is on its way it is not sent again, nor changed`() = scenario {
    m Given "a comment being sent, the answer not yet in"
    val box = Box()
    val answer = CompletableDeferred<Unit>()
    box.writer.before = { answer.await() }
    box.viewModel.write("First!")
    box.viewModel.send()

    m When "send is tapped again and the comment changed, and then the answer comes"
    box.viewModel.send()
    box.viewModel.write("Second!")
    val during = box.state
    answer.complete(Unit)

    m Then "it shows as on its way, unchanged, and one comment went"
    assertEquals(
      CommentBoxUiState(writing = CommentWriting.READY, body = "First!", busy = true),
      during,
    )
    assertEquals(listOf(ARTICLE to "First!"), box.writer.posted)
  }

  @Test
  fun `What the end of an article shows of comments, and of the way to write one`() = scenario {
    m Given "comments unread, none, one, a first read that failed, and a backend without any"
    val unread = ArticleCommentsUiState(hasMore = true, loadingMore = true)
    val none = ArticleCommentsUiState(total = 0)
    val one = ArticleCommentsUiState(comments = listOf(comment("c1")), total = 1)
    val failed = ArticleCommentsUiState(hasMore = true, loadMoreFailed = true)

    m When "each is worked out for a reader who may write, and for one who may not"
    val may = listOf(unread, none, one, failed, null).map {
      commentsSection(it, CommentWriting.READY)
    }
    val mayNot = listOf(unread, none, one, failed, null).map {
      commentsSection(it, CommentWriting.UNAVAILABLE)
    }

    // An invitation over comments not read yet would be taken back a moment later
    m Then "who may write is invited to be the first only once it is known there are none"
    assertEquals(
      listOf(
        null,
        CommentsSection(CommentsHeading.BE_THE_FIRST, showsBox = true),
        CommentsSection(CommentsHeading.COUNT, showsBox = true),
        null,
        null,
      ),
      may,
    )
    m And "who may not sees what the article showed before: its comments, or nothing"
    assertEquals(
      listOf(null, null, CommentsSection(CommentsHeading.COUNT, showsBox = false), null, null),
      mayNot,
    )
    m And "who is signed out sees what a reader who may write sees: the box asks them in"
    assertEquals(
      may,
      listOf(unread, none, one, failed, null).map {
        commentsSection(it, CommentWriting.SIGNED_OUT)
      },
    )
  }

  private companion object {
    const val ARTICLE = "an-article"
  }
}
