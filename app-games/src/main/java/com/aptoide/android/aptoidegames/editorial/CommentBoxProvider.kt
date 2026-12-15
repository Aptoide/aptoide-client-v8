package com.aptoide.android.aptoidegames.editorial

import androidx.compose.runtime.Composable
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import cm.aptoide.pt.feature_account.domain.DisplayNames
import cm.aptoide.pt.feature_editorial.data.ArticleCommentWriter
import com.aptoide.android.aptoidegames.account.AccountGate
import com.aptoide.android.aptoidegames.analytics.GenericAnalytics
import dagger.hilt.android.lifecycle.HiltViewModel
import java.util.Optional
import javax.inject.Inject
import kotlin.jvm.optionals.getOrNull

@HiltViewModel
internal class CommentWritingInjectionsProvider @Inject constructor(
  writer: Optional<ArticleCommentWriter>,
  private val gate: AccountGate,
  val analytics: GenericAnalytics,
) : ViewModel() {
  /** Null in a build that binds no account to sign a comment with, as the Play build. */
  val writer: ArticleCommentWriter? = writer.getOrNull()

  /** Where the name comments are signed with is kept. Null where there is no account. */
  suspend fun names(): DisplayNames? = gate.names()
}

/** The box a comment is written in, under the article of [slug]. */
@Composable
internal fun rememberCommentBox(slug: String): CommentBoxViewModel {
  val injectionsProvider = hiltViewModel<CommentWritingInjectionsProvider>()
  return viewModel(
    key = "commentBox/$slug",
    factory = object : ViewModelProvider.Factory {
      override fun <T : ViewModel> create(modelClass: Class<T>): T {
        @Suppress("UNCHECKED_CAST")
        return CommentBoxViewModel(
          slug = slug,
          writer = injectionsProvider.writer,
          names = injectionsProvider::names,
          analytics = injectionsProvider.analytics,
        ) as T
      }
    }
  )
}
