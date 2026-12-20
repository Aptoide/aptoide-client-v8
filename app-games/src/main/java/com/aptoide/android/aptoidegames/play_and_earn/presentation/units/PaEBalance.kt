package com.aptoide.android.aptoidegames.play_and_earn.presentation.units

/** The signed-in user's units balance, as the hub and the top bar chip read it (AND-1011). */
sealed interface PaEBalance {
  /** Nobody signed in. */
  data object Guest : PaEBalance

  data object Loading : PaEBalance

  /** The balance could not be read; it can be asked again. */
  data object Failed : PaEBalance

  data class Loaded(val units: Long) : PaEBalance
}
