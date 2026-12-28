package com.aptoide.android.aptoidegames.installer

import cm.aptoide.pt.feature_apps.data.App
import cm.aptoide.pt.feature_apps.domain.AppMetaUseCase
import cm.aptoide.pt.feature_apps.domain.AppOrigin
import cm.aptoide.pt.feature_campaigns.Campaign
import cm.aptoide.pt.feature_campaigns.CampaignRepository
import cm.aptoide.pt.feature_campaigns.UTMInfo
import cm.aptoide.pt.feature_campaigns.toAptoideMMPCampaign
import cm.aptoide.pt.feature_campaigns.toMMPLinkerCampaign
import com.aptoide.android.aptoidegames.newservices.di.deviceApiCampaigns
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Reports the start of an install to the campaign of its app.
 *
 * An app that came with a campaign reports to it, at once. The new services also name apps
 * without one, where their contract has no place for it: the app an article writes about, the
 * app of a promo card. An install started from such an app reports to the campaign of its
 * detail, read here ([detailOf]) for that alone, so an install started in an article counts
 * as one started from a row does.
 *
 * The read is made on [scope], which outlives the screen: the install never waits for it, and
 * leaving the article after the tap does not lose the report. A detail that says nothing of a
 * campaign, or that cannot be read, reports nothing.
 *
 * An app with a campaign of its own never has its detail read, so nothing is reported twice.
 * Nor is any detail read on a build that makes no attribution calls for the apps of the new
 * services ([readsDetails], the Play build): nothing could come of it.
 */
@Singleton
class InstallCampaigns internal constructor(
  private val detailOf: suspend (App) -> App,
  private val scope: CoroutineScope,
  private val report: (Campaign, UTMInfo, Boolean) -> Unit,
  private val readsDetails: Boolean = true,
) {

  @Inject
  constructor(
    appMetaUseCase: AppMetaUseCase,
    campaignRepository: CampaignRepository,
  ) : this(
    detailOf = { appMetaUseCase.getMetaInfo(source = it.asSource()) },
    scope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
    report = Campaign::reportInstallStart,
    readsDetails = deviceApiCampaigns(campaignRepository) != null,
  )

  /**
   * [onAppView] says the install started on the page of the app, where the tap that opened
   * the page was already reported as the click.
   */
  fun onInstallStarted(app: App, utmInfo: UTMInfo, onAppView: Boolean) {
    app.campaigns?.let { return report(it, utmInfo, onAppView) }
    if (!readsDetails || !app.isNamedWithoutCampaign) return
    scope.launch {
      try {
        detailOf(app).campaigns?.let { report(it, utmInfo, onAppView) }
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Timber.w(e, "No campaign read for the install of %s", app.packageName)
      }
    }
  }
}

// An app of the new services that is not a detail may have come from where no campaign is
// sent. A detail says all there is to say, and v7 sends the campaign with every app
private val App.isNamedWithoutCampaign: Boolean
  get() = origin == AppOrigin.DEVICE_API && !hasMeta && campaigns == null

/**
 * What the start of an install tells a campaign: a download, and before it the click, unless
 * the install started on the page of the app ([onAppView]).
 */
internal fun Campaign.reportInstallStart(utmInfo: UTMInfo, onAppView: Boolean) {
  if (!onAppView) toAptoideMMPCampaign().sendClickEvent(utmInfo = utmInfo)
  toAptoideMMPCampaign().sendDownloadEvent(utmInfo = utmInfo)
  toMMPLinkerCampaign().sendDownloadEvent()
}
