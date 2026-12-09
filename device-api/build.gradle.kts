import openapi.PrepareOpenApiSpecTask
import org.openapitools.generator.gradle.plugin.tasks.GenerateTask

plugins {
  alias(libs.plugins.android.library)
  alias(libs.plugins.android.module)
  alias(libs.plugins.hilt)
  alias(libs.plugins.tests)
  alias(libs.plugins.openapi.generator)
}

// The device API client is generated from the vendored contract (openapi/device.json, refreshed
// with openapi/sync.sh). Generated code is build output: change the spec, never the code.
val generatedPackage = "cm.aptoide.pt.device_api.generated"

val prepareDeviceSpec = tasks.register<PrepareOpenApiSpecTask>("prepareDeviceSpec") {
  spec = layout.projectDirectory.file("openapi/device.json")
  output = layout.buildDirectory.file("openapi/device.json")
  pathPrefix = "/android/v1/"
  operationIdMarker = "_android_v1_"
  unions = mapOf(
    "HomeResponse.sections" to "HomeSection",
    "PromoCardResponse.target" to "PromoTarget",
  )
  // The client sends the variant as a query parameter, never as a header
  droppedHeaders = setOf("x-aptoide-variant")

  // Stop-gaps for what the contract does not declare yet, reported to the backend. Each fails
  // the build once the contract catches up, so it gets deleted.
  // Counters go beyond what an Int holds: dev serves downloads of 12 594 562 576
  int64Properties = setOf("downloads", "aptoide_downloads", "size_bytes", "count", "helpful_votes")
  undeclaredQueryParameters = mapOf(
    // Pull-to-refresh, handled at the edge (D-058)
    "/android/v1/apps" to listOf("refresh:integer"),
    "/android/v1/home" to listOf("refresh:integer"),
    "/android/v1/cards" to listOf("refresh:integer"),
    "/android/v1/collections/{slug}" to listOf("refresh:integer"),
    // The service reads `variant` to pick the catalog whose apps it counts
    "/android/v1/categories" to listOf("refresh:integer", "variant:string"),
  )
}

val generatedDeviceApi = layout.buildDirectory.dir("generated/openapi/device")

val generateDeviceApi = tasks.register<GenerateTask>("generateDeviceApi") {
  generatorName = "kotlin"
  library = "jvm-retrofit2"
  // As an encoded URI and not as a file: the generator resolves references against the
  // location of the spec and refuses a path with a space in it, which the CI workspace has
  val preparedSpec = prepareDeviceSpec.flatMap { it.output }
  inputs.file(preparedSpec)
    .withPropertyName("preparedSpec")
    .withPathSensitivity(PathSensitivity.NONE)
  remoteInputSpec = preparedSpec.map { it.asFile.toURI().toASCIIString() }
  outputDir = generatedDeviceApi
  packageName = generatedPackage
  apiPackage = "$generatedPackage.api"
  modelPackage = "$generatedPackage.model"
  configOptions = mapOf(
    "serializationLibrary" to "gson",
    "useCoroutines" to "true",
    // The interfaces return the body; a failure is a retrofit2.HttpException, as deviceApiCall
    // expects
    "useResponseAsReturnType" to "false",
    "dateLibrary" to "string",
    "enumPropertyNaming" to "UPPERCASE",
    "additionalModelTypeAnnotations" to "@androidx.annotation.Keep",
  )
  // The unions are read by hand-written types that skip a type they do not know
  schemaMappings = mapOf(
    "HomeSection" to "cm.aptoide.pt.device_api.union.HomeSection",
    "PromoTarget" to "cm.aptoide.pt.device_api.union.PromoTarget",
  )
  // A `number` without a format is a BigDecimal otherwise
  typeMappings = mapOf("number" to "kotlin.Double")
  // Interfaces and models only: no ApiClient, no build files, no docs
  globalProperties = mapOf(
    "apis" to "",
    "models" to "",
    "supportingFiles" to "CollectionFormats.kt",
    "apiDocs" to "false",
    "modelDocs" to "false",
    "apiTests" to "false",
    "modelTests" to "false",
  )
  cleanupOutput = true
}

android {
  namespace = "cm.aptoide.pt.device_api"

  // A plain directory: AGP takes no Provider here, so the task dependency is declared below
  sourceSets["main"].java.srcDir(generatedDeviceApi.get().dir("src/main/kotlin").asFile)
}

tasks.named("preBuild") { dependsOn(generateDeviceApi) }

dependencies {
  implementation(projects.environmentInfo)

  api(libs.retrofit)
  api(libs.okhttp)
  api(libs.retrofit.gson.converter)

  testImplementation(libs.okhttp.mockwebserver)
}
