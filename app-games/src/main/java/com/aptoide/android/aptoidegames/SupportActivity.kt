package com.aptoide.android.aptoidegames

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import cm.aptoide.pt.wallet.datastore.WalletCoreDataSource
import com.aptoide.android.aptoidegames.home.AppThemeViewModel
import com.aptoide.android.aptoidegames.play_and_earn.presentation.restricted.rememberPaERestrictedGateState
import com.aptoide.android.aptoidegames.play_and_earn.presentation.restricted.restrictedOrNull
import com.aptoide.android.aptoidegames.settings.rememberDeviceInfo
import com.aptoide.android.aptoidegames.support.SupportView
import com.aptoide.android.aptoidegames.theme.AptoideTheme
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.delay
import javax.inject.Inject

/**
 * The form to write to support (AND-984), the same for everyone. It finds out by itself who is
 * writing: the signed-in wallet address and whether Play & Earn has restricted the account
 * (AND-951) go into the e-mail the user chooses to send, so support can find the account.
 */
@AndroidEntryPoint
class SupportActivity : AppCompatActivity() {

  @Inject
  lateinit var walletCoreDataSource: WalletCoreDataSource

  @SuppressLint("UnusedMaterialScaffoldPaddingParameter")
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    setContent {
      val themeViewModel = hiltViewModel<AppThemeViewModel>()
      val isDarkTheme by themeViewModel.uiState.collectAsState()
      AptoideTheme(darkTheme = isDarkTheme ?: isSystemInDarkTheme()) {
        // null until the stored wallet has been read; a wallet that cannot be read is no one
        // signed in.
        val wallet by produceState<Result<String?>?>(null) {
          value = runCatching { walletCoreDataSource.getCurrentWalletAddress() }
        }
        val waitedEnough by produceState(false) {
          delay(RESTRICTION_WAIT_MILLIS)
          value = true
        }
        SupportView(
          title = stringResource(id = R.string.contact_support_title),
          placeholderText = stringResource(id = R.string.support_field_body),
          deviceInfo = rememberDeviceInfo(),
          walletAddress = wallet?.getOrNull(),
          restricted = rememberPaERestrictedGateState()
            .restrictedOrNull(waitedEnough)
            .takeIf { wallet != null },
          email = FEEDBACK_EMAIL,
          context = LocalContext.current,
          navigateBack = ::finish
        )
      }
    }
  }

  companion object {
    // How long Send waits for the backend to say whether the account is restricted.
    private const val RESTRICTION_WAIT_MILLIS = 5_000L

    fun open(context: Context) =
      context.startActivity(Intent(context, SupportActivity::class.java))
  }
}
