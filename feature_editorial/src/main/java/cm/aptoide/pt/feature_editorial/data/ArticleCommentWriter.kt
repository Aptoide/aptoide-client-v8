package cm.aptoide.pt.feature_editorial.data

import kotlinx.coroutines.flow.Flow

/** Whether the reader may write under an article. */
enum class CommentWriting {
  /** Nothing can be written here: the article shows what others wrote, and no more. */
  UNAVAILABLE,

  /** Whoever signs in may write. */
  SIGNED_OUT,
  READY,
}

/**
 * Writes the comments of the reader. A build binds one where it has an account to sign them
 * with, and none where it has not: what others wrote is then all there is.
 */
interface ArticleCommentWriter {

  /** The slug of each article the reader has just written under. */
  val changes: Flow<String>

  /** Whether the reader may write, which follows the account. */
  val writing: Flow<CommentWriting>

  /** Writes [body] under the article of [slug], signed with the name the reader chose. */
  suspend fun post(slug: String, body: String)

  companion object {
    /** The longest comment the service takes, in characters. */
    const val MAX_LENGTH = 2000
  }
}
