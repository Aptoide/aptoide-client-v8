plugins {
  alias(libs.plugins.android.library)
  alias(libs.plugins.android.module)
  alias(libs.plugins.composable)
  alias(libs.plugins.hilt)
  alias(libs.plugins.tests)
}

android {
  namespace = "cm.aptoide.pt.feature_categories"
}

dependencies {
  implementation(projects.aptoideNetwork)
  // The device API data sources take its generated interfaces in their constructors
  api(projects.deviceApi)
  implementation(projects.extension)

  testImplementation(libs.okhttp.mockwebserver)
}
