plugins {
  alias(libs.plugins.android.library)
  alias(libs.plugins.android.module)
  alias(libs.plugins.composable)
  alias(libs.plugins.hilt)
  alias(libs.plugins.tests)
}

android {
  namespace = "cm.aptoide.pt.feature_home"
}

dependencies {
  implementation(projects.aptoideNetwork)
  api(projects.deviceApi)
  implementation(projects.featureApps)
  implementation(projects.featureCategories)
  implementation(projects.featureEditorial)
  implementation(projects.featureReactions)
  implementation(projects.extension)
  implementation(projects.featureBonus)
}
