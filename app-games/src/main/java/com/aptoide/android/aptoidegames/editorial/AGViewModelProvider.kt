package com.aptoide.android.aptoidegames.editorial

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import cm.aptoide.pt.aptoide_network.di.V7Backend
import cm.aptoide.pt.aptoide_network.domain.UrlsCache
import cm.aptoide.pt.extensions.runPreviewable
import cm.aptoide.pt.feature_editorial.data.EditorialRepository
import cm.aptoide.pt.feature_editorial.di.DefaultEditorialUrl
import cm.aptoide.pt.feature_editorial.domain.ArticleMeta
import cm.aptoide.pt.feature_editorial.domain.randomArticleMeta
import cm.aptoide.pt.feature_editorial.domain.usecase.ArticleUseCase
import cm.aptoide.pt.feature_editorial.domain.usecase.ArticlesMetaUseCase
import cm.aptoide.pt.feature_editorial.domain.usecase.RelatedArticlesMetaUseCase
import cm.aptoide.pt.feature_editorial.presentation.ArticleCommentsUiState
import cm.aptoide.pt.feature_editorial.presentation.ArticleCommentsViewModel
import cm.aptoide.pt.feature_editorial.presentation.ArticleListUiState
import cm.aptoide.pt.feature_editorial.presentation.EditorialViewModel
import cm.aptoide.pt.feature_editorial.presentation.EditorialsListViewModel
import cm.aptoide.pt.feature_editorial.presentation.RelatedEditorialsCardViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.emptyFlow
import javax.inject.Inject

@HiltViewModel
internal class AGInjectionsProvider @Inject constructor(
  editorialRepository: EditorialRepository,
  @V7Backend v7Repository: EditorialRepository,
  urlsCache: UrlsCache,
  @DefaultEditorialUrl defaultEditorialUrl: String,
  val articleUseCase: ArticleUseCase,
) : ViewModel() {

  val editorialRepository: EditorialRepository = AGEditorialRepository(editorialRepository)

  val articlesMetaUseCase =
    ArticlesMetaUseCase(this.editorialRepository, urlsCache, defaultEditorialUrl)
  val relatedArticlesMetaUseCase =
    RelatedArticlesMetaUseCase(this.editorialRepository, urlsCache)

  // What the v7 home places is v7's, whatever the other lists of articles read: its rows
  // name their articles by the tags and the card ids of v7
  val v7ArticlesMetaUseCase =
    ArticlesMetaUseCase(AGEditorialRepository(v7Repository), urlsCache, defaultEditorialUrl)
}

/** A list of articles on its screen, with the ways to read it again and to read on. */
data class EditorialListState(
  val uiState: ArticleListUiState,
  val reload: () -> Unit,
  /** For a list that pages to call as it nears its end. Does nothing in any other. */
  val loadMore: () -> Unit,
)

/**
 * The articles of [tag]. A list the v7 home places [readsV7] always, as do the articles it
 * opens. Any other reads what the build reads its articles from.
 */
@Composable
fun rememberEditorialListState(
  tag: String,
  subtype: String? = null,
  salt: String? = null,
  readsV7: Boolean = false,
): EditorialListState = runPreviewable(
  preview = {
    EditorialListState(
      uiState = ArticleListUiState.Idle(List((0..50).random()) { randomArticleMeta }),
      reload = {},
      loadMore = {},
    )
  },
  real = {
    val injectionsProvider = hiltViewModel<AGInjectionsProvider>()
    val vm: EditorialsListViewModel = viewModel(
      // Two lists of one tag that read different backends are two lists
      key = (if (readsV7) "v7/" else "") + tag + subtype + salt,
      factory = object : ViewModelProvider.Factory {
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
          @Suppress("UNCHECKED_CAST")
          return EditorialsListViewModel(
            tag = tag,
            subtype = subtype,
            articlesMetaUseCase = if (readsV7) {
              injectionsProvider.v7ArticlesMetaUseCase
            } else {
              injectionsProvider.articlesMetaUseCase
            },
          ) as T
        }
      }
    )
    val uiState by vm.uiState.collectAsState()
    EditorialListState(uiState = uiState, reload = vm::reload, loadMore = vm::loadMore)
  }
)

/**
 * What readers wrote under the article of [slug], and the way to read on: null where the
 * build reads its articles from a backend without comments, and until there is an answer.
 */
@Composable
internal fun rememberArticleComments(slug: String): Pair<ArticleCommentsUiState?, () -> Unit> =
  runPreviewable(
    preview = { null to {} },
    real = {
      val injectionsProvider = hiltViewModel<AGInjectionsProvider>()
      val writer = hiltViewModel<CommentWritingInjectionsProvider>().writer
      val vm: ArticleCommentsViewModel = viewModel(
        key = "comments/$slug",
        factory = object : ViewModelProvider.Factory {
          override fun <T : ViewModel> create(modelClass: Class<T>): T {
            @Suppress("UNCHECKED_CAST")
            return ArticleCommentsViewModel(
              slug = slug,
              editorialRepository = injectionsProvider.editorialRepository,
              // The comments are read again when the reader writes one under the article
              changes = writer?.changes ?: emptyFlow(),
            ) as T
          }
        }
      )
      val uiState by vm.uiState.collectAsState()
      uiState to vm::loadMore
    }
  )

@Composable
fun relatedEditorialsCardViewModel(packageName: String): RelatedEditorialsCardViewModel {
  val injectionsProvider = hiltViewModel<AGInjectionsProvider>()
  return viewModel(
    key = "relatedEditorials/$packageName",
    factory = object : ViewModelProvider.Factory {
      override fun <T : ViewModel> create(modelClass: Class<T>): T {
        @Suppress("UNCHECKED_CAST")
        return RelatedEditorialsCardViewModel(
          packageName = packageName,
          relatedArticlesMetaUseCase = injectionsProvider.relatedArticlesMetaUseCase,
        ) as T
      }
    }
  )
}

@Composable
fun rememberRelatedEditorials(packageName: String): List<ArticleMeta>? = runPreviewable(
  preview = { List((0..20).random()) { randomArticleMeta } },
  real = {
    val injectionsProvider = hiltViewModel<AGInjectionsProvider>()
    val vm: RelatedEditorialsCardViewModel = viewModel(
      key = "relatedEditorials/$packageName",
      factory = object : ViewModelProvider.Factory {
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
          @Suppress("UNCHECKED_CAST")
          return RelatedEditorialsCardViewModel(
            packageName = packageName,
            relatedArticlesMetaUseCase = injectionsProvider.relatedArticlesMetaUseCase,
          ) as T
        }
      }
    )
    val uiState by vm.uiState.collectAsState()
    uiState
  }
)

@Composable
fun editorialViewModel(source: String): EditorialViewModel {
  val injectionsProvider = hiltViewModel<AGInjectionsProvider>()
  return viewModel(
    key = source,
    factory = object : ViewModelProvider.Factory {
      override fun <T : ViewModel> create(modelClass: Class<T>): T {
        @Suppress("UNCHECKED_CAST")
        return EditorialViewModel(
          source = source,
          articleUseCase = injectionsProvider.articleUseCase,
        ) as T
      }
    }
  )
}
