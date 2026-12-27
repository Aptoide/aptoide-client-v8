package cm.aptoide.pt.campaigns.domain

import java.util.concurrent.TimeUnit

/**
 * What the Rewards tab of a game says of its install (AND-1005, plan section 3.3). It replaces
 * "Rewards paused" ([PaERewardsState.PAUSED]) when the revamp's switch is on.
 */
enum class PaEInstallStage {
  /** Nothing to say about the install: the missions show. */
  MISSIONS,

  /** State 3: the missions, with the "Install confirmed" card on top. */
  CONFIRMED,

  /** State 1: installed from Play & Earn, no proof it was opened since. */
  WAITING_ON_USER,

  /** State 2: opened, the game's tracking partner has not confirmed yet. */
  WAITING_ON_GAME,

  /** State 4: the limit passed with no confirmation. */
  NOT_CONFIRMED,

  /** On the phone with no install of ours on record: its rewards are for new installs. */
  ALREADY_INSTALLED,

  /** The backend refused the install. */
  NOT_ELIGIBLE,
}

/**
 * What the phone knows of an install, in epoch milliseconds.
 * @param knownInstall an install fact of this app exists for the game and the account.
 * @param installedAt when the game was installed ([resolveInstalledAt]); null when unreadable.
 * @param openedAt the last proof the game was opened from Play & Earn. Null means no proof, not
 * "never opened": a game opened from the phone's launcher leaves no trace.
 * @param confirmedSeen the "Install confirmed" card was already consumed.
 * @param firstOpenedAt the first proof of an open, from which the wait after it counts; null
 * when only the last one is known.
 */
data class PaEInstallEvidence(
  val knownInstall: Boolean,
  val installedAt: Long?,
  val openedAt: Long?,
  val confirmedSeen: Boolean,
  val firstOpenedAt: Long? = null,
)

/**
 * @param opened proof of an open since the install exists.
 * @param changesAt when the stage changes by time alone, for the screen's timer; null when only
 * an answer of the backend or an action of the user can change it.
 * @param installedAt the install time the stage was computed from, for the analytics.
 * @param openedAt the open that counts as proof, when [opened]: state 2 says when it started.
 */
data class PaEInstallStageResult(
  val stage: PaEInstallStage,
  val opened: Boolean,
  val changesAt: Long?,
  val installedAt: Long?,
  val openedAt: Long? = null,
)

/**
 * The stage of a game's install, as rules 1 to 11 of the plan, in that order.
 *
 * Only a game tracked by a partner (MMP) waits: an Aptoide-tracked one, or one whose tracking is
 * unknown, goes straight to its missions whatever the backend sends. The wait ends
 * [waitHours] after the install; a game first opened near or after that gets [graceMinutes] from
 * that first open (decision P2), and later opens add nothing (AND-1032). A confirmation always
 * wins, however late. With no readable install time the stage keeps waiting: it never claims a
 * limit it cannot measure.
 */
fun paeInstallStage(
  attribution: PaEAttribution?,
  tracking: PaETracking?,
  isInstalled: Boolean,
  evidence: PaEInstallEvidence,
  nowMillis: Long,
  waitHours: Int,
  graceMinutes: Int,
): PaEInstallStageResult {
  val installedAt = evidence.installedAt
  // An open before the install belongs to an earlier install of the game.
  val openedAt = evidence.openedAt?.takeIf { installedAt == null || it >= installedAt }
  val opened = openedAt != null
  val firstOpenedAt =
    evidence.firstOpenedAt?.takeIf { installedAt == null || it >= installedAt } ?: openedAt

  fun result(stage: PaEInstallStage, changesAt: Long? = null) =
    PaEInstallStageResult(stage, opened, changesAt, installedAt, openedAt)

  return when (attribution?.status) {
    PaEAttributionStatus.NOT_ELIGIBLE -> result(PaEInstallStage.NOT_ELIGIBLE)
    PaEAttributionStatus.ACTIVE -> {
      // Confirmed before this install: a reinstall of a game already confirmed goes straight to
      // its missions, with no "Install confirmed" card.
      val earlier = attribution.confirmedAt?.let { at -> installedAt != null && at < installedAt }
      if (evidence.knownInstall && !evidence.confirmedSeen && earlier != true) {
        result(PaEInstallStage.CONFIRMED)
      } else {
        result(PaEInstallStage.MISSIONS)
      }
    }

    PaEAttributionStatus.COMPLETED,
    PaEAttributionStatus.EXPIRED,
    null,
      -> result(PaEInstallStage.MISSIONS)

    PaEAttributionStatus.NOT_STARTED -> when {
      tracking != PaETracking.MMP -> result(PaEInstallStage.MISSIONS)
      !isInstalled -> result(PaEInstallStage.MISSIONS)
      !evidence.knownInstall -> result(PaEInstallStage.ALREADY_INSTALLED)
      else -> {
        val waiting =
          if (opened) PaEInstallStage.WAITING_ON_GAME else PaEInstallStage.WAITING_ON_USER
        val limit = installedAt?.let { installed ->
          val wait = installed + TimeUnit.HOURS.toMillis(waitHours.toLong())
          firstOpenedAt
            ?.let { maxOf(wait, it + TimeUnit.MINUTES.toMillis(graceMinutes.toLong())) }
            ?: wait
        }
        // A clock set back reads as before the limit, never past it.
        if (limit != null && nowMillis >= limit) result(PaEInstallStage.NOT_CONFIRMED)
        else result(waiting, changesAt = limit)
      }
    }
  }
}

/**
 * When the game was installed: the phone's own first install time when it is above zero and not
 * in the future, else when this app saw the install finish, else when it started it. The phone's
 * time moves forward on a reinstall from anywhere, which restarts the wait.
 */
fun resolveInstalledAt(
  firstInstallTime: Long?,
  finishedAt: Long?,
  startedAt: Long?,
  nowMillis: Long,
): Long? = firstInstallTime?.takeIf { it in 1..nowMillis } ?: finishedAt ?: startedAt

/**
 * The mission state 3 names: the first one the tab shows (checkpoints, then missions) that is
 * not completed. Null when every one is.
 */
fun firstOpenMission(checkpoints: List<PaEMission>, missions: List<PaEMission>): PaEMission? =
  (checkpoints + missions).firstOrNull { it.progress?.status != PaEMissionStatus.COMPLETED }
