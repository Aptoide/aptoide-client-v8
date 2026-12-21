package com.aptoide.android.aptoidegames.newservices.di

import cm.aptoide.pt.feature_campaigns.CampaignRepository

/**
 * What makes the attribution calls of the apps read from the new services: on a direct build,
 * the [repository] that makes those of the apps read from v7, so that an app is reported the
 * same whichever service it came from.
 */
internal fun deviceApiCampaigns(repository: CampaignRepository): CampaignRepository? = repository
