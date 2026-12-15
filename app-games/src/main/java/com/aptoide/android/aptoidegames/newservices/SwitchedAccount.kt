package com.aptoide.android.aptoidegames.newservices

import cm.aptoide.pt.feature_account.domain.Account
import cm.aptoide.pt.feature_account.domain.AccountFailure
import cm.aptoide.pt.feature_account.domain.AccountState
import cm.aptoide.pt.feature_account.domain.CodeChallenge
import cm.aptoide.pt.feature_account.domain.DeletionChallenge
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow

/**
 * The account while the remote config has it on. Off, nobody is signed in and no step
 * reaches the service: each fails as [AccountFailure.Unavailable]. A device that signed in
 * before keeps its session, unread, for the day the key goes back on, so signing out does
 * nothing then. It is one answer with [SwitchedBearerSource], which gives no token either.
 *
 * @param account the account of this device, asked for only once it is known to be on:
 *   reaching it opens the store of the session.
 */
internal class SwitchedAccount(
  private val surfaces: SurfaceBackend,
  private val account: () -> Account,
) : Account {

  override val state: Flow<AccountState> = flow {
    if (isOn()) emitAll(account().state) else emit(AccountState.SignedOut)
  }

  override suspend fun requestCode(email: String): CodeChallenge = on().requestCode(email)

  override suspend fun signIn(challenge: CodeChallenge, code: String) =
    on().signIn(challenge, code)

  override suspend fun signOut() {
    if (isOn()) account().signOut()
  }

  override suspend fun requestDeletion(): DeletionChallenge = on().requestDeletion()

  override suspend fun confirmDeletion(challenge: DeletionChallenge, code: String) =
    on().confirmDeletion(challenge, code)

  private suspend fun isOn(): Boolean = surfaces.readsV1(Surface.ACCOUNT)

  private suspend fun on(): Account = if (isOn()) account() else throw AccountFailure.Unavailable()
}
