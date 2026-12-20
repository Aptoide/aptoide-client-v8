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
  retrofitClient(
    preparedSpec = prepareDeviceSpec.flatMap { it.output },
    into = generatedDeviceApi,
    basePackage = generatedPackage,
    // The unions are read by hand-written types that skip a type they do not know
    unionTypes = mapOf(
      "HomeSection" to "cm.aptoide.pt.device_api.union.HomeSection",
      "PromoTarget" to "cm.aptoide.pt.device_api.union.PromoTarget",
    ),
  )
}

// The editorial service answers on the host of the device API and has a contract of its own
// (openapi/editorial.json, vendored with the other). Its client is generated apart, in a
// package of its own, so that neither contract can take a name from the other.
val generatedEditorialPackage = "cm.aptoide.pt.device_api.editorial.generated"

val prepareEditorialSpec = tasks.register<PrepareOpenApiSpecTask>("prepareEditorialSpec") {
  spec = layout.projectDirectory.file("openapi/editorial.json")
  output = layout.buildDirectory.file("openapi/editorial.json")
  // Its routes start at the root: `/editorials` and what is under it
  pathPrefix = "/"
  operationIdMarker = "_editorials"
  unions = mapOf("EditorialResponse.blocks" to "ArticleBlock")
  // A counter, as those of the device API that outgrew an Int
  int64Properties = setOf("view_count")
  droppedHeaders = setOf("x-aptoide-variant")
}

val generatedEditorialApi = layout.buildDirectory.dir("generated/openapi/editorial")

val generateEditorialApi = tasks.register<GenerateTask>("generateEditorialApi") {
  retrofitClient(
    preparedSpec = prepareEditorialSpec.flatMap { it.output },
    into = generatedEditorialApi,
    basePackage = generatedEditorialPackage,
    unionTypes = mapOf("ArticleBlock" to "cm.aptoide.pt.device_api.union.ArticleBlock"),
  )
}

// The auth service has a host and a contract of its own (openapi/auth.json, vendored with the
// others). Its routes are under `/user`, so they land in one interface, `UserApi`.
val generatedAuthPackage = "cm.aptoide.pt.device_api.auth.generated"

val prepareAuthSpec = tasks.register<PrepareOpenApiSpecTask>("prepareAuthSpec") {
  spec = layout.projectDirectory.file("openapi/auth.json")
  output = layout.buildDirectory.file("openapi/auth.json")
  pathPrefix = "/"
  operationIdMarker = "_user_"
  // The keys the other services check a token with: no client calls it
  droppedPaths = setOf("/.well-known/jwks.json")
  // One route for every step of signing in, answering a code request or a pair of tokens
  responseUnions = mapOf("POST /user/authorize" to "AuthorizeResult")
  // The routes that need a token take it as the review and comment routes do
  bearerSchemes = mapOf("HTTPBearer" to "authorization")
}

val generatedAuthApi = layout.buildDirectory.dir("generated/openapi/auth")

val generateAuthApi = tasks.register<GenerateTask>("generateAuthApi") {
  retrofitClient(
    preparedSpec = prepareAuthSpec.flatMap { it.output },
    into = generatedAuthApi,
    basePackage = generatedAuthPackage,
    unionTypes = mapOf("AuthorizeResult" to "cm.aptoide.pt.device_api.union.AuthorizeResult"),
  )
}

/**
 * Retrofit interfaces and Gson models for [preparedSpec], and nothing else, written [into]
 * a folder of their own under [basePackage]. Each of the [unionTypes] is a placeholder the
 * pre-pass left for a union, and the hand-written type that reads it.
 */
fun GenerateTask.retrofitClient(
  preparedSpec: Provider<RegularFile>,
  into: Provider<Directory>,
  basePackage: String,
  unionTypes: Map<String, String>,
) {
  generatorName = "kotlin"
  library = "jvm-retrofit2"
  // As an encoded URI and not as a file: the generator resolves references against the
  // location of the spec and refuses a path with a space in it, which the CI workspace has
  inputs.file(preparedSpec)
    .withPropertyName("preparedSpec")
    .withPathSensitivity(PathSensitivity.NONE)
  remoteInputSpec = preparedSpec.map { it.asFile.toURI().toASCIIString() }
  outputDir = into
  packageName = basePackage
  apiPackage = "$basePackage.api"
  modelPackage = "$basePackage.model"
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
  schemaMappings = unionTypes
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
  sourceSets["main"].java.srcDir(generatedEditorialApi.get().dir("src/main/kotlin").asFile)
  sourceSets["main"].java.srcDir(generatedAuthApi.get().dir("src/main/kotlin").asFile)
}

tasks.named("preBuild") { dependsOn(generateDeviceApi, generateEditorialApi, generateAuthApi) }

dependencies {
  implementation(projects.environmentInfo)

  api(libs.retrofit)
  api(libs.okhttp)
  api(libs.retrofit.gson.converter)

  testImplementation(libs.okhttp.mockwebserver)
}
