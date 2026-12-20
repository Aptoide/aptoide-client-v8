package openapi

import groovy.json.JsonOutput
import groovy.json.JsonSlurper
import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.MapProperty
import org.gradle.api.provider.Property
import org.gradle.api.provider.SetProperty
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputFile
import org.gradle.api.tasks.OutputFile
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import org.gradle.work.DisableCachingByDefault

/**
 * Writes the copy of a vendored OpenAPI spec that code is generated from. See [OpenApiLens]
 * for what changes and why; the vendored file itself is never edited.
 */
@DisableCachingByDefault(because = "Rewriting one small file is quicker than a cache round trip")
abstract class PrepareOpenApiSpecTask : DefaultTask() {

  @get:InputFile
  @get:PathSensitive(PathSensitivity.NONE)
  abstract val spec: RegularFileProperty

  @get:Input
  abstract val pathPrefix: Property<String>

  @get:Input
  abstract val operationIdMarker: Property<String>

  @get:Input
  abstract val unions: MapProperty<String, String>

  @get:Input
  abstract val int64Properties: SetProperty<String>

  @get:Input
  abstract val undeclaredQueryParameters: MapProperty<String, List<String>>

  @get:Input
  abstract val droppedHeaders: SetProperty<String>

  @get:Input
  abstract val droppedPaths: SetProperty<String>

  @get:Input
  abstract val responseUnions: MapProperty<String, String>

  @get:Input
  abstract val bearerSchemes: MapProperty<String, String>

  @get:OutputFile
  abstract val output: RegularFileProperty

  @TaskAction
  fun prepare() {
    val source = spec.get().asFile
    @Suppress("UNCHECKED_CAST")
    val document = JsonSlurper().parse(source) as MutableMap<String, Any?>
    try {
      OpenApiLens.apply(
        spec = document,
        config = LensConfig(
          pathPrefix = pathPrefix.get(),
          operationIdMarker = operationIdMarker.get(),
          unions = unions.get(),
          int64Properties = int64Properties.get(),
          undeclaredQueryParameters = undeclaredQueryParameters.get(),
          droppedHeaders = droppedHeaders.get().map(String::lowercase).toSet(),
          droppedPaths = droppedPaths.get(),
          responseUnions = responseUnions.get(),
          bearerSchemes = bearerSchemes.get(),
        ),
      )
    } catch (e: OpenApiLensException) {
      throw GradleException("${source.name}: ${e.message}", e)
    }
    output.get().asFile.apply {
      parentFile.mkdirs()
      writeText(JsonOutput.prettyPrint(JsonOutput.toJson(document)))
    }
  }
}
