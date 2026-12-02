package cm.aptoide.pt.play_and_earn.exchange.domain

import cm.aptoide.pt.aptoide_network.play_and_earn.PaEIntegrityToken
import cm.aptoide.pt.play_and_earn.exchange.data.ExchangeRepository
import javax.inject.Inject

class ExchangeUnitsUseCase @Inject constructor(
  private val exchangeRepository: ExchangeRepository
) {

  suspend operator fun invoke(
    email: String,
    redeemType: RedeemType,
    requestId: String,
    integrity: PaEIntegrityToken?,
  ): Result<Unit> {
    return exchangeRepository.exchangeUnits(email, redeemType, requestId, integrity)
  }
}
