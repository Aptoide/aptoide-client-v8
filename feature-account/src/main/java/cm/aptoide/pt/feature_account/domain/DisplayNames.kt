package cm.aptoide.pt.feature_account.domain

import kotlinx.coroutines.flow.Flow

/**
 * The name reviews and comments are signed with. The auth service keeps no profile: each
 * write carries the name, or none for an anonymous one. So the name lives on the device.
 */
interface DisplayNames {

  val name: Flow<DisplayName>

  /** Keeps [name], or the choice of none when it is null or blank. */
  suspend fun choose(name: String?)

  /** Back to [DisplayName.NotAsked], for whoever uses the device next. */
  suspend fun forget()
}

sealed interface DisplayName {
  /** Nothing was chosen yet: the first write asks. */
  data object NotAsked : DisplayName

  /** No name was the choice: writes are anonymous, and nobody is asked again. */
  data object Anonymous : DisplayName

  data class Named(val name: String) : DisplayName

  companion object {
    /** The longest name the services take, in characters. */
    const val MAX_LENGTH = 64
  }
}

/** What goes in the `author_name` of a write: the name, or nothing. */
val DisplayName.authorName: String? get() = (this as? DisplayName.Named)?.name
