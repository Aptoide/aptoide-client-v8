package com.aptoide.android.aptoidegames.appview

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import cm.aptoide.pt.extensions.runPreviewable
import cm.aptoide.pt.feature_account.domain.DisplayNames
import cm.aptoide.pt.feature_apps.data.OwnReviewsRepository
import cm.aptoide.pt.feature_apps.data.ReviewsRepository
import cm.aptoide.pt.feature_apps.presentation.ReviewsUiState
import cm.aptoide.pt.feature_apps.presentation.ReviewsViewModel
import com.aptoide.android.aptoidegames.account.AccountGate
import com.aptoide.android.aptoidegames.analytics.GenericAnalytics
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.emptyFlow
import java.util.Optional
import javax.inject.Inject
import kotlin.jvm.optionals.getOrNull

@HiltViewModel
internal class ReviewsInjectionsProvider @Inject constructor(
  reviewsRepository: Optional<ReviewsRepository>,
  ownReviews: Optional<OwnReviewsRepository>,
  private val gate: AccountGate,
  val analytics: GenericAnalytics,
) : ViewModel() {
  /** Null in a build that binds no reviews, as the Play build. */
  val reviewsRepository: ReviewsRepository? = reviewsRepository.getOrNull()

  /** Null in a build that binds no account to sign a review with. */
  val ownReviews: OwnReviewsRepository? = ownReviews.getOrNull()

  /** Where the name reviews are signed with is kept. Null where there is no account. */
  suspend fun names(): DisplayNames? = gate.names()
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
        factory = factoryOf {
          ReviewsViewModel(
            packageName = packageName,
            repository = injectionsProvider.reviewsRepository,
            // The list is read again when the reader writes or deletes their review
            changes = injectionsProvider.ownReviews?.changes ?: emptyFlow(),
          )
        }
      )
      val uiState by vm.uiState.collectAsState()
      uiState to vm::loadMore
    }
  )

/**
 * What the reader may do about a review of [packageName], and the way to delete the one
 * they wrote. Nothing, where this build or its config has no review writing.
 */
@Composable
internal fun rememberOwnReview(packageName: String): Pair<OwnReviewUiState, () -> Unit> =
  runPreviewable(
    preview = { OwnReviewUiState() to {} },
    real = {
      val injectionsProvider = hiltViewModel<ReviewsInjectionsProvider>()
      val vm: OwnReviewViewModel = viewModel(
        key = "ownReview/$packageName",
        factory = factoryOf {
          OwnReviewViewModel(
            packageName = packageName,
            ownReviews = injectionsProvider.ownReviews,
          )
        }
      )
      val uiState by vm.uiState.collectAsState()
      uiState to vm::delete
    }
  )

/** The form a review of [packageName] is written in. */
@Composable
internal fun rememberReviewForm(packageName: String): ReviewFormViewModel {
  val injectionsProvider = hiltViewModel<ReviewsInjectionsProvider>()
  return viewModel(
    key = "reviewForm/$packageName",
    factory = factoryOf {
      ReviewFormViewModel(
        packageName = packageName,
        ownReviews = injectionsProvider.ownReviews,
        names = injectionsProvider::names,
        analytics = injectionsProvider.analytics,
      )
    }
  )
}

private fun factoryOf(create: () -> ViewModel) = object : ViewModelProvider.Factory {
  override fun <T : ViewModel> create(modelClass: Class<T>): T {
    @Suppress("UNCHECKED_CAST")
    return create() as T
  }
}
