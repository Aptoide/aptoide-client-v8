package cm.aptoide.pt.feature_editorial.domain

import cm.aptoide.pt.device_api.paging.Pager

/** What a reader wrote under an article. */
data class ArticleComment(
  val id: String,
  /** The name the reader signed with, null for one who gave none. */
  val author: String?,
  val body: String,
  /** When it was written, in the format of [Article.date]; empty when not known. */
  val date: String,
  /** Whether its author changed it after writing it. */
  val edited: Boolean,
)

/**
 * The comments of one article, newest first: its [pager] reads them a page at a time, and
 * [total] is how many the article has in all, known once a page was read and null before.
 */
class ArticleComments(
  val pager: Pager<ArticleComment>,
  private val counted: () -> Int?,
) {
  val total: Int? get() = counted()
}
