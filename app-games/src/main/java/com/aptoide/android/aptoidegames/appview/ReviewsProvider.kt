package com.aptoide.android.aptoidegames.appview

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import cm.aptoide.pt.extensions.runPreviewable
import cm.aptoide.pt.feature_apps.data.ReviewsRepository
import cm.aptoide.pt.feature_apps.presentation.ReviewsUiState
import cm.aptoide.pt.feature_apps.presentation.ReviewsViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import java.util.Optional
import javax.inject.Inject
import kotlin.jvm.optionals.getOrNull

@HiltViewModel
internal class ReviewsInjectionsProvider @Inject constructor(
  reviewsRepository: Optional<ReviewsRepository>,
) : ViewModel() {
  /** Null in a build that binds no reviews, as the Play build. */
  val reviewsRepository: ReviewsRepository? = reviewsRepository.getOrNull()
}

/**
 * What was written about [packageName], and the way to read on: null where this build has
 * no reviews or its config has them off, and until that is known. The screen then draws the
 * app as it did before there were any.
 */
@Composable
internal fun rememberReviews(packageName: String): Pair<ReviewsUiState?, () -> Unit> =
  runPreviewable(
    preview = { null to {} },
    real = {
      val injectionsProvider = hiltViewModel<ReviewsInjectionsProvider>()
      val vm: ReviewsViewModel = viewModel(
        key = "reviews/$packageName",
        factory = object : ViewModelProvider.Factory {
          override fun <T : ViewModel> create(modelClass: Class<T>): T {
            @Suppress("UNCHECKED_CAST")
            return ReviewsViewModel(
              packageName = packageName,
              repository = injectionsProvider.reviewsRepository,
            ) as T
          }
        }
      )
      val uiState by vm.uiState.collectAsState()
      uiState to vm::loadMore
    }
  )
