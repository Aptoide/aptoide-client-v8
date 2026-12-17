package com.aptoide.android.aptoidegames.play_and_earn.domain.mmp

import cm.aptoide.pt.wallet.datastore.WalletCoreDataSource
import com.aptoide.android.aptoidegames.BuildConfig
import com.aptoide.android.aptoidegames.network.repository.AdvertisingIdsRepository
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Fires the developer's MMP click when a Play & Earn game install starts (AND-877), so the MMP can
 * credit the install to Aptoide and send the postbacks back with the user's wallet. The click id
 * is the install's own (AND-954), the one the backend's install click carries too. What became
 * of the click is the answer (AND-1000).
 */
@Singleton
class PaEMmpClickSender internal constructor(
  private val urlSource: PaEMmpClickUrlSource,
  private val clickClient: PaEMmpClickClient,
  private val walletAddress: suspend () -> String?,
  private val advertisingId: () -> String?,
) {

  @Inject
  constructor(
    urlSource: PaEMmpClickUrlSource,
    clickClient: PaEMmpClickClient,
    walletCoreDataSource: WalletCoreDataSource,
    advertisingIdsRepository: AdvertisingIdsRepository,
  ) : this(
    urlSource = urlSource,
    clickClient = clickClient,
    walletAddress = walletCoreDataSource::getCurrentWalletAddress,
    advertisingId = { advertisingIdsRepository.advertisingId },
  )

  /** Sends the click of [packageName]'s campaign, when it has a link, carrying [clickId]. */
  suspend fun sendNow(packageName: String, clickId: String): PaEMmpClickOutcome {
    // Without the wallet the postbacks can't be linked to the user, so the click is useless.
    val wallet = walletAddress()?.takeUnless { it.isBlank() }
      ?: return PaEMmpClickOutcome.NO_WALLET
    val template = urlSource.clickTemplate(packageName) ?: return PaEMmpClickOutcome.NO_LINK
    val url = PaEMmpClickUrlBuilder.build(
      template = template.url,
      params = PaEMmpClickParams(
        wallet = wallet,
        clickId = clickId,
        advertisingId = advertisingId(),
        campaignId = template.campaignId,
        channel = CHANNEL,
      ),
      mmp = template.mmp,
    ) ?: return PaEMmpClickOutcome.BAD_LINK
    if (BuildConfig.DEBUG) {
      // Not the URL: it carries the wallet address and the install's click id.
      Timber.tag("PaEMmp").i("${template.mmp} click for $packageName")
    }
    return clickClient.call(url)
  }

  private companion object {
    const val CHANNEL = "aptoide_games"
  }
}
