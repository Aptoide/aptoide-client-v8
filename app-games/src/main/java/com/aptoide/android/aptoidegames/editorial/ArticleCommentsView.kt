package com.aptoide.android.aptoidegames.editorial

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.material.OutlinedTextField
import androidx.compose.material.Text
import androidx.compose.material.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import cm.aptoide.pt.feature_editorial.data.ArticleCommentWriter
import cm.aptoide.pt.feature_editorial.data.CommentWriting
import cm.aptoide.pt.feature_editorial.domain.ArticleComment
import cm.aptoide.pt.feature_editorial.presentation.ArticleCommentsUiState
import com.aptoide.android.aptoidegames.DateUtils
import com.aptoide.android.aptoidegames.R
import com.aptoide.android.aptoidegames.design_system.IndeterminateCircularLoading
import com.aptoide.android.aptoidegames.design_system.PrimaryButton
import com.aptoide.android.aptoidegames.design_system.PrimarySmallOutlinedButton
import com.aptoide.android.aptoidegames.design_system.announced
import com.aptoide.android.aptoidegames.design_system.asHeading
import com.aptoide.android.aptoidegames.paging.asksForMore
import com.aptoide.android.aptoidegames.paging.moreRow
import com.aptoide.android.aptoidegames.paging.moreRowItem
import com.aptoide.android.aptoidegames.theme.AGTypography
import com.aptoide.android.aptoidegames.theme.Palette
import kotlinx.coroutines.flow.collectLatest

/**
 * Whether the comments of an article ask by themselves for the ones after those shown: as
 * any list that pages does, and only once there are comments to show. The first ones come
 * with the article, without being asked for from here.
 */
internal fun ArticleCommentsUiState.asksForMore(nearsItsEnd: Boolean): Boolean =
  comments.isNotEmpty() && asksForMore(nearsItsEnd, hasMore, loadingMore, loadMoreFailed)

internal enum class CommentsHeading { COUNT, BE_THE_FIRST }

/** What the end of an article shows of its comments, when it shows anything of them. */
internal data class CommentsSection(val heading: CommentsHeading, val showsBox: Boolean)

/**
 * What the end of an article shows of comments: null for nothing at all.
 *
 * Its comments under their count, when it has some. With a way to write, also the box to
 * write in, and for an article known to have none an invitation to be the first. Not while
 * the first comments have not come, nor when they failed to: an invitation over comments
 * not read yet would be taken back a moment later.
 */
internal fun commentsSection(
  comments: ArticleCommentsUiState?,
  writing: CommentWriting,
): CommentsSection? {
  if (comments == null) return null
  val showsBox = writing != CommentWriting.UNAVAILABLE
  if (comments.comments.isNotEmpty()) return CommentsSection(CommentsHeading.COUNT, showsBox)
  val read = !comments.hasMore && !comments.loadingMore && !comments.loadMoreFailed
  return CommentsSection(CommentsHeading.BE_THE_FIRST, showsBox = true)
    .takeIf { read && showsBox }
}

/**
 * What readers wrote under an article, at the end of it: how many comments there are, and
 * each of them, and where the reader may write, the [box] to write one in. Nothing at all
 * where [commentsSection] says so: comments are an addition to the article, never a reason
 * to show it loading or failing. [room] is the height the list has to show itself in, which
 * the keyboard takes from.
 */
internal fun LazyListScope.articleComments(
  comments: ArticleCommentsUiState?,
  onLoadMore: () -> Unit,
  room: () -> Int,
  box: CommentBoxUiState = CommentBoxUiState(),
  onWrite: (String) -> Unit = {},
  onSend: () -> Unit = {},
  onSignIn: () -> Unit = {},
) {
  if (comments == null) return
  val section = commentsSection(comments, box.writing) ?: return
  item {
    // The service counts them all. Should it not say, those read so far are all there is
    val count = comments.total ?: comments.comments.size
    Text(
      text = when (section.heading) {
        CommentsHeading.COUNT ->
          pluralStringResource(R.plurals.editorial_comments_count, count, count)

        CommentsHeading.BE_THE_FIRST -> stringResource(R.string.editorial_comments_first_title)
      },
      style = AGTypography.InputsL,
      color = Palette.White,
      modifier = Modifier
        .fillMaxWidth()
        .background(color = Palette.Black)
        .padding(top = 32.dp, bottom = 8.dp)
        .padding(horizontal = 16.dp)
        .asHeading()
    )
  }
  if (section.showsBox) {
    item {
      CommentBox(
        box = box,
        onWrite = onWrite,
        onSend = onSend,
        onSignIn = onSignIn,
        room = room,
        modifier = Modifier
          .fillMaxWidth()
          .background(color = Palette.Black)
          .padding(vertical = 8.dp, horizontal = 16.dp)
      )
    }
  }
  items(comments.comments) { comment ->
    ArticleCommentView(
      comment = comment,
      modifier = Modifier
        .fillMaxWidth()
        .background(color = Palette.Black)
        .padding(vertical = 8.dp, horizontal = 16.dp)
    )
  }
  moreRowItem(
    row = moreRow(comments.loadingMore, comments.loadMoreFailed),
    onRetry = onLoadMore,
  )
}

/**
 * Where the reader writes under the article: the way to sign in for whoever is not, and
 * for whoever is, a text of up to [ArticleCommentWriter.MAX_LENGTH] characters and its
 * count, with what stopped the last one sent, if anything did.
 */
@Composable
private fun CommentBox(
  box: CommentBoxUiState,
  onWrite: (String) -> Unit,
  onSend: () -> Unit,
  onSignIn: () -> Unit,
  room: () -> Int,
  modifier: Modifier = Modifier,
) {
  // The keyboard takes the room under the field being written in: the counter and the
  // button are brought along as the list loses that room, and as the field grows with what
  // is written, so that it can be sent from there.
  val whole = remember { BringIntoViewRequester() }
  var focused by remember { mutableStateOf(false) }
  var own by remember { mutableIntStateOf(0) }
  val roomNow by rememberUpdatedState(room)
  LaunchedEffect(focused) {
    if (!focused) return@LaunchedEffect
    var roomBefore = Int.MAX_VALUE
    var ownBefore = 0
    // Read here and not while composing: the list tells of itself at every step of a scroll
    snapshotFlow { roomNow() to own }.collectLatest { (room, own) ->
      val comes = boxComesIntoView(room, own, roomBefore, ownBefore)
      roomBefore = room
      ownBefore = own
      if (comes) {
        // Asked a frame later: the list has to have been laid out in the room now left to it.
        withFrameNanos {}
        whole.bringIntoView()
      }
    }
  }
  Column(
    // Before the padding it is given, so that the room under the button comes with it
    modifier = Modifier
      .bringIntoViewRequester(whole)
      .onSizeChanged { own = it.height }
      .then(modifier),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    CommentBoxContent(
      box = box,
      onWrite = onWrite,
      onSend = onSend,
      onSignIn = onSignIn,
      onFocused = { focused = it },
    )
  }
}

/**
 * Whether the box is called into view, now that the list has [room] to show itself in and the
 * box is [own] tall. Only when it has less room to spare than it had: whoever closes the
 * keyboard after scrolling away to read is not pulled back to it. And only when it fits: of
 * a box taller than the room left the top would be shown, and the line being written hidden,
 * which the field sees to by itself.
 */
internal fun boxComesIntoView(
  room: Int,
  own: Int,
  roomBefore: Int,
  ownBefore: Int,
): Boolean = (room < roomBefore || own > ownBefore) && own <= room

@Composable
private fun CommentBoxContent(
  box: CommentBoxUiState,
  onWrite: (String) -> Unit,
  onSend: () -> Unit,
  onSignIn: () -> Unit,
  onFocused: (Boolean) -> Unit,
) {
  when (box.writing) {
    CommentWriting.UNAVAILABLE -> Unit

    CommentWriting.SIGNED_OUT -> PrimarySmallOutlinedButton(
      modifier = Modifier.fillMaxWidth(),
      onClick = onSignIn,
      title = stringResource(R.string.editorial_comment_sign_in_button),
    )

    CommentWriting.READY -> {
      // A field taken away while written in does not say that it lost the focus
      DisposableEffect(Unit) { onDispose { onFocused(false) } }
      OutlinedTextField(
        modifier = Modifier
          .fillMaxWidth()
          .heightIn(min = 96.dp, max = 160.dp)
          .onFocusChanged { onFocused(it.isFocused) },
        value = box.body,
        onValueChange = onWrite,
        enabled = !box.busy,
        label = { Text(text = stringResource(R.string.editorial_comment_box_label)) },
        placeholder = {
          Text(
            text = stringResource(R.string.editorial_comment_box_hint),
            style = AGTypography.DescriptionGames,
            color = Palette.GreyLight,
          )
        },
        shape = RectangleShape,
        textStyle = AGTypography.DescriptionGames.copy(color = Palette.White),
        colors = TextFieldDefaults.outlinedTextFieldColors(
          textColor = Palette.White,
          cursorColor = Palette.White,
          focusedBorderColor = Palette.White,
          unfocusedBorderColor = Palette.White,
          focusedLabelColor = Palette.White,
          unfocusedLabelColor = Palette.GreyLight,
        ),
      )
      val written = box.body.codePointCount(0, box.body.length)
      val counter = stringResource(
        R.string.editorial_comment_box_counter_talkback,
        written,
        ArticleCommentWriter.MAX_LENGTH,
      )
      Text(
        modifier = Modifier
          .fillMaxWidth()
          .semantics { contentDescription = counter },
        text = stringResource(
          R.string.editorial_comment_box_counter,
          written,
          ArticleCommentWriter.MAX_LENGTH,
        ),
        style = AGTypography.Body,
        color = Palette.GreyLight,
        textAlign = TextAlign.End,
      )
      if (box.sent) {
        Text(
          modifier = Modifier.announced(),
          text = stringResource(R.string.editorial_comment_box_sent_message),
          style = AGTypography.Body,
          color = Palette.GreyLight,
        )
      }
      box.failure?.let {
        Text(
          modifier = Modifier.announced(),
          text = stringResource(
            when (it) {
              CommentFailure.DAILY_LIMIT -> R.string.editorial_comment_failure_daily_limit_body
              CommentFailure.SIGNED_OUT -> R.string.account_failure_signed_out_body
              CommentFailure.NO_CONNECTION -> R.string.account_failure_no_connection_body
              CommentFailure.UNEXPECTED -> R.string.account_failure_unexpected_body
            }
          ),
          style = AGTypography.Body,
          color = Palette.Error,
        )
      }
      if (box.busy) {
        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
          IndeterminateCircularLoading(color = Palette.Primary)
        }
      } else {
        PrimaryButton(
          modifier = Modifier.fillMaxWidth(),
          onClick = onSend,
          enabled = box.canSend,
          title = stringResource(R.string.editorial_comment_box_send_button),
        )
      }
    }
  }
}

@Composable
private fun ArticleCommentView(
  comment: ArticleComment,
  modifier: Modifier = Modifier,
) = Column(
  modifier = modifier,
  verticalArrangement = Arrangement.spacedBy(4.dp),
) {
  Text(
    text = comment.author ?: stringResource(R.string.editorial_comment_anonymous),
    style = AGTypography.BodyBold,
    color = Palette.White,
  )
  val context = LocalContext.current
  val written = listOfNotNull(
    comment.date.takeIf { it.isNotBlank() }?.let { DateUtils.getTimeDiffString(context, it) },
    stringResource(R.string.editorial_comment_edited).takeIf { comment.edited },
  ).joinToString(separator = " · ")
  if (written.isNotEmpty()) {
    Text(text = written, style = AGTypography.SmallGames, color = Palette.White)
  }
  // What a reader wrote is shown as written: nothing in it is a mark or a link
  Text(text = comment.body, style = AGTypography.ArticleText, color = Palette.White)
}
