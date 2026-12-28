package com.aptoide.android.aptoidegames.newservices.di

import cm.aptoide.pt.feature_campaigns.CampaignRepository

/**
 * What makes the attribution calls of the apps read from the new services: nothing on the Play
 * build. It has never made them for the catalog it reads there, and whether it starts to is a
 * decision of its own, not one that comes with the service sending them (APT-358). The apps it
 * still reads from v7 keep theirs.
 *
 * `InstallCampaigns` goes by this too: where this answers nothing, it reads no detail to find
 * the campaign of an app that came without one (APT-359).
 */
@Suppress("UNUSED_PARAMETER")
internal fun deviceApiCampaigns(repository: CampaignRepository): CampaignRepository? = null
