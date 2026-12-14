package openapi

/**
 * What the pre-pass changes in a vendored OpenAPI spec before code is generated from it.
 *
 * @param pathPrefix common prefix of every route; the path segment after it names the
 *   generated interface (`/android/v1/apps/{package_name}` gives `AppsApi`).
 * @param operationIdMarker the part of a FastAPI operation id where the route starts; what
 *   comes before its last occurrence is the method name (`_get_home_android_v1_home_get`
 *   gives `getHome`).
 * @param unions `Schema.property` of each discriminated union, and the hand-written type that
 *   reads it. The generator's own union wrapper throws on a type it does not know.
 * @param int64Properties stop-gap: integer properties (`property` or `Schema.property`) that
 *   the spec should declare as int64 and does not.
 * @param undeclaredQueryParameters stop-gap: per GET route, `name:type` query parameters the
 *   service reads and the spec does not declare.
 * @param droppedHeaders header parameters left out of the generated methods.
 */
class LensConfig(
  val pathPrefix: String,
  val operationIdMarker: String,
  val unions: Map<String, String> = emptyMap(),
  val int64Properties: Set<String> = emptySet(),
  val undeclaredQueryParameters: Map<String, List<String>> = emptyMap(),
  val droppedHeaders: Set<String> = emptySet(),
)

class OpenApiLensException(message: String) : RuntimeException(message)

/**
 * Rewrites a parsed OpenAPI 3.1 document in place so that the generated client is one this
 * codebase can use. The vendored spec stays byte-identical to the backend's; every local
 * adjustment is here, where it can be read and deleted.
 *
 * - Routes get short method names and a tag per resource.
 * - Error responses are dropped: failures are RFC 9457 problems, read by `ProblemMapper`.
 * - `anyOf [T, null]` becomes `T`, and response schemas lose `required`: Gson ignores Kotlin
 *   null-safety, so every response property is generated nullable and a missing field costs
 *   a field, not the response. Request schemas keep `required`.
 * - `default` and `const` are dropped, so the client never sends a value it did not choose
 *   and a discriminator reads as plain text.
 * - Each discriminated union is replaced by a reference to a hand-written type.
 * - The stop-gaps fail the build once the spec declares what they patch, so they get removed.
 *
 * What it cannot turn into safe code stops the build with the place in the spec: a union
 * nobody mapped, a list of enum values in a response, a parameter declared where it does not
 * look.
 */
object OpenApiLens {

  private const val SCHEMA_REF = "#/components/schemas/"
  private val HTTP_METHODS = setOf("get", "put", "post", "delete", "patch", "head", "options")

  // Keys whose value maps names (of properties, schemas, routes...) to objects. The names in
  // them are not schema keywords, even when one is called `default` or `required`
  private val NAME_MAPS = setOf("properties", "schemas", "paths", "responses", "content", "mapping")
  private val OPAQUE = setOf("example", "examples")

  fun apply(spec: MutableMap<String, Any?>, config: LensConfig) {
    val paths = spec.child("paths")
    val schemas = spec.child("components").child("schemas")
    failOnUnreadParameters(paths)

    val requestSchemas = reachable(requestBodies(paths), schemas)
    val errorOnlySchemas = stripErrorResponses(paths, schemas)
    errorOnlySchemas.forEach(schemas::remove)

    hoistUnions(schemas, config.unions)
    renameOperations(paths, config)
    dropHeaders(paths, config.droppedHeaders)
    addUndeclaredQueryParameters(paths, config.undeclaredQueryParameters)

    simplify(spec, parentKey = null)
    schemas.forEach { (name, schema) ->
      if (name !in requestSchemas) dropRequired(schema, parentKey = null)
    }
    widenToInt64(schemas, config.int64Properties)

    failOnUnion(spec, pointer = "#", parentKey = null)
    schemas.forEach { (name, schema) ->
      if (name !in requestSchemas) {
        failOnEnumList(schema, "#/components/schemas/$name", parentKey = null, schemas)
      }
    }
  }

  // --- routes ---

  private fun operations(paths: Map<String, Any?>): List<Triple<String, String, MutableMap<String, Any?>>> =
    paths.flatMap { (path, item) ->
      item.asObject().filterKeys { it in HTTP_METHODS }
        .map { (method, operation) -> Triple(path, method, operation.asObject()) }
    }

  private fun renameOperations(paths: Map<String, Any?>, config: LensConfig) {
    val seen = mutableMapOf<String, String>()
    operations(paths).forEach { (path, method, operation) ->
      val route = "${method.uppercase()} $path"
      if (!path.startsWith(config.pathPrefix)) {
        throw OpenApiLensException("$route is outside the prefix ${config.pathPrefix}")
      }
      val id = (operation["operationId"] as? String).orEmpty().trimStart('_')
      // The last one: the name itself may hold the marker, as `list_editorials` does when
      // the route starts at `_editorials`
      val cut = id.lastIndexOf(config.operationIdMarker)
      if (cut <= 0) {
        throw OpenApiLensException(
          "$route: operation id '$id' does not contain '${config.operationIdMarker}'"
        )
      }
      val name = id.substring(0, cut)
      seen.put(name, route)?.let { other ->
        throw OpenApiLensException("$route and $other would both be named '$name'")
      }
      operation["operationId"] = name
      operation["tags"] = mutableListOf(path.removePrefix(config.pathPrefix).substringBefore('/'))
    }
  }

  /** Parameters are read on each method, inline. Anywhere else they would be missed. */
  private fun failOnUnreadParameters(paths: Map<String, Any?>) {
    paths.forEach { (path, item) ->
      if (item.asObject().containsKey("parameters")) {
        throw OpenApiLensException(
          "$path declares parameters for all its methods, which the pre-pass does not read"
        )
      }
    }
    operations(paths).forEach { (path, method, operation) ->
      val byReference = (operation["parameters"] as? List<*>).orEmpty()
        .any { it.asObject().containsKey("\$ref") }
      if (byReference) {
        throw OpenApiLensException(
          "${method.uppercase()} $path takes a parameter by reference, which the pre-pass " +
            "does not read"
        )
      }
    }
  }

  private fun requestBodies(paths: Map<String, Any?>): List<Any?> =
    operations(paths).mapNotNull { (_, _, operation) -> operation["requestBody"] }

  /** Drops every non-2xx response, and returns the schemas that only those responses used. */
  private fun stripErrorResponses(
    paths: Map<String, Any?>,
    schemas: Map<String, Any?>,
  ): Set<String> {
    val errors = mutableListOf<Any?>()
    operations(paths).forEach { (_, _, operation) ->
      val responses = operation["responses"] as? MutableMap<*, *> ?: return@forEach
      responses.keys.filter { !it.toString().startsWith("2") }
        .forEach { errors += responses.remove(it) }
    }
    return reachable(errors, schemas) - reachable(listOf(paths), schemas)
  }

  private fun dropHeaders(paths: Map<String, Any?>, dropped: Set<String>) {
    operations(paths).forEach { (_, _, operation) ->
      (operation["parameters"] as? MutableList<*>)?.removeAll { parameter ->
        val p = parameter.asObject()
        p["in"] == "header" && p["name"].toString().lowercase() in dropped
      }
    }
  }

  private fun addUndeclaredQueryParameters(
    paths: Map<String, Any?>,
    undeclared: Map<String, List<String>>,
  ) {
    undeclared.forEach { (path, parameters) ->
      val operation = (paths[path] as? Map<*, *>)?.get("get") as? MutableMap<String, Any?>
        ?: throw OpenApiLensException("Undeclared query parameters: no GET $path in the spec")
      @Suppress("UNCHECKED_CAST")
      val declared = operation.getOrPut("parameters") { mutableListOf<Any?>() }
        as MutableList<Any?>
      parameters.forEach { entry ->
        val name = entry.substringBefore(':')
        val type = entry.substringAfter(':', missingDelimiterValue = "string")
        if (declared.any { it.asObject()["name"] == name }) {
          throw OpenApiLensException(
            "GET $path now declares '$name': remove it from the undeclared query parameters"
          )
        }
        declared += mutableMapOf<String, Any?>(
          "name" to name,
          "in" to "query",
          "required" to false,
          "schema" to mutableMapOf<String, Any?>("type" to type),
        )
      }
    }
  }

  // --- schemas ---

  private fun hoistUnions(schemas: MutableMap<String, Any?>, unions: Map<String, String>) {
    unions.forEach { (location, typeName) ->
      val schemaName = location.substringBefore('.')
      val propertyName = location.substringAfter('.')
      val property = (schemas[schemaName] as? Map<*, *>)
        ?.let { it["properties"] as? Map<*, *> }
        ?.get(propertyName) as? MutableMap<String, Any?>
        ?: throw OpenApiLensException("Union $location is not in the spec")
      val reference = mutableMapOf<String, Any?>("\$ref" to SCHEMA_REF + typeName)
      val items = property["items"] as? Map<*, *>
      when {
        items?.containsKey("oneOf") == true -> property["items"] = reference
        property.containsKey("oneOf") -> {
          property.clear()
          property.putAll(reference)
        }

        else -> throw OpenApiLensException("$location is not a union any more")
      }
      // A placeholder for the reference to resolve; the generator maps it to the hand-written
      // type and generates nothing for it. It needs a property: an object without any is
      // generated as `Any`, whatever it is mapped to
      schemas[typeName] = mutableMapOf<String, Any?>(
        "type" to "object",
        "properties" to mutableMapOf("type" to mutableMapOf("type" to "string")),
      )
    }
  }

  /** `anyOf [T, null]` becomes `T`; `default` and `const` go. Children first. */
  private fun simplify(node: Any?, parentKey: String?) {
    when (node) {
      is List<*> -> node.forEach { simplify(it, parentKey = null) }
      is MutableMap<*, *> -> {
        @Suppress("UNCHECKED_CAST")
        val map = node as MutableMap<String, Any?>
        map.forEach { (key, value) -> if (key !in OPAQUE) simplify(value, parentKey = key) }
        if (parentKey in NAME_MAPS) return
        map.remove("default")
        map.remove("const")
        val options = map["anyOf"] as? List<*> ?: return
        val nonNull = options.filterNot { it.asObject()["type"] == "null" }
        if (options.size != 2 || nonNull.size != 1) return
        val other = nonNull.single().asObject()
        map.remove("anyOf")
        if (other.containsKey("\$ref")) {
          // A reference takes no siblings
          map.clear()
        }
        map.putAll(other)
      }
    }
  }

  private fun dropRequired(node: Any?, parentKey: String?) {
    when (node) {
      is List<*> -> node.forEach { dropRequired(it, parentKey = null) }
      is MutableMap<*, *> -> {
        @Suppress("UNCHECKED_CAST")
        val map = node as MutableMap<String, Any?>
        if (parentKey !in NAME_MAPS && map["required"] is List<*>) map.remove("required")
        map.forEach { (key, value) -> if (key !in OPAQUE) dropRequired(value, parentKey = key) }
      }
    }
  }

  private fun widenToInt64(schemas: Map<String, Any?>, int64Properties: Set<String>) {
    val used = mutableSetOf<String>()
    schemas.forEach { (schemaName, schema) ->
      val properties = (schema as? Map<*, *>)?.get("properties") as? Map<*, *> ?: return@forEach
      properties.forEach { (propertyName, property) ->
        val entry = listOf("$schemaName.$propertyName", "$propertyName")
          .firstOrNull { it in int64Properties } ?: return@forEach
        val p = property.asObject()
        if (p["type"] != "integer") return@forEach
        if (p["format"] == "int64") {
          throw OpenApiLensException(
            "$schemaName.$propertyName is int64 in the spec now: remove '$entry' from the " +
              "int64 properties"
          )
        }
        p["format"] = "int64"
        used += entry
      }
    }
    (int64Properties - used).takeIf { it.isNotEmpty() }?.let {
      throw OpenApiLensException("int64 properties that match no integer in the spec: $it")
    }
  }

  private fun failOnUnion(node: Any?, pointer: String, parentKey: String?) {
    when (node) {
      is List<*> -> node.forEachIndexed { i, child -> failOnUnion(child, "$pointer/$i", null) }
      is Map<*, *> -> {
        if (parentKey !in NAME_MAPS) {
          listOf("oneOf", "anyOf", "allOf").firstOrNull(node::containsKey)?.let {
            throw OpenApiLensException(
              "$pointer has a '$it' the pre-pass does not know. Map it to a hand-written " +
                "type in the unions, or teach the pre-pass to simplify it."
            )
          }
        }
        node.forEach { (key, value) ->
          if (key !in OPAQUE) failOnUnion(value, "$pointer/$key", key.toString())
        }
      }
    }
  }

  /**
   * An enum value this build does not know reads as null. Alone in a property that is fine,
   * every property being nullable; in a list it would be a null among elements typed as
   * never null.
   */
  private fun failOnEnumList(
    node: Any?,
    pointer: String,
    parentKey: String?,
    schemas: Map<String, Any?>,
  ) {
    when (node) {
      is List<*> -> node.forEachIndexed { i, child ->
        failOnEnumList(child, "$pointer/$i", null, schemas)
      }

      is Map<*, *> -> {
        if (parentKey !in NAME_MAPS) {
          val items = node["items"].asObject()
          val reference = (items["\$ref"] as? String)?.removePrefix(SCHEMA_REF)
          val enum = when {
            items.containsKey("enum") -> "its own"
            schemas[reference].asObject().containsKey("enum") -> reference
            else -> null
          }
          if (enum != null) {
            throw OpenApiLensException(
              "$pointer is a list of the enum $enum: a value this build does not know would " +
                "read as a null in the list. Read the list by hand, or ask for another shape."
            )
          }
        }
        node.forEach { (key, value) ->
          if (key !in OPAQUE) failOnEnumList(value, "$pointer/$key", key.toString(), schemas)
        }
      }
    }
  }

  // --- references ---

  /** Names of the schemas referenced from [roots], directly or through other schemas. */
  private fun reachable(roots: List<Any?>, schemas: Map<String, Any?>): Set<String> {
    val found = mutableSetOf<String>()
    val pending = ArrayDeque(roots)
    while (pending.isNotEmpty()) {
      references(pending.removeFirst()).forEach { name ->
        if (found.add(name)) pending += schemas[name]
      }
    }
    return found
  }

  private fun references(node: Any?): List<String> = when (node) {
    is List<*> -> node.flatMap(::references)
    is Map<*, *> -> node.flatMap { (key, value) ->
      if (key == "\$ref" && value is String && value.startsWith(SCHEMA_REF)) {
        listOf(value.removePrefix(SCHEMA_REF))
      } else {
        references(value)
      }
    }

    else -> emptyList()
  }

  @Suppress("UNCHECKED_CAST")
  private fun Any?.asObject(): MutableMap<String, Any?> =
    this as? MutableMap<String, Any?> ?: mutableMapOf()

  private fun MutableMap<String, Any?>.child(key: String): MutableMap<String, Any?> =
    this[key].asObject().also {
      if (this[key] == null) throw OpenApiLensException("The spec has no '$key'")
    }
}
