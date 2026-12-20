package com.aptoide.android.aptoidegames.account

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import cm.aptoide.pt.extensions.PreviewDark
import cm.aptoide.pt.extensions.ScreenData
import com.aptoide.android.aptoidegames.R
import com.aptoide.android.aptoidegames.analytics.presentation.withAnalytics
import com.aptoide.android.aptoidegames.design_system.CodeTextField
import com.aptoide.android.aptoidegames.design_system.PrimaryButton
import com.aptoide.android.aptoidegames.design_system.asHeading
import com.aptoide.android.aptoidegames.play_and_earn.rememberShouldShowPlayAndEarn
import com.aptoide.android.aptoidegames.theme.AGTypography
import com.aptoide.android.aptoidegames.theme.AptoideTheme
import com.aptoide.android.aptoidegames.theme.Palette
import com.aptoide.android.aptoidegames.toolbar.AppGamesTopBar

const val accountDeletionRoute = "accountDeletion"

fun accountDeletionScreen(showSnack: (String) -> Unit) = ScreenData.withAnalytics(
  route = accountDeletionRoute,
  screenAnalyticsName = "AccountDeletion",
) { _, _, navigateBack ->
  val viewModel = hiltViewModel<AccountDeletionViewModel>()
  val uiState by viewModel.uiState.collectAsState()
  val deleted = stringResource(R.string.account_delete_done_message)
  val signedOut = stringResource(R.string.account_failure_signed_out_body)

  LaunchedEffect(uiState) {
    when (uiState) {
      AccountDeletionUiState.Done -> {
        showSnack(deleted)
        navigateBack()
      }

      AccountDeletionUiState.SignedOut -> {
        showSnack(signedOut)
        navigateBack()
      }

      AccountDeletionUiState.Closed -> navigateBack()
      is AccountDeletionUiState.Explain, is AccountDeletionUiState.Code -> Unit
    }
  }

  Column(modifier = Modifier.fillMaxSize()) {
    AppGamesTopBar(
      navigateBack = navigateBack,
      title = stringResource(R.string.account_delete_title),
    )
    AccountDeletionContent(
      uiState = uiState,
      mentionsWallet = rememberShouldShowPlayAndEarn(),
      onRequestCode = viewModel::requestCode,
      onConfirm = viewModel::confirm,
    )
  }
}

@Composable
internal fun AccountDeletionContent(
  uiState: AccountDeletionUiState,
  mentionsWallet: Boolean,
  onRequestCode: () -> Unit,
  onConfirm: (code: String) -> Unit,
) {
  Column(
    modifier = Modifier
      .fillMaxSize()
      .verticalScroll(rememberScrollState())
      .padding(horizontal = 24.dp, vertical = 32.dp),
    verticalArrangement = Arrangement.spacedBy(16.dp),
  ) {
    when (uiState) {
      is AccountDeletionUiState.Explain -> {
        Text(
          modifier = Modifier.asHeading(),
          text = stringResource(R.string.account_delete_explain_title),
          style = AGTypography.Title,
          color = Palette.White,
        )
        Text(
          text = stringResource(R.string.account_delete_explain_body),
          style = AGTypography.SubHeadingS,
          color = Palette.White,
        )
        if (mentionsWallet) {
          Text(
            text = stringResource(R.string.account_delete_explain_wallet_body),
            style = AGTypography.SubHeadingS,
            color = Palette.White,
          )
        }
        uiState.failure?.let { AccountFailureText(text = stringResource(it.text)) }
        if (uiState.busy) {
          AccountBusy()
        } else {
          PrimaryButton(
            onClick = onRequestCode,
            modifier = Modifier.fillMaxWidth(),
            title = stringResource(R.string.account_delete_send_code_button),
          )
        }
      }

      is AccountDeletionUiState.Code -> {
        var code by rememberSaveable { mutableStateOf("") }
        // A failure is about the code that was sent: typed over, it says nothing of the new one
        var asked by rememberSaveable { mutableStateOf("") }
        val failure = uiState.failure.takeIf { code == asked }
        Text(
          modifier = Modifier.asHeading(),
          text = stringResource(R.string.account_sign_in_code_title),
          style = AGTypography.Title,
          color = Palette.White,
        )
        Text(
          text = stringResource(R.string.account_delete_code_body),
          style = AGTypography.SubHeadingS,
          color = Palette.White,
        )
        CodeTextField(
          value = code,
          label = stringResource(R.string.account_sign_in_code_label),
          isError = failure == AccountDeletionFailure.WRONG_OR_EXPIRED_CODE,
          onValueChange = { code = it },
          enabled = !uiState.busy,
        )
        failure?.let { AccountFailureText(text = stringResource(it.text)) }
        if (uiState.busy) {
          AccountBusy()
        } else {
          PrimaryButton(
            onClick = {
              asked = code
              onConfirm(code)
            },
            modifier = Modifier.fillMaxWidth(),
            enabled = code.length == CODE_LENGTH,
            title = stringResource(R.string.account_delete_confirm_button),
          )
        }
      }

      AccountDeletionUiState.Done,
      AccountDeletionUiState.SignedOut,
      AccountDeletionUiState.Closed -> AccountBusy()
    }
  }
}

internal val AccountDeletionFailure.text: Int
  get() = when (this) {
    AccountDeletionFailure.TOO_MANY_REQUESTS -> R.string.account_failure_too_many_requests_body
    AccountDeletionFailure.DELIVERY_FAILED -> R.string.account_failure_delivery_failed_body
    AccountDeletionFailure.WRONG_OR_EXPIRED_CODE -> R.string.account_failure_wrong_code_body
    AccountDeletionFailure.NO_CONNECTION -> R.string.account_failure_no_connection_body
    AccountDeletionFailure.UNEXPECTED -> R.string.account_failure_unexpected_body
  }

@PreviewDark
@Composable
private fun AccountDeletionExplainPreview() {
  AptoideTheme {
    AccountDeletionContent(
      uiState = AccountDeletionUiState.Explain(),
      mentionsWallet = true,
      onRequestCode = {},
      onConfirm = {},
    )
  }
}

@PreviewDark
@Composable
private fun AccountDeletionCodePreview() {
  AptoideTheme {
    AccountDeletionContent(
      uiState = AccountDeletionUiState.Code(
        failure = AccountDeletionFailure.WRONG_OR_EXPIRED_CODE
      ),
      mentionsWallet = false,
      onRequestCode = {},
      onConfirm = {},
    )
  }
}
