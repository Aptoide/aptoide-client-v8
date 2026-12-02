package cm.aptoide.pt.play_and_earn.exchange.data

import cm.aptoide.pt.aptoide_network.play_and_earn.PaEIntegrityToken
import cm.aptoide.pt.play_and_earn.exchange.domain.ExchangeRate
import cm.aptoide.pt.play_and_earn.exchange.domain.RedeemType

interface ExchangeRepository {

  /**
   * @param requestId the redeem's own id: sending it again with the same email and type replays
   * the first answer instead of redeeming twice.
   * @param integrity the Play Integrity token for this redeem (AND-961), or null to send none.
   */
  suspend fun exchangeUnits(
    email: String,
    redeemType: RedeemType,
    requestId: String,
    integrity: PaEIntegrityToken?,
  ): Result<Unit>

  suspend fun getExchangeRate(): Result<ExchangeRate>
}
