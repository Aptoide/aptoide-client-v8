package com.aptoide.android.aptoidegames.play_and_earn.presentation.rewards

import com.aptoide.android.aptoidegames.R
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

// AND-1009: each way a bonus claim ends, but collected or refused with a code, has its text.
internal class SignInBonusNoticeMessageTest {

  @Test
  fun `Each notice has its sentence`() {
    assertEquals(
      R.string.play_and_earn_bonus_already_collected,
      signInBonusNoticeMessage(SignInBonusNotice.AlreadyCollected),
    )
    assertEquals(
      R.string.play_and_earn_bonus_not_available,
      signInBonusNoticeMessage(SignInBonusNotice.NotAvailable),
    )
    assertEquals(
      R.string.play_and_earn_bonus_failed,
      signInBonusNoticeMessage(
        SignInBonusNotice.Failed(PendingPaEReward(PaERewardType.ROBUX, "$0.50", 100), 0)
      ),
    )
  }
}
