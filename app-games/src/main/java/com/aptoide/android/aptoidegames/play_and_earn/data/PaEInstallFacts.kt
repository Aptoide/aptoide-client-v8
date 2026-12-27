package com.aptoide.android.aptoidegames.play_and_earn.data

import androidx.annotation.Keep
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.aptoide.android.aptoidegames.play_and_earn.di.PaEPreferencesDataStore
import com.aptoide.android.aptoidegames.play_and_earn.domain.mmp.PaEMmpClickOutcome
import com.google.gson.Gson
import com.google.gson.annotations.SerializedName
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.flow.first
import javax.inject.Inject
import javax.inject.Singleton

/**
 * What this app knows of a Play & Earn install it started (AND-1000). The analytics read it, and
 * since AND-1005 so does the Rewards tab of the game: whether it was installed from Play & Earn,
 * when, whether it was opened from Play & Earn since, and whether the "Install confirmed" card was
 * already shown decide which install stage the tab shows. Nothing here is sent to the backend.
 * @param owner the wallet address of the account that started it.
 * @param mmpClick what became of the developer's MMP click; null when none was tried, which
 * is every install started outside a Play & Earn install view.
 * @param startedAt when the install started, in the phone's milliseconds.
 * @param finishedAt when the game was first seen on the phone; null until then.
 * @param confirmed whether the app has seen the MMP confirm this install.
 * @param seenPaused whether the Rewards tab ever showed this install as paused.
 * @param openedAt the last time the game was opened from Play & Earn (our Play or Open button,
 * or a play session started for it); null when no such open was seen.
 * @param confirmedSeen whether the "Install confirmed" card was consumed. Null only in a fact
 * stored by 1.23.4: read through [isConfirmedSeen].
 * @param lastStage the install stage the Rewards tab last computed, to tell each change once.
 * @param firstOpenedAt the first of the opens [openedAt] tells the last of (AND-1032). Null when
 * none was seen, and in a fact stored by 1.23.5 until the game is opened again.
 *
 * The AND-1005 and AND-1032 fields are optional so that facts stored before them still decode.
 */
@Keep
data class PaEInstallFact(
  @SerializedName("package") val packageName: String,
  @SerializedName("owner") val owner: String,
  @SerializedName("entry") val entry: Entry,
  @SerializedName("mmp_click") val mmpClick: PaEMmpClickOutcome?,
  @SerializedName("started_at") val startedAt: Long,
  @SerializedName("finished_at") val finishedAt: Long?,
  @SerializedName("confirmed") val confirmed: Boolean,
  @SerializedName("seen_paused") val seenPaused: Boolean = false,
  @SerializedName("opened_at") val openedAt: Long? = null,
  @SerializedName("confirmed_seen") val confirmedSeen: Boolean? = false,
  @SerializedName("last_stage") val lastStage: String? = null,
  @SerializedName("first_opened_at") val firstOpenedAt: Long? = null,
) {

  /**
   * The "Install confirmed" card was consumed. A fact from 1.23.4 has no such field: a game
   * confirmed before the update shows no card, one not confirmed yet will.
   */
  val isConfirmedSeen: Boolean get() = confirmedSeen ?: confirmed

  /** Where the install started. */
  @Keep
  enum class Entry {
    /** A Play & Earn install view: the one place the MMP click goes from. */
    PAE_VIEW,

    /** Any other screen: search, the plain game page, a home bundle. */
    OTHER,
  }
}

/** An install stage changed: [from] is the stage kept before, null for the first one. */
data class PaEStageChange(val from: String?)

/** A started install, and whether this start is the first the app heard of it. */
data class PaEInstallStart(val fact: PaEInstallFact, val isNew: Boolean)

/**
 * The Play & Earn installs this app started (AND-1000), one per game and account, kept in the
 * Play & Earn preferences: the Rewards tab asks, days later, where a paused install came from
 * and whether its MMP click went.
 *
 * A start of a game whose install already finished is a new install (the game was removed and
 * installed again). At most [MAX_FACTS] are kept, the oldest going first. What cannot be read
 * back is dropped.
 */
@Singleton
class PaEInstallFacts internal constructor(
  private val dataStore: DataStore<Preferences>,
  private val nowMillis: () -> Long,
) {

  @Inject
  constructor(
    @PaEPreferencesDataStore dataStore: DataStore<Preferences>,
  ) : this(
    dataStore = dataStore,
    nowMillis = { System.currentTimeMillis() },
  )

  private val gson = Gson()

  /**
   * [owner]'s install of [packageName] started. The install view and the install manager both
   * tell the same start, in no fixed order: it is one install, and it started from a Play &
   * Earn view when either says so.
   */
  suspend fun started(
    packageName: String,
    owner: String,
    fromPaEView: Boolean,
  ): PaEInstallStart {
    var start: PaEInstallStart? = null
    dataStore.edit { preferences ->
      val facts = preferences.read()
      val known = facts.find(packageName, owner)?.takeIf { it.finishedAt == null }
      val fact = when {
        known == null -> PaEInstallFact(
          packageName = packageName,
          owner = owner,
          entry = if (fromPaEView) PaEInstallFact.Entry.PAE_VIEW else PaEInstallFact.Entry.OTHER,
          mmpClick = null,
          startedAt = nowMillis(),
          finishedAt = null,
          confirmed = false,
        )

        fromPaEView -> known.copy(entry = PaEInstallFact.Entry.PAE_VIEW)
        else -> known
      }
      preferences.write(facts.without(packageName, owner) + fact)
      start = PaEInstallStart(fact = fact, isNew = known == null)
    }
    return start!!
  }

  /** Saves what became of the MMP click; nothing when that install is not known. */
  suspend fun setMmpClick(packageName: String, owner: String, outcome: PaEMmpClickOutcome) {
    update(packageName, owner) { it.copy(mmpClick = outcome) }
  }

  /** @return the install, the first time it is told finished; null after that, or unknown. */
  suspend fun finished(packageName: String, owner: String): PaEInstallFact? =
    update(packageName, owner) { fact ->
      fact.takeIf { it.finishedAt == null }?.copy(finishedAt = nowMillis())
    }

  /** @return the install, the first time it is told confirmed; null after that, or unknown. */
  suspend fun confirmed(packageName: String, owner: String): PaEInstallFact? =
    update(packageName, owner) { fact -> fact.takeIf { !it.confirmed }?.copy(confirmed = true) }

  /** The Rewards tab showed the install as paused; nothing when that install is not known. */
  suspend fun seenPaused(packageName: String, owner: String) {
    update(packageName, owner) { fact -> fact.takeIf { !it.seenPaused }?.copy(seenPaused = true) }
  }

  /**
   * The game was opened from Play & Earn now: our Play or Open button launched it, or a play
   * session started for it. The first and the latest open are kept; one stored by 1.23.5, which
   * kept no first open, counts as the first. Nothing when that install is not known.
   */
  suspend fun markOpened(packageName: String, owner: String) {
    val now = nowMillis()
    update(packageName, owner) { fact ->
      fact.takeIf { (it.openedAt ?: Long.MIN_VALUE) < now }
        ?.copy(firstOpenedAt = fact.firstOpenedAt ?: fact.openedAt ?: now, openedAt = now)
    }
  }

  /** The "Install confirmed" card was consumed; nothing when that install is not known. */
  suspend fun markConfirmedSeen(packageName: String, owner: String) {
    update(packageName, owner) { fact ->
      fact.takeIf { !it.isConfirmedSeen }?.copy(confirmedSeen = true)
    }
  }

  /**
   * Keeps the install stage the Rewards tab computed.
   * @return the change, the first time [stage] differs from the one kept; null when it is the
   * same, or the install is not known.
   */
  suspend fun markStage(packageName: String, owner: String, stage: String): PaEStageChange? {
    var change: PaEStageChange? = null
    update(packageName, owner) { fact ->
      fact.takeIf { it.lastStage != stage }
        ?.also { change = PaEStageChange(from = it.lastStage) }
        ?.copy(lastStage = stage)
    }
    return change
  }

  /** [owner]'s installs that were never told finished. */
  suspend fun open(owner: String): List<PaEInstallFact> =
    dataStore.data.first().read().filter { it.owner == owner && it.finishedAt == null }

  /** [owner]'s install of [packageName], read without writing anything. */
  suspend fun get(packageName: String, owner: String): PaEInstallFact? =
    dataStore.data.first().read().find(packageName, owner)

  /** @return what [change] made of the install; null when unknown, or when it changed nothing. */
  private suspend fun update(
    packageName: String,
    owner: String,
    change: (PaEInstallFact) -> PaEInstallFact?,
  ): PaEInstallFact? {
    var changed: PaEInstallFact? = null
    dataStore.edit { preferences ->
      val facts = preferences.read()
      changed = facts.find(packageName, owner)?.let(change) ?: return@edit
      preferences.write(facts.map { if (it.isOf(packageName, owner)) changed!! else it })
    }
    return changed
  }

  private fun PaEInstallFact.isOf(packageName: String, owner: String) =
    this.packageName == packageName && this.owner == owner

  private fun List<PaEInstallFact>.find(packageName: String, owner: String) =
    firstOrNull { it.isOf(packageName, owner) }

  private fun List<PaEInstallFact>.without(packageName: String, owner: String) =
    filterNot { it.isOf(packageName, owner) }

  private fun Preferences.read(): List<PaEInstallFact> = this[FACTS]
    ?.let { runCatching { gson.fromJson<List<PaEInstallFact?>>(it, listType) }.getOrNull() }
    .orEmpty()
    // Gson leaves a field missing from what was stored, or an unknown entry, null, whatever
    // its Kotlin type says.
    .filterNotNull()
    .filter { fact ->
      listOf<Any?>(fact.packageName, fact.owner, fact.entry).none { it == null }
    }

  private fun MutablePreferences.write(facts: List<PaEInstallFact>) {
    this[FACTS] = gson.toJson(facts.takeLast(MAX_FACTS))
  }

  companion object {
    /** Far more games than Play & Earn offers an account: a bound, not a rule. */
    const val MAX_FACTS = 100

    private val FACTS = stringPreferencesKey("pae_install_facts")

    private val listType = object : TypeToken<List<PaEInstallFact?>>() {}.type
  }
}
