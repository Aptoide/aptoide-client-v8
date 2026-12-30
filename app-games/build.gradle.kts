import com.android.build.api.dsl.BaseFlavor
import java.text.SimpleDateFormat
import java.util.Date

plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.android.module)
  alias(libs.plugins.composable)
  alias(libs.plugins.hilt)
  alias(libs.plugins.ksp)
  alias(libs.plugins.gms)
  alias(libs.plugins.crashlytics)
  alias(libs.plugins.tests)
}

android {
  // Code for Aptoide Games off Google Play only, such as the apkfy device API fallback. AGP
  // creates no source set for two of the three flavor dimensions, so both modes share one
  // directory, and so do their unit tests. Added through the DSL so annotation processing
  // (Hilt) sees it too
  sourceSets {
    listOf("AptoideGamesDirectDev", "AptoideGamesDirectProd").forEach {
      maybeCreate(it.replaceFirstChar(Char::lowercase))
        .java.srcDir("src/aptoideGamesDirect/java")
      maybeCreate("test$it").java.srcDir("src/testAptoideGamesDirect/java")
    }
  }

  namespace = "com.aptoide.android.aptoidegames"

  ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
  }

  defaultConfig {
    versionName = (System.getenv("VERSION_NAME") ?: "").ifBlank { "internal.${getDate()}" }

    // MAX ad unit ids and the AdMob app id are per brand: see the aptoideGames / vanilla flavors.

    buildConfigField("String", "STORE_DOMAIN", "\"https://ws75-cache.aptoide.com/api/7.20240701/\"")
    buildConfigField("String", "SEARCH_BUZZ_DOMAIN", "\"https://buzz.aptoide.com:10002\"")
    buildConfigField(
      type = "String",
      name = "APTOIDE_WEB_SERVICES_APICHAIN_BDS_HOST",
      value = "\"https://apichain.blockchainds.com/\""
    )

    buildConfigField(
      type = "String",
      name = "APTOIDE_WEB_SERVICES_MMP_HOST",
      value = "\"https://aptoide-mmp.dev.aptoide.com/api/v1/\""
    )

    buildConfigField(
      type = "String",
      name = "RTB_HOST",
      value = "\"https://aptoide-rtb.aptoide.com\""
    )

    buildConfigField(
      type = "String",
      name = "RTB_COLLECTOR_HOST",
      value = "\"https://aptoide-rtb-client-collector.aptoide.com\""
    )

    buildConfigField(
      type = "String",
      name = "TC_URL",
      value = "\"https://aptoide.com/legal\""
    )
    buildConfigField(
      type = "String",
      name = "PP_URL",
      value = "\"https://aptoide.com/legal?section=privacy\""
    )

    buildConfigField(
      type = "String",
      name = "APPLOVIN_SDK_KEY",
      value = (project.findProperty("APPLOVIN_SDK_KEY") as? String
        ?: System.getenv("APPLOVIN_SDK_KEY")
        ?: "").toBuildConfigString()
    )
    buildConfigField(
      type = "String",
      name = "APP_OPEN_AD_UNIT_ID",
      value = "\"${project.findProperty("APP_OPEN_AD_UNIT_ID") ?: ""}\""
    )


    buildConfigFieldFromGradleProperty("ROOM_SCHEMA_VERSION")
    buildConfigFieldFromGradleProperty("ROOM_DATABASE_NAME")

    // AND-961: the Google Cloud project Play Integrity tokens are asked for; 0 asks for none
    buildConfigField(
      type = "long",
      name = "PLAY_INTEGRITY_CLOUD_PROJECT",
      value = "${playIntegrityCloudProject()}L"
    )
  }

  signingConfigs {
    create("signingConfigRelease") {
      storeFile = project.file(
        project.properties[
          System.getenv("KEY_STORE_FILE") ?: KeyHelper.KEY_STORE_FILE
        ].toString()
      )
      storePassword = project.properties[
        System.getenv("KEY_STORE_PASS") ?: KeyHelper.KEY_STORE_PASS
      ].toString()
      keyAlias =
        project.properties[System.getenv("KEY_ALIAS") ?: KeyHelper.KEY_ALIAS].toString()
      keyPassword =
        project.properties[System.getenv("KEY_PASS") ?: KeyHelper.KEY_PASS].toString()
    }
    // Direct keeps the original key because the v7 store matches updates by exact signature SHA-1.
    // Separate property names so a missing Play key fails signing instead of using the direct one
    create("signingConfigPlay") {
      storeFile = project.file(
        project.properties[
          System.getenv("PLAY_KEY_STORE_FILE") ?: KeyHelper.PLAY_KEY_STORE_FILE
        ].toString()
      )
      storePassword = project.properties[
        System.getenv("PLAY_KEY_STORE_PASS") ?: KeyHelper.PLAY_KEY_STORE_PASS
      ].toString()
      keyAlias =
        project.properties[System.getenv("PLAY_KEY_ALIAS") ?: KeyHelper.PLAY_KEY_ALIAS].toString()
      keyPassword =
        project.properties[System.getenv("PLAY_KEY_PASS") ?: KeyHelper.PLAY_KEY_PASS].toString()
    }
  }

  flavorDimensions.add(0, "brand")
  flavorDimensions.add(1, "distribution")
  flavorDimensions.add(2, "mode")

  productFlavors {
    create("aptoideGames") {
      dimension = "brand"
      applicationId = "com.aptoide.android.aptoidegames"
      versionCode = project.property("VERSION_CODE_APTOIDEGAMES").toString().toInt()
      buildConfigField(
        type = "String",
        name = "MARKET_NAME",
        value = "\"${System.getenv("STORE_NAME") ?: "aptoide-games"}\""
      )
      buildConfigField(
        type = "String",
        name = "DEEP_LINK_SCHEMA",
        value = "\"ag://\""
      )
      manifestPlaceholders["deepLinkScheme"] = "ag"
      configureMaxAdUnits(propertyPrefix = "")
    }

    create("vanilla") {
      dimension = "brand"
      applicationId = "cm.aptoide.pt"
      versionCode = project.property("VERSION_CODE_VANILLA").toString().toInt()
      buildConfigField(
        type = "String",
        name = "MARKET_NAME",
        value = "\"${System.getenv("STORE_NAME") ?: "apps"}\""
      )
      buildConfigField(
        type = "String",
        name = "DEEP_LINK_SCHEMA",
        value = "\"aptoide://\""
      )
      manifestPlaceholders["deepLinkScheme"] = "aptoide"
      configureMaxAdUnits(propertyPrefix = "VANILLA_")
    }

    create("direct") {
      dimension = "distribution"
      signingConfig = signingConfigs.getByName("signingConfigRelease")
      buildConfigField(
        type = "Boolean",
        name = "PLAY_DISTRIBUTION",
        value = "false"
      )
    }

    create("gplay") {
      dimension = "distribution"
      signingConfig = signingConfigs.getByName("signingConfigPlay")
      buildConfigField(
        type = "Boolean",
        name = "PLAY_DISTRIBUTION",
        value = "true"
      )
      // Reads the catalog from the device API instead of v7. On by default;
      // -PnewServices=false builds the rollback artifact that reads v7
      buildConfigField(
        type = "Boolean",
        name = "NEW_SERVICES_ENABLED",
        value = newServicesEnabled().toString()
      )
    }

    create("dev") {
      dimension = "mode"
      applicationIdSuffix = ".dev"

      // Internal builds must never attribute MMP events to the production
      // store account ("0" = unattributed, the OEMID_APTOIDEGAMES default).
      buildConfigField(
        type = "String",
        name = "OEMID",
        value = "\"0\""
      )
      buildConfigField(
        type = "String",
        name = "INDICATIVE_KEY",
        value = "\"${project.property("INDICATIVE_KEY_DEV")}\""
      )
      buildConfigField(
        type = "String",
        name = "GAME_GENIE_API",
        value = "\"https://genie-chatbot.dev.aptoide.com/\""
      )
      buildConfigField(
        type = "String",
        name = "AHAB_DOMAIN",
        value = "\"https://api.dev.aptoide.com/ahab/8.20240801/\""
      )
      buildConfigField(
        "String",
        "STORE_ENV_DOMAIN",
        "\"https://ws75-devel.aptoide.com/api/7.20240701/\""
      )
      buildConfigField(
        type = "String",
        name = "API_CHAIN_CATAPPULT_HOST",
        value = "\"${project.property("API_CHAIN_CATAPPULT_HOST_DEV")}\""
      )

      buildConfigField(
        type = "String",
        name = "REWARDS_HOST",
        value = "\"${project.property("REWARDS_HOST_DEV")}\""
      )

      buildConfigField(
        type = "String",
        name = "APTOIDE_WEB_SERVICES_HOST",
        value = "\"${project.property("APTOIDE_WEB_SERVICES_HOST_DEV")}\""
      )
      buildConfigField(
        type = "String",
        name = "GOOGLE_AUTH_CLIENT_ID",
        value = "\"${project.property("GOOGLE_AUTH_CLIENT_ID_DEV")}\""
      )
      // The rules of the competitive placement. -PSTUDIO_LIVEOPS_HOST= reads them from another
      // server, or with nothing after it from none, which turns the placement off
      val liveOpsHost = project.findProperty("STUDIO_LIVEOPS_HOST")
        ?: "https://liveops-studio.dev.aptoide.com"
      buildConfigField(
        type = "String",
        name = "STUDIO_LIVEOPS_HOST",
        value = "\"$liveOpsHost\""
      )
    }

    create("prod") {
      dimension = "mode"

      buildConfigField(
        type = "String",
        name = "OEMID",
        value = "\"${project.properties[System.getenv("OEMID") ?: KeyHelper.OEMID]}\""
      )
      buildConfigField(
        type = "String",
        name = "INDICATIVE_KEY",
        value = "\"${project.property("INDICATIVE_KEY_PROD")}\""
      )
      buildConfigField(
        type = "String",
        name = "APTOIDE_WEB_SERVICES_MMP_HOST",
        value = "\"https://aptoide-mmp.aptoide.com/api/v1/\""
      )
      buildConfigField(
        "String",
        "STORE_ENV_DOMAIN",
        "\"https://ws75.aptoide.com/api/7.20240701/\""
      )
      buildConfigField(
        type = "String",
        name = "GAME_GENIE_API",
        value = "\"https://genie-chatbot.aptoide.com/\""
      )
      buildConfigField(
        type = "String",
        name = "AHAB_DOMAIN",
        value = "\"https://api.aptoide.com/ahab/8.20240801/\""
      )
      buildConfigField(
        type = "String",
        name = "API_CHAIN_CATAPPULT_HOST",
        value = "\"${project.property("API_CHAIN_CATAPPULT_HOST")}\""
      )
      buildConfigField(
        type = "String",
        name = "REWARDS_HOST",
        value = "\"${project.property("REWARDS_HOST")}\""
      )
      buildConfigField(
        type = "String",
        name = "APTOIDE_WEB_SERVICES_HOST",
        value = "\"${project.property("APTOIDE_WEB_SERVICES_HOST_PROD")}\""
      )
      buildConfigField(
        type = "String",
        name = "GOOGLE_AUTH_CLIENT_ID",
        value = "\"${project.property("GOOGLE_AUTH_CLIENT_ID_PROD")}\""
      )
      // The rules of the competitive placement. -PSTUDIO_LIVEOPS_HOST= reads them from another
      // server, or with nothing after it from none, which turns the placement off
      val liveOpsHost = project.findProperty("STUDIO_LIVEOPS_HOST")
        ?: "https://liveops-studio.aptoide.com"
      buildConfigField(
        type = "String",
        name = "STUDIO_LIVEOPS_HOST",
        value = "\"$liveOpsHost\""
      )
    }
  }

  applicationVariants.all {
    val variant = this
    variant.outputs
      .map { it as com.android.build.gradle.internal.api.BaseVariantOutputImpl }
      .forEach { output ->
        val isSigned = if (variant.isSigningReady) {
          ""
        } else {
          "_unsigned"
        }
        val isVanilla = variant.productFlavors.any { it.name == "vanilla" }
        val brandPrefix = if (isVanilla) "Aptoide" else "AptoideGames"
        val defaultStoreName = if (isVanilla) "apps" else "aptoide-games"
        val storeName =
          System.getenv("STORE_NAME")?.takeIf { it != defaultStoreName }?.let { "_$it" } ?: ""
        val outputFileName =
          "${brandPrefix}_${variant.baseName}_${variant.versionName}_${variant.versionCode}$storeName$isSigned.apk"
        println("OutputFileName: $outputFileName")
        output.outputFileName = outputFileName
      }
  }

  hilt {
    enableAggregatingTask = true
  }
}

// Strict on purpose: a mistyped value must not quietly build with the switch on or off
fun newServicesEnabled(): Boolean =
  when (val enabled = project.findProperty("newServices")?.toString()) {
    null, "", "true" -> true
    "false" -> false
    else -> throw GradleException("Unknown newServices '$enabled', expected 'true' or 'false'")
  }

// Gradle property, then environment variable; blank or missing is 0 (no Play Integrity tokens).
// Strict on purpose: a mistyped number must not quietly build without tokens
fun playIntegrityCloudProject(): Long {
  val name = "PLAY_INTEGRITY_CLOUD_PROJECT"
  val value = (project.findProperty(name)?.toString()?.takeIf { it.isNotBlank() }
    ?: System.getenv(name)).orEmpty().trim()
  if (value.isEmpty()) return 0L
  return value.toLongOrNull()?.takeIf { it >= 0 }
    ?: throw GradleException("Invalid $name '$value', expected a Google Cloud project number")
}

// The environment of the new services follows the mode flavor. The dev services hold no
// Google Play catalog tokens, so -PnewServicesEnv=prod points a dev build at production to
// exercise inline installs. There is no way to point a prod build at the dev services.
fun newServicesInProd(isProdMode: Boolean): Boolean =
  when (val env = project.findProperty("newServicesEnv")?.toString()) {
    null, "" -> isProdMode
    "prod" -> true
    else -> throw GradleException("Unknown newServicesEnv '$env', the only override is 'prod'")
  }

fun deviceApiDomain(isProdMode: Boolean): String =
  if (newServicesInProd(isProdMode)) "https://api.aptoide.com/"
  else "https://api.dev.aptoide.com/"

// Decided with the device API, by the same answer: a token of one environment means nothing
// to the other, so a build must never sign in on one and write on the other
fun authApiDomain(isProdMode: Boolean): String =
  if (newServicesInProd(isProdMode)) "https://auth.aptoide.com/"
  else "https://auth.dev.aptoide.com/"

// Strict on purpose: a mistyped number must not quietly build with the hour of the service
fun accountTokenTtl(): Long {
  val told = project.findProperty("accountTokenTtl")?.toString().orEmpty().trim()
  if (told.isEmpty()) return 0L
  return told.toLongOrNull()?.takeIf { it > 0 }
    ?: throw GradleException("Invalid accountTokenTtl '$told', expected a number of seconds")
}

androidComponents {
  beforeVariants { variantBuilder ->
    // Only the aptoideGames brand is published on Google Play
    val isVanilla = variantBuilder.productFlavors.contains("brand" to "vanilla")
    val isGplay = variantBuilder.productFlavors.contains("distribution" to "gplay")
    if (isVanilla && isGplay) {
      variantBuilder.enable = false
    }
  }
  onVariants { variant ->
    // The brand dimension outranks the distribution dimension in the DSL merge, so the
    // Play-distribution store override must be applied at the variant level
    if (variant.productFlavors.contains("distribution" to "gplay")) {
      variant.buildConfigFields?.put(
        "MARKET_NAME",
        com.android.build.api.variant.BuildConfigField(
          type = "String",
          value = "\"${System.getenv("STORE_NAME") ?: "aptoidegames-play-us"}\"",
          comment = "Default store for Play-distributed builds"
        )
      )
    }
    // Every build can reach the device API; which ones read from it is decided by DI
    val isProdMode = variant.productFlavors.contains("mode" to "prod")
    variant.buildConfigFields?.put(
      "DEVICE_API_DOMAIN",
      com.android.build.api.variant.BuildConfigField(
        type = "String",
        value = "\"${deviceApiDomain(isProdMode)}\"",
        comment = "Host of the device API"
      )
    )
    // The Aptoide account is of the direct builds alone: the Play build is not even told
    // where the auth service is
    if (variant.productFlavors.contains("distribution" to "direct")) {
      variant.buildConfigFields?.put(
        "AUTH_API_DOMAIN",
        com.android.build.api.variant.BuildConfigField(
          type = "String",
          value = "\"${authApiDomain(isProdMode)}\"",
          comment = "Host of the auth service, of the environment of the device API"
        )
      )
      // Zero for CI and the releases, which take the lifetime of a token from the service.
      // A local debug build passes -PaccountTokenTtl=90 to believe that a token lasts ninety
      // seconds, so that a renewal can be seen on a device without waiting an hour: a short
      // value shows the renewal ahead of time, a long one the refusal and the retry.
      // A release build never takes it
      val tokenTtl = if (variant.buildType == "debug") accountTokenTtl() else 0L
      variant.buildConfigFields?.put(
        "ACCOUNT_TOKEN_TTL",
        com.android.build.api.variant.BuildConfigField(
          type = "long",
          value = "${tokenTtl}L",
          comment = "Seconds a local build takes an access token to last, or 0"
        )
      )
    }
    // Empty for CI and the releases, which leave each surface to the remote config. A local
    // debug build passes -Pv1Surfaces=appview,search (or none) to read those surfaces, and
    // only those, from the new services, so that either side can be checked on a device.
    // The account and the reviews are named the same way (account, reviews), and such a
    // build has them off unless it names them.
    // A release build never takes it: there the remote config must stay the one switch
    val v1Surfaces = project.findProperty("v1Surfaces")?.toString().orEmpty()
      .takeIf { variant.buildType == "debug" }
      .orEmpty()
    variant.buildConfigFields?.put(
      "V1_SURFACES",
      com.android.build.api.variant.BuildConfigField(
        type = "String",
        value = "\"$v1Surfaces\"",
        comment = "Surfaces a local build reads from the new services"
      )
    )
    // Empty for CI and the releases, which leave each experiment to the remote config. A local
    // debug build passes -Pexperiments=home_suggested:columns (key:arm, comma-separated) to
    // show those arms whatever the config says, so that an arm can be checked on a device.
    // A release build never takes it: there the remote config must stay the one switch
    val experiments = project.findProperty("experiments")?.toString().orEmpty()
      .takeIf { variant.buildType == "debug" }
      .orEmpty()
    variant.buildConfigFields?.put(
      "EXPERIMENTS",
      com.android.build.api.variant.BuildConfigField(
        type = "String",
        value = "\"$experiments\"",
        comment = "Arms a local build shows, whatever the remote config says"
      )
    )
  }
}

dependencies {
  implementation(projects.featureApps)
  implementation(projects.featureHome)
  implementation(projects.featureFlags)
  implementation(projects.featureAppview)
  implementation(projects.featureCategories)
  implementation(projects.featureEditorial)
  implementation(projects.aptoideUi)
  implementation(projects.featureOos)
  implementation(projects.downloadView)
  implementation(projects.aptoideInstaller)
  implementation(projects.aptoideNetwork)
  implementation(projects.featureCampaigns)
  implementation(projects.deviceApi)
  implementation(projects.featureAccount)
  implementation(projects.environmentInfo)
  implementation(projects.exceptionHandler)
  implementation(projects.extension)
  implementation(projects.installManager)
  implementation(projects.aptoideTaskInfo)
  implementation(projects.networkListener)
  implementation(projects.featureSearch)
  implementation(projects.featureUpdates)
  implementation(projects.androidYoutubePlayer.core)
  implementation(projects.installInfoMapper)
  implementation(projects.featureApkfy)
  implementation(projects.featureBonus)
  implementation(projects.feautureAppComingSoon)
  implementation(projects.playAndEarn.campaigns)
  implementation(projects.playAndEarn.sessions)
  implementation(projects.playAndEarn.exchange)
  implementation(projects.playAndEarn.events)
  implementation(projects.featureWallet.authorization)
  implementation(projects.featureWallet.walletInfo)
  implementation(projects.featureWallet.gamification)
  implementation(projects.featureWallet.datastore)
  implementation(projects.featureUsageStats)

  //room
  implementation(libs.room)
  implementation(libs.lifecycle.service)
  ksp(libs.room.compiler)
  implementation(libs.room.ktx)

  testImplementation(libs.json)
  testImplementation(libs.kxml2)
  testImplementation(libs.okhttp.mockwebserver)

  //Firebase
  implementation(platform(libs.firebase.bom))
  implementation(libs.bundles.firebase)

  //Indicative
  implementation(libs.indicative.sdk)

  //Store
  implementation(libs.datastore)

  implementation(libs.play.services.basement)
  implementation(libs.gms.play.services.ads)
  implementation(libs.applovin.sdk)
  // MAX mediation adapters (network SDKs are transitive). Keep in sync with the MAX dashboard.
  // Direct distribution only: the Google Play build never requests ads and must not ship the
  // network SDKs (Google Mobile Ads in particular starts a content provider at process launch).
  "directImplementation"(libs.applovin.adapter.inmobi)
  "directImplementation"(libs.applovin.adapter.vungle) // Liftoff Monetize
  "directImplementation"(libs.applovin.adapter.mintegral)
  "directImplementation"(libs.applovin.adapter.unityads)
  "directImplementation"(libs.applovin.adapter.google) // Google AdMob + Google bidding
  "directImplementation"(libs.applovin.adapter.google.ad.manager) // Google Ad Manager

  //Accompanist
  implementation(libs.accompanist.webview)
  implementation(libs.accompanist.permissions)

  //Workmanager
  implementation(libs.work.manager)
  implementation(libs.hilt.work)

  implementation(libs.lifecycle.process)

  //Pinch to zoom
  implementation(libs.zoomable)

//SVG support for Coil
  implementation(libs.coil.svg)

//animations
  implementation(libs.lottie.compose)

  //Palette (dominant color extraction)
  implementation(libs.palette)

  //Authentication and authorization
  implementation(libs.credentials)
  implementation(libs.credentials.playServices)
  implementation(libs.googleId)
  implementation(libs.play.services.auth)

  implementation(libs.constraintLayout.compose)

  implementation(libs.lifecycle.service)

  //Media3 ExoPlayer
  implementation(libs.media3.exoplayer)
  implementation(libs.media3.ui)

  //Root detection, reported with the Play & Earn device checks
  implementation(libs.rootbeer)

  //Play Integrity tokens for the Play & Earn session start and redeem
  implementation(libs.play.integrity)
}

fun BaseFlavor.buildConfigFieldFromGradleProperty(gradlePropertyName: String) {
  val propertyValue = project.properties[gradlePropertyName].toString()
  val androidResourceName = "GRADLE_${gradlePropertyName}"
  buildConfigField("String", androidResourceName, "\"$propertyValue\"")
}

fun getDate(): String {
  val sdf = SimpleDateFormat("yyyyMMdd")
  return sdf.format(Date())
}

/** Gradle property, then environment variable, then blank. */
fun Project.adProperty(name: String): String =
  (findProperty(name) as? String) ?: System.getenv(name) ?: ""

/**
 * MAX ad unit ids and the AdMob app id for one brand. MAX units are per package, so each brand
 * reads its own set of properties ([propertyPrefix] "" for Aptoide Games, "VANILLA_" for Aptoide):
 * HOME_NATIVE_AD_UNIT_ID, SEARCH_NATIVE_AD_UNIT_ID, APP_DETAIL_NATIVE_AD_UNIT_ID,
 * BROWSE_NATIVE_AD_UNIT_ID (category / Top Charts / collection lists) and SEARCH_MREC_AD_UNIT_ID
 * (the Search MREC treatment). A blank id disables that placement, which is the default outside CI.
 * AD_MOB_APPLICATION_ID falls back to Google's published test app id, because Google Mobile Ads
 * crashes at startup without one; CI injects the production ids like APPLOVIN_SDK_KEY.
 */
fun com.android.build.api.dsl.ApplicationProductFlavor.configureMaxAdUnits(propertyPrefix: String) {
  val missingProperties = mutableListOf<String>()
  listOf(
    "HOME_NATIVE_AD_UNIT_ID",
    "SEARCH_NATIVE_AD_UNIT_ID",
    "APP_DETAIL_NATIVE_AD_UNIT_ID",
    "BROWSE_NATIVE_AD_UNIT_ID",
    "SEARCH_MREC_AD_UNIT_ID",
  ).forEach { field ->
    val unitId = project.adProperty(propertyPrefix + field)
    if (unitId.isBlank()) missingProperties += propertyPrefix + field
    buildConfigField(
      type = "String",
      name = field,
      value = unitId.toBuildConfigString(),
    )
  }
  val adMobAppId = project.adProperty(propertyPrefix + "AD_MOB_APPLICATION_ID")
  if (adMobAppId.isBlank()) missingProperties += propertyPrefix + "AD_MOB_APPLICATION_ID"
  manifestPlaceholders["admobAppId"] =
    adMobAppId.ifBlank { "ca-app-pub-3940256099942544~3347511713" }
  warnOnMissingAdProperties(brand = name, missingProperties = missingProperties)
}

/**
 * A blank unit id switches its placements off for good in that build, and nothing at runtime says
 * so: Vanilla 10.0.2 shipped with every unit blank (APT-242). So a direct release build of [brand]
 * names the properties it was built without. A warning, not a failure: builds outside CI have none.
 */
fun Project.warnOnMissingAdProperties(brand: String, missingProperties: List<String>) {
  if (missingProperties.isEmpty()) return
  val releasePackageTaskPrefix = "package${brand.replaceFirstChar { it.uppercase() }}Direct"
  gradle.taskGraph.whenReady {
    val buildsDirectRelease = allTasks.any { task ->
      task.project == this@warnOnMissingAdProperties &&
        task.name.startsWith(releasePackageTaskPrefix) &&
        task.name.contains("Release")
    }
    if (buildsDirectRelease) {
      logger.warn(
        "WARNING: $brand release is being built without ${missingProperties.joinToString()}. " +
          "A blank unit id keeps its ad placements off in this build; a blank AdMob " +
          "application id ships Google's sample one. See docs/MAX_PLACEMENTS.md, section 2."
      )
    }
  }
}

// CompetitiveHeadlineTranslationsTest reads the strings of every language from the source
// folder. Without them as an input, a change to a translation alone leaves the test task up to
// date, and the test that guards it does not run
tasks.withType<Test>().configureEach {
  inputs.files(fileTree("src/main/res") { include("values*/strings.xml") })
    .withPropertyName("stringsReadByTests")
    .withPathSensitivity(PathSensitivity.RELATIVE)
}

fun String.toBuildConfigString(): String {
  return "\"${replace("\\", "\\\\").replace("\"", "\\\"")}\""
}
