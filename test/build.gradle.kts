plugins {
  alias(libs.plugins.android.library)
  alias(libs.plugins.android.module)
  alias(libs.plugins.junit5)
}

android {
  namespace = "cm.aptoide.pt.test"
}

dependencies {

  api(libs.junit)

  // New TDD dependencies
  api(libs.junit.jupiter.api)
  testRuntimeOnly(libs.junit.jupiter.engine)
  // Without the launcher the module's own tests fail to start ("Failed to load JUnit Platform")
  testRuntimeOnly(libs.junit.platform.launcher)
  api(libs.junit.jupiter.params)
  api(libs.junit.jupiter.vantage)
  api(libs.coroutines.test)
  api(libs.turbine)
}
