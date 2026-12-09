plugins {
  alias(libs.plugins.android.library)
  alias(libs.plugins.android.module)
  alias(libs.plugins.composable)
  alias(libs.plugins.hilt)
  alias(libs.plugins.tests)
}

android {
  namespace = "cm.aptoide.pt.feature_apps"
}

dependencies {
  implementation(projects.aptoideNetwork)
  // The device API data sources take its generated interfaces in their constructors
  api(projects.deviceApi)
  implementation(projects.extension)
  implementation(projects.featureFlags)
  api(projects.featureCampaigns)

  testImplementation(libs.okhttp.mockwebserver)
}
