plugins {
  alias(libs.plugins.android.library)
  alias(libs.plugins.android.module)
  alias(libs.plugins.composable)
  alias(libs.plugins.hilt)
  alias(libs.plugins.ksp)
  alias(libs.plugins.tests)
}

android {
  namespace = "cm.aptoide.pt.feature_search"

  ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
  }
}

dependencies {
  implementation(projects.featureAppview)
  implementation(projects.aptoideNetwork)
  // The device API data sources take its generated interfaces in their constructors
  api(projects.deviceApi)
  implementation(projects.featureApps)
  implementation(projects.extension)

  //room
  implementation(libs.room)
  ksp(libs.room.compiler)
  implementation(libs.room.ktx)

  testImplementation(libs.okhttp.mockwebserver)
}
