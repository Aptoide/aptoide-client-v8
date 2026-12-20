plugins {
  alias(libs.plugins.android.library)
  alias(libs.plugins.android.module)
  alias(libs.plugins.composable)
  alias(libs.plugins.hilt)
  alias(libs.plugins.tests)
}

android {
  namespace = "cm.aptoide.pt.feature_editorial"
}

dependencies {
  implementation(projects.aptoideNetwork)
  implementation(projects.featureApps)
  // The device API data source takes its generated interface in its constructor, and the
  // repository hands out its pagers
  api(projects.deviceApi)
  implementation(projects.extension)
}
