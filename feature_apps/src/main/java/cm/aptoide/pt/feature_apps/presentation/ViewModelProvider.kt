package cm.aptoide.pt.feature_apps.presentation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import cm.aptoide.pt.extensions.runPreviewable
import cm.aptoide.pt.feature_apps.data.randomApp
import cm.aptoide.pt.feature_apps.data.walletApp
import cm.aptoide.pt.feature_apps.domain.AppMetaUseCase
import cm.aptoide.pt.feature_apps.domain.AppVersionsUseCase
import cm.aptoide.pt.feature_apps.domain.AppsBySortUseCase
import cm.aptoide.pt.feature_apps.domain.AppsByTagUseCase
import cm.aptoide.pt.feature_apps.domain.CategoryAppsUseCase
import cm.aptoide.pt.feature_apps.domain.ESkillsAppsUseCase
import cm.aptoide.pt.feature_apps.domain.SimilarAppsUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlin.reflect.KFunction0

@HiltViewModel
class InjectionsProvider @Inject constructor(
  val appMetaUseCase: AppMetaUseCase,
  val appVersionsUseCase: AppVersionsUseCase,
  val appsByTagUseCase: AppsByTagUseCase,
  val eSkillsAppsUseCase: ESkillsAppsUseCase,
  val categoryAppsUseCase: CategoryAppsUseCase,
  val appsBySortUseCase: AppsBySortUseCase,
  val similarAppsUseCase: SimilarAppsUseCase,
) : ViewModel()

@Composable
fun rememberApp(source: String): Pair<AppUiState, () -> Unit> = runPreviewable(
  preview = { AppUiStateProvider().values.toSet().random() to {} },
  real = {
    val injectionsProvider = hiltViewModel<InjectionsProvider>()
    val vm: AppViewModel = viewModel(
      viewModelStoreOwner = LocalContext.current as ViewModelStoreOwner,
      key = "appView/$source",
      factory = object : ViewModelProvider.Factory {
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
          @Suppress("UNCHECKED_CAST")
          return AppViewModel(
            appMetaUseCase = injectionsProvider.appMetaUseCase,
            source = source,
          ) as T
        }
      }
    )

    val uiState by vm.uiState.collectAsState()
    uiState to vm::reload
  }
)

@Composable
fun appVersions(packageName: String): Pair<AppsListUiState, KFunction0<Unit>> {
  val injectionsProvider = hiltViewModel<InjectionsProvider>()
  val vm: AppsListViewModel = viewModel(
    viewModelStoreOwner = LocalContext.current as ViewModelStoreOwner,
    key = "appVersions/$packageName",
    factory = object : ViewModelProvider.Factory {
      override fun <T : ViewModel> create(modelClass: Class<T>): T {
        @Suppress("UNCHECKED_CAST")
        return AppsListViewModel(
          source = packageName,
          appsListUseCase = injectionsProvider.appVersionsUseCase,
        ) as T
      }
    }
  )
  val uiState by vm.uiState.collectAsState()

  return uiState to vm::reload
}

@Composable
fun rememberSimilarApps(packageName: String): Pair<AppsListUiState, () -> Unit> = runPreviewable(
  preview = {
    AppsListUiState.Idle(List((0..10).random()) { randomApp }) to {}
  }, real = {
    val injectionsProvider = hiltViewModel<InjectionsProvider>()
    val vm: AppsListViewModel = viewModel(
      key = "similarApps/$packageName",
      factory = object : ViewModelProvider.Factory {
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
          @Suppress("UNCHECKED_CAST")
          return AppsListViewModel(
            source = packageName,
            appsListUseCase = injectionsProvider.similarAppsUseCase,
          ) as T
        }
      }
    )
    val uiState by vm.uiState.collectAsState()
    uiState to vm::reload
  }
)

@Composable
fun rememberAppsByTag(
  tag: String,
  salt: String? = null,
): Pair<AppsListUiState, () -> Unit> = runPreviewable(
  preview = {
    AppsListUiState.Idle(List((0..50).random()) { randomApp }) to {}
  }, real = {
    val injectionsProvider = hiltViewModel<InjectionsProvider>()
    val vm: AppsListViewModel = viewModel(
      key = "tagApps/$tag/$salt",
      factory = object : ViewModelProvider.Factory {
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
          @Suppress("UNCHECKED_CAST")
          return AppsListViewModel(
            source = tag,
            appsListUseCase = injectionsProvider.appsByTagUseCase,
          ) as T
        }
      }
    )
    val uiState by vm.uiState.collectAsState()
    uiState to vm::reload
  }
)

@Suppress("unused")
@Composable
fun eSkillsApps(
  tag: String,
  salt: String? = null,
): Pair<AppsListUiState, KFunction0<Unit>> {
  val injectionsProvider = hiltViewModel<InjectionsProvider>()
  val vm: AppsListViewModel = viewModel(
    key = "eSkillsApps/$tag/$salt",
    factory = object : ViewModelProvider.Factory {
      override fun <T : ViewModel> create(modelClass: Class<T>): T {
        @Suppress("UNCHECKED_CAST")
        return AppsListViewModel(
          source = tag,
          appsListUseCase = injectionsProvider.eSkillsAppsUseCase,
        ) as T
      }
    }
  )
  val uiState by vm.uiState.collectAsState()

  return uiState to vm::reload
}

/**
 * The apps of a category for a screen that shows them once. Over a backend that pages a
 * category this is its first page only: a screen that reads on uses [pagedCategoryApps].
 */
@Composable
fun categoryApps(
  categoryName: String,
  salt: String? = null,
): Pair<AppsListUiState, KFunction0<Unit>> {
  val vm = categoryAppsViewModel(categoryName, salt)
  val uiState by vm.uiState.collectAsState()

  return uiState to vm::reload
}

/**
 * The apps of a category for a screen that reads on as it is scrolled: [categoryApps], with
 * the way to ask for the apps after the ones shown.
 */
@Composable
fun pagedCategoryApps(
  categoryName: String,
  salt: String? = null,
): PagedAppsList {
  val vm = categoryAppsViewModel(categoryName, salt)
  val uiState by vm.uiState.collectAsState()

  return PagedAppsList(uiState = uiState, reload = vm::reload, loadMore = vm::loadMore)
}

/** A list of apps on its screen: what it shows, and how to read it again and to read on. */
class PagedAppsList(
  val uiState: AppsListUiState,
  val reload: () -> Unit,
  val loadMore: () -> Unit,
)

@Composable
private fun categoryAppsViewModel(
  categoryName: String,
  salt: String?,
): AppsListViewModel {
  val injectionsProvider = hiltViewModel<InjectionsProvider>()
  return viewModel(
    key = "categoryApps/$categoryName/$salt",
    factory = object : ViewModelProvider.Factory {
      override fun <T : ViewModel> create(modelClass: Class<T>): T {
        @Suppress("UNCHECKED_CAST")
        return AppsListViewModel(
          source = categoryName,
          appsListUseCase = injectionsProvider.categoryAppsUseCase,
        ) as T
      }
    }
  )
}

@Composable
fun appsBySortType(
  sort: String,
): Pair<AppsListUiState, KFunction0<Unit>> {
  val injectionsProvider = hiltViewModel<InjectionsProvider>()
  val vm: AppsListViewModel = viewModel(
    key = "appsBySortType/$sort",
    factory = object : ViewModelProvider.Factory {
      override fun <T : ViewModel> create(modelClass: Class<T>): T {
        @Suppress("UNCHECKED_CAST")
        return AppsListViewModel(
          source = sort,
          appsListUseCase = injectionsProvider.appsBySortUseCase,
        ) as T
      }
    }
  )
  val uiState by vm.uiState.collectAsState()

  return uiState to vm::reload
}

@Composable
fun rememberWalletApp() = rememberApp(source = walletApp.asSource())
