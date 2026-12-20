package com.aptoide.android.aptoidegames.play_and_earn.presentation.sign_in

import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialUnknownException
import androidx.credentials.exceptions.NoCredentialException
import com.aptoide.android.aptoidegames.play_and_earn.presentation.analytics.PaESignInReason
import com.aptoide.android.aptoidegames.play_and_earn.presentation.analytics.PaESignInResult
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import java.io.IOException

// AND-1003: how each way a Google sign-in can end is told to the analytics.
internal class PaESignInOutcomeTest {

  @Test
  fun `Closing the account picker is a cancel, not a failure`() {
    assertEquals(
      PaESignInOutcome(PaESignInResult.CANCELLED, PaESignInReason.PICKER),
      credentialFailure(GetCredentialCancellationException("closed")),
    )
  }

  @Test
  fun `A phone with no Google account fails for that reason`() {
    assertEquals(
      PaESignInOutcome(PaESignInResult.FAILED, PaESignInReason.NO_ACCOUNT),
      credentialFailure(NoCredentialException("none")),
    )
  }

  @Test
  fun `Any other credential error fails on the credential`() {
    assertEquals(
      PaESignInOutcome(PaESignInResult.FAILED, PaESignInReason.CREDENTIAL),
      credentialFailure(GetCredentialUnknownException("?")),
    )
    assertEquals(
      PaESignInOutcome(PaESignInResult.FAILED, PaESignInReason.CREDENTIAL),
      credentialFailure(IllegalStateException("?")),
    )
  }

  @Test
  fun `A backend authorization that fails tells the network from the backend`() {
    assertEquals(
      PaESignInOutcome(PaESignInResult.FAILED, PaESignInReason.NETWORK),
      backendFailure(IOException("offline")),
    )
    assertEquals(
      PaESignInOutcome(PaESignInResult.FAILED, PaESignInReason.BACKEND),
      backendFailure(IllegalStateException("HTTP 500")),
    )
    assertEquals(
      PaESignInOutcome(PaESignInResult.FAILED, PaESignInReason.BACKEND),
      backendFailure(null),
    )
  }
}
