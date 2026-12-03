package cm.aptoide.pt.play_and_earn.events.data

import cm.aptoide.pt.aptoide_network.play_and_earn.PaEIntegrityToken
import cm.aptoide.pt.play_and_earn.events.domain.EventType

interface EventsRepository {

  /**
   * @param integrity the Play Integrity token for this event (AND-961), or null to send none.
   * None is sent today: the sign-in bonus ([EventType.FIRST_SIGN_IN]) goes without one by product
   * decision (AND-969), to save the shared daily quota of tokens.
   */
  suspend fun submitEvent(eventType: EventType, integrity: PaEIntegrityToken?): Result<Unit>
}
