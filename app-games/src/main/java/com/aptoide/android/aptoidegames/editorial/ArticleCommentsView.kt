package com.aptoide.android.aptoidegames.editorial

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import cm.aptoide.pt.feature_editorial.domain.ArticleComment
import cm.aptoide.pt.feature_editorial.presentation.ArticleCommentsUiState
import com.aptoide.android.aptoidegames.DateUtils
import com.aptoide.android.aptoidegames.R
import com.aptoide.android.aptoidegames.paging.asksForMore
import com.aptoide.android.aptoidegames.paging.moreRow
import com.aptoide.android.aptoidegames.paging.moreRowItem
import com.aptoide.android.aptoidegames.theme.AGTypography
import com.aptoide.android.aptoidegames.theme.Palette

/**
 * Whether the comments of an article ask by themselves for the ones after those shown: as
 * any list that pages does, and only once there are comments to show. The first ones come
 * with the article, without being asked for from here.
 */
internal fun ArticleCommentsUiState.asksForMore(nearsItsEnd: Boolean): Boolean =
  comments.isNotEmpty() && asksForMore(nearsItsEnd, hasMore, loadingMore, loadMoreFailed)

/**
 * What readers wrote under an article, at the end of it: how many comments there are, and
 * each of them. Nothing at all for an article without comments, for one whose backend has
 * none, and while the first ones have not come: they are an addition to the article, never
 * a reason to show it loading or failing.
 */
internal fun LazyListScope.articleComments(
  comments: ArticleCommentsUiState?,
  onLoadMore: () -> Unit,
) {
  if (comments == null || comments.comments.isEmpty()) return
  item {
    // The service counts them all. Should it not say, those read so far are all there is
    val count = comments.total ?: comments.comments.size
    Text(
      text = pluralStringResource(R.plurals.editorial_comments_count, count, count),
      style = AGTypography.InputsL,
      color = Palette.White,
      modifier = Modifier
        .fillMaxWidth()
        .background(color = Palette.Black)
        .padding(top = 32.dp, bottom = 8.dp)
        .padding(horizontal = 16.dp)
    )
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
