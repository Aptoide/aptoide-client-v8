plugins {
  alias(libs.plugins.android.library)
  alias(libs.plugins.android.module)
  alias(libs.plugins.tests)
}

android {
  namespace = "cm.aptoide.pt.feature_account"
}

dependencies {
  implementation(projects.deviceApi)
  implementation(libs.datastore)
}
