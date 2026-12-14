pluginManagement {
  includeBuild("build-logic")
  repositories {
    google()
    mavenCentral()
    gradlePluginPortal()
  }
}

@Suppress("UnstableApiUsage")
dependencyResolutionManagement {
  //TODO: Replace with FAIL_ON_PROJECT_REPOS and remove repository declarations outside this file
  repositoriesMode = RepositoriesMode.PREFER_SETTINGS
  repositories {
    google()
    mavenCentral()
    maven { url = uri("https://jitpack.io") }
    // Mintegral SDK (transitive dep of the MAX mintegral-adapter) is not on Maven Central.
    maven {
      url = uri("https://dl-maven-android.mintegral.com/repository/mbridge_android_sdk_oversea")
      content { includeGroup("com.mbridge.msdk.oversea") }
    }
  }
}

rootProject.name = "aptoide-client"

enableFeaturePreview("TYPESAFE_PROJECT_ACCESSORS")
include(
  ":app",
  ":app-games",
  ":aptoide-installer",
  ":aptoide-task-info",
  ":install-manager",
  ":feature_search",
  ":feature_apps",
  ":feature-home",
  ":feature_updates",
  ":aptoide-network",
  ":feature_appview",
  ":feature_report_app",
  ":feature-flags",
  ":aptoide-ui",
  ":feature_editorial",
  ":feature-reactions",
  ":download-view",
  ":test",
  ":feature_campaigns",
  ":feature_categories",
  ":android-youtube-player:core",
  ":feature-profile",
  ":feature-settings",
  ":environment-info",
  ":exception-handler",
  ":extension",
  ":feature-oos",
  ":install-info-mapper",
  ":network-listener",
  ":feature-appcoins",
  ":feature-apkfy",
  ":feature-bonus",
  ":feauture_app_coming_soon",
  ":feature-wallet:datastore",
  ":play-and-earn:campaigns",
  ":play-and-earn:exchange",
  ":play-and-earn:events",
  ":feature-wallet:authorization",
  ":feature-wallet:wallet-info",
  ":feature-wallet:gamification",
  ":feature-usage-stats",
  ":play-and-earn:sessions",
  ":device-api",
  ":feature-account"
)
