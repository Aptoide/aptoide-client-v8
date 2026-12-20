package com.aptoide.android.aptoidegames.play_and_earn.presentation.sign_in

import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import androidx.hilt.navigation.compose.hiltViewModel
import com.google.android.gms.auth.api.identity.Identity

@Composable
fun GoogleSignInEventHandler(
  onSuccess: () -> Unit
) {
  val context = LocalContext.current
  val localActivity = LocalActivity.current

  val signInVM = hiltViewModel<GoogleSignInViewModel>()

  val authorizationLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.StartIntentSenderForResult()
  ) { activityResult ->
    // AND-1009: every answer of the consent screen ends the wait, closed or not.
    signInVM.handleConsentResult(activityResult.resultCode) {
      Identity.getAuthorizationClient(context)
        .getAuthorizationResultFromIntent(activityResult.data)
    }
  }

  LaunchedEffect(Unit) {
    signInVM.uiState.collect {
      if (it is GoogleSignInUiState.Success) {
        onSuccess()
      }

      if (it is GoogleSignInUiState.HandleAuthorization && localActivity != null) {
        Identity.getAuthorizationClient(localActivity)
          .authorize(googleAuthorizationRequest())
          .addOnSuccessListener { authResult ->
            if (authResult.hasResolution()) {
              val intentSender = authResult.pendingIntent?.intentSender
              if (intentSender != null) {
                authorizationLauncher.launch(IntentSenderRequest.Builder(intentSender).build())
              } else {
                // AND-1009: nothing to show the user would leave the screen waiting for ever.
                signInVM.handleAuthError()
              }
            } else {
              signInVM.handleAuthorizationResult(authResult)
            }
          }.addOnCanceledListener {
            signInVM.handleAuthError()
          }
          .addOnFailureListener {
            signInVM.handleAuthError()
          }
      }
    }
  }
}
