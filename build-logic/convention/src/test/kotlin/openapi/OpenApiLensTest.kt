package openapi

import groovy.json.JsonSlurper
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * The pre-pass on a small spec in the shape FastAPI exports: every rule it applies, and every
 * case where it must stop the build instead of writing a spec that generates the wrong code.
 */
internal class OpenApiLensTest {

  private val config = LensConfig(pathPrefix = "/api/v1/", operationIdMarker = "_api_v1_")

  /** A service of accounts: a route of keys nobody calls, a two-typed answer, a bearer. */
  private val account = LensConfig(
    pathPrefix = "/",
    operationIdMarker = "_user_",
    droppedPaths = setOf("/.well-known/keys.json"),
    responseUnions = mapOf("POST /user/authorize" to "SignInAnswer"),
    bearerSchemes = mapOf("HTTPBearer" to "authorization"),
  )

  @Test
  fun `A route gets a short name and the tag of its resource`() {
    val spec = lensed()

    assertEquals("list_things", spec.at("paths", "/api/v1/things", "get", "operationId"))
    assertEquals(listOf("things"), spec.at("paths", "/api/v1/things", "get", "tags"))
    assertEquals("put_thing", spec.at("paths", "/api/v1/things/{id}", "put", "operationId"))
    assertEquals(listOf("things"), spec.at("paths", "/api/v1/things/{id}", "put", "tags"))
  }

  @Test
  fun `A route named after its own resource keeps its whole name`() {
    // A service at the root of its host: the resource is all there is to mark where the
    // route starts, and it is also in the name of the operation that lists it
    val rooted = SPEC.replace("/api/v1/", "/").replace("_api_v1_things", "_things")
    val spec = lensed(
      rooted,
      config = unionsMapped(LensConfig(pathPrefix = "/", operationIdMarker = "_things")),
    )

    assertEquals("list_things", spec.at("paths", "/things", "get", "operationId"))
    assertEquals(listOf("things"), spec.at("paths", "/things", "get", "tags"))
    assertEquals("put_thing", spec.at("paths", "/things/{id}", "put", "operationId"))
    assertEquals(listOf("things"), spec.at("paths", "/things/{id}", "put", "tags"))
  }

  @Test
  fun `A route outside the prefix stops the build`() {
    val failure = fails(config = LensConfig(pathPrefix = "/api/v2/", operationIdMarker = "_api_v1_"))

    assertTrue(failure.contains("outside the prefix"), failure)
  }

  @Test
  fun `An operation id without the marker stops the build`() {
    val failure = fails(config = LensConfig(pathPrefix = "/api/v1/", operationIdMarker = "_other_"))

    assertTrue(failure.contains("does not contain '_other_'"), failure)
  }

  @Test
  fun `Two routes that would share a name stop the build`() {
    val failure = fails(SPEC.replace("_put_thing_api_v1_", "_list_things_api_v1_"))

    assertTrue(failure.contains("would both be named 'list_things'"), failure)
  }

  @Test
  fun `Error responses go, with the schemas only they used`() {
    val spec = lensed()

    assertEquals(setOf("200"), spec.map("paths", "/api/v1/things", "get", "responses").keys)
    assertFalse(spec.schemas().containsKey("HTTPValidationError"))
    assertFalse(spec.schemas().containsKey("ValidationError"))
  }

  @Test
  fun `A schema an error response shares with a success response stays`() {
    val shared = SPEC.replace(
      """"422":{""",
      """"404":{"content":{"application/json":{"schema":{"${'$'}ref":"#/components/schemas/Thing"}}}},"422":{""",
    )
    val spec = lensed(shared)

    assertEquals(setOf("200"), spec.map("paths", "/api/v1/things", "get", "responses").keys)
    assertTrue(spec.schemas().containsKey("Thing"))
    assertTrue(spec.schemas().containsKey("Owner"), "and so does what it refers to")
    assertFalse(spec.schemas().containsKey("HTTPValidationError"))
  }

  @Test
  fun `An optional value is its type, without the null alternative`() {
    val spec = lensed()

    assertEquals(
      mapOf("type" to "string", "title" to "Next"),
      spec.at("components", "schemas", "ThingsResponse", "properties", "next_cursor"),
    )
    assertEquals(
      mapOf("\$ref" to "#/components/schemas/Owner"),
      spec.at("components", "schemas", "Thing", "properties", "owner"),
    )
    assertEquals(
      mapOf("\$ref" to "#/components/schemas/Sort"),
      spec.parameter("/api/v1/things", "sort")["schema"],
    )
  }

  @Test
  fun `A response schema loses required and a request schema keeps it`() {
    val spec = lensed()

    assertFalse(spec.map("components", "schemas", "Thing").containsKey("required"))
    assertFalse(spec.map("components", "schemas", "ThingsResponse").containsKey("required"))
    assertEquals(listOf("name"), spec.at("components", "schemas", "ThingRequest", "required"))
    assertEquals(listOf("level"), spec.at("components", "schemas", "RequestDetail", "required"))
  }

  @Test
  fun `A required path parameter stays required`() {
    val spec = lensed()

    assertEquals(true, spec.parameter("/api/v1/things/{id}", "id", method = "put")["required"])
  }

  @Test
  fun `Defaults and constants go, from schemas and parameters alike`() {
    val spec = lensed()

    assertEquals(
      mapOf("type" to "string"),
      spec.at("components", "schemas", "Thing", "properties", "kind"),
    )
    assertEquals(mapOf("type" to "integer"), spec.parameter("/api/v1/things", "limit")["schema"])
    assertEquals(
      mapOf("type" to "integer"),
      spec.at("components", "schemas", "RequestDetail", "properties", "level"),
    )
  }

  @Test
  fun `A property that is named like a keyword is a property`() {
    val properties = lensed().map("components", "schemas", "Thing", "properties")

    assertEquals(mapOf("type" to "string"), properties["default"])
    assertEquals(mapOf("type" to "boolean"), properties["required"])
    assertEquals(mapOf("type" to "string"), properties["const"])
  }

  @Test
  fun `A mapped union becomes a reference to its hand-written type`() {
    val spec = lensed(
      config = config.with(unions = mapOf("Thing.shape" to "Shape", "Thing.shapes" to "Shape")),
    )

    val shape = mapOf("\$ref" to "#/components/schemas/Shape")
    assertEquals(shape, spec.at("components", "schemas", "Thing", "properties", "shape"))
    assertEquals(shape, spec.at("components", "schemas", "Thing", "properties", "shapes", "items"))
    assertEquals("array", spec.at("components", "schemas", "Thing", "properties", "shapes", "type"))
    assertTrue(spec.schemas().containsKey("Shape"))
    assertTrue(spec.schemas().containsKey("Circle"), "the members are still generated")
  }

  @Test
  fun `A union nobody mapped stops the build, saying where it is`() {
    val failure = fails(config = config.with(unions = mapOf("Thing.shape" to "Shape")))

    assertTrue(failure.contains("#/components/schemas/Thing/properties/shapes/items"), failure)
    assertTrue(failure.contains("oneOf"), failure)
  }

  @Test
  fun `A union mapping that matches nothing stops the build`() {
    val missing = fails(config = unionsMapped(extra = mapOf("Thing.nope" to "Nope")))
    val notAUnion = fails(config = unionsMapped(extra = mapOf("Thing.id" to "Id")))

    assertTrue(missing.contains("Union Thing.nope is not in the spec"), missing)
    assertTrue(notAUnion.contains("Thing.id is not a union any more"), notAUnion)
  }

  @Test
  fun `A listed counter is widened to int64, by name or by schema and name`() {
    val spec = lensed(
      config = unionsMapped().with(int64Properties = setOf("count", "Thing.size")),
    )

    assertEquals(
      mapOf("type" to "integer", "format" to "int64"),
      spec.at("components", "schemas", "Thing", "properties", "count"),
    )
    assertEquals(
      mapOf("type" to "integer", "format" to "int64"),
      spec.at("components", "schemas", "Thing", "properties", "size"),
    )
    assertEquals(
      mapOf("type" to "integer"),
      spec.at("components", "schemas", "Owner", "properties", "size"),
      "the same name in another schema is left alone",
    )
  }

  @Test
  fun `An int64 stop-gap the spec no longer needs, or never matched, stops the build`() {
    val alreadyWide = fails(
      SPEC.replace(""""count":{"type":"integer"}""", """"count":{"type":"integer","format":"int64"}"""),
      unionsMapped().with(int64Properties = setOf("count")),
    )
    val matchesNothing = fails(config = unionsMapped().with(int64Properties = setOf("clicks")))
    val notAnInteger = fails(config = unionsMapped().with(int64Properties = setOf("Thing.id")))

    assertTrue(alreadyWide.contains("Thing.count is int64 in the spec now"), alreadyWide)
    assertTrue(matchesNothing.contains("match no integer in the spec: [clicks]"), matchesNothing)
    assertTrue(notAnInteger.contains("match no integer in the spec: [Thing.id]"), notAnInteger)
  }

  @Test
  fun `An undeclared query parameter is added as optional`() {
    val spec = lensed(
      config = unionsMapped().with(
        undeclaredQueryParameters = mapOf("/api/v1/things" to listOf("refresh:integer", "tag")),
      ),
    )

    assertEquals(
      mapOf(
        "name" to "refresh",
        "in" to "query",
        "required" to false,
        "schema" to mapOf("type" to "integer"),
      ),
      spec.parameter("/api/v1/things", "refresh"),
    )
    assertEquals(mapOf("type" to "string"), spec.parameter("/api/v1/things", "tag")["schema"])
  }

  @Test
  fun `A query stop-gap the spec no longer needs, or for a route it lacks, stops the build`() {
    val declared = fails(
      config = unionsMapped().with(
        undeclaredQueryParameters = mapOf("/api/v1/things" to listOf("limit:integer")),
      ),
    )
    val noRoute = fails(
      config = unionsMapped().with(
        undeclaredQueryParameters = mapOf("/api/v1/nothing" to listOf("refresh:integer")),
      ),
    )

    assertTrue(declared.contains("now declares 'limit'"), declared)
    assertTrue(noRoute.contains("no GET /api/v1/nothing"), noRoute)
  }

  @Test
  fun `A dropped header leaves the route, whatever its case, and other parameters stay`() {
    val spec = lensed(config = unionsMapped().with(droppedHeaders = setOf("x-variant")))

    val names = spec.list("paths", "/api/v1/things", "get", "parameters")
      .map { (it as Map<*, *>)["name"] }
    assertEquals(listOf("limit", "sort"), names)
  }

  @Test
  fun `A header that is not dropped stays`() {
    val names = lensed().list("paths", "/api/v1/things", "get", "parameters")
      .map { (it as Map<*, *>)["name"] }

    assertEquals(listOf("limit", "sort", "X-Variant"), names)
  }

  @Test
  fun `A parameter the pre-pass would not see stops the build`() {
    val onThePath = fails(
      SPEC.replace(
        """"/api/v1/things":{"get":{""",
        """"/api/v1/things":{"parameters":[{"name":"X-Variant","in":"header"}],"get":{""",
      )
    )
    val byReference = fails(
      SPEC.replace(
        """{"name":"limit","in":"query","required":false,"schema":{"type":"integer","default":25}}""",
        """{"${'$'}ref":"#/components/parameters/Limit"}""",
      )
    )

    assertTrue(onThePath.contains("/api/v1/things declares parameters for all its methods"), onThePath)
    assertTrue(byReference.contains("GET /api/v1/things takes a parameter by reference"), byReference)
  }

  @Test
  fun `A list of enum values in a response stops the build`() {
    // An unknown value would read as a null inside a list typed as holding none
    val failure = fails(
      SPEC.replace(
        """"id":{"type":"string"},""",
        """"id":{"type":"string"},"sorts":{"type":"array","items":{"${'$'}ref":"#/components/schemas/Sort"}},""",
      )
    )

    assertTrue(failure.contains("#/components/schemas/Thing/properties/sorts"), failure)
    assertTrue(failure.contains("list of the enum Sort"), failure)
  }

  @Test
  fun `A list of enum values in a request is fine`() {
    val spec = lensed(
      SPEC.replace(
        """"name":{"type":"string"},""",
        """"name":{"type":"string"},"sorts":{"type":"array","items":{"${'$'}ref":"#/components/schemas/Sort"}},""",
      )
    )

    assertTrue(spec.map("components", "schemas", "ThingRequest", "properties").containsKey("sorts"))
  }

  @Test
  fun `A dropped path leaves the spec, with the schemas only it used`() {
    val spec = lensed(ACCOUNT_SPEC, account)

    assertFalse(spec.map("paths").containsKey("/.well-known/keys.json"))
    assertFalse(spec.schemas().containsKey("KeySet"))
    assertFalse(spec.schemas().containsKey("Key"))
    assertTrue(spec.schemas().containsKey("Profile"), "what another route answers stays")
  }

  @Test
  fun `A dropped path is never named, so its operation id may lack the marker`() {
    // Without the drop, the route of the keys stops the build: its id has no `_user_`
    val failure = fails(ACCOUNT_SPEC, account.with(droppedPaths = emptySet()))

    assertTrue(failure.contains("does not contain '_user_'"), failure)
  }

  @Test
  fun `A dropped path the spec does not have stops the build`() {
    val failure = fails(ACCOUNT_SPEC, account.with(droppedPaths = setOf("/nowhere")))

    assertTrue(failure.contains("Dropped path /nowhere is not in the spec"), failure)
  }

  @Test
  fun `An answer that is one of several types becomes a reference to its hand-written type`() {
    val spec = lensed(ACCOUNT_SPEC, account)

    assertEquals(
      mapOf("\$ref" to "#/components/schemas/SignInAnswer"),
      spec.at(
        "paths", "/user/authorize", "post", "responses", "200", "content", "application/json",
        "schema",
      ),
    )
    assertTrue(spec.schemas().containsKey("SignInAnswer"))
    assertTrue(spec.schemas().containsKey("CodeAnswer"), "the members are still generated")
    assertTrue(spec.schemas().containsKey("TokenAnswer"), "the members are still generated")
  }

  @Test
  fun `An answer of several types nobody mapped stops the build, saying where it is`() {
    val failure = fails(ACCOUNT_SPEC, account.with(responseUnions = emptyMap()))

    assertTrue(failure.contains("/paths//user/authorize/post/responses/200"), failure)
    assertTrue(failure.contains("anyOf"), failure)
  }

  @Test
  fun `An answer mapping for a route the spec lacks, or an answer of one type, stops the build`() {
    val noRoute = fails(
      ACCOUNT_SPEC,
      account.with(responseUnions = account.responseUnions + ("GET /user/nobody" to "Nobody")),
    )
    val oneType = fails(
      ACCOUNT_SPEC,
      account.with(responseUnions = account.responseUnions + ("GET /user/me" to "Me")),
    )

    assertTrue(noRoute.contains("no GET /user/nobody in the spec"), noRoute)
    assertTrue(oneType.contains("GET /user/me does not answer one of several types"), oneType)
  }

  @Test
  fun `A bearer requirement becomes a required authorization header, on that route alone`() {
    val spec = lensed(ACCOUNT_SPEC, account)

    assertEquals(
      mapOf(
        "name" to "authorization",
        "in" to "header",
        "required" to true,
        "schema" to mapOf("type" to "string"),
      ),
      spec.parameter("/user/me", "authorization"),
    )
    assertFalse(spec.map("paths", "/user/me", "get").containsKey("security"))
    assertFalse(spec.map("components").containsKey("securitySchemes"))
    val open = spec.list("paths", "/user/authorize", "post", "parameters")
      .map { (it as Map<*, *>)["name"] }
    assertEquals(listOf("type"), open)
  }

  @Test
  fun `A bearer mapping for a scheme the spec lacks, or that no route asks for, stops the build`() {
    val noScheme = fails(
      ACCOUNT_SPEC,
      account.with(bearerSchemes = account.bearerSchemes + ("Other" to "authorization")),
    )
    val unused = fails(
      ACCOUNT_SPEC.replace(""","security":[{"HTTPBearer":[]}]""", ""),
      account,
    )

    assertTrue(noScheme.contains("Bearer scheme Other is not in the spec"), noScheme)
    assertTrue(unused.contains("No route asks for the bearer scheme HTTPBearer"), unused)
  }

  @Test
  fun `A route that declares the header itself stops the build`() {
    val failure = fails(
      ACCOUNT_SPEC.replace(
        """"operationId":"get_me_user_me_get",""",
        """"operationId":"get_me_user_me_get","parameters":[{"name":"Authorization","in":"header","required":false,"schema":{"type":"string"}}],""",
      ),
      account,
    )

    assertTrue(failure.contains("GET /user/me already declares the header 'authorization'"), failure)
  }

  @Test
  fun `A security requirement nobody mapped stops the build`() {
    val failure = fails(ACCOUNT_SPEC, account.with(bearerSchemes = emptyMap()))

    assertTrue(failure.contains("GET /user/me asks for HTTPBearer"), failure)
  }

  @Test
  fun `Security asked of every route at once stops the build`() {
    val everywhere = ACCOUNT_SPEC.replaceFirst(
      """{"openapi":"3.1.0",""",
      """{"openapi":"3.1.0","security":[{"HTTPBearer":[]}],""",
    )

    val failure = fails(everywhere, account)

    assertTrue(failure.contains("asks for security on every route"), failure)
  }

  @Test
  fun `An answer that is one of several types is read whichever way the spec says so`() {
    val oneOf = ACCOUNT_SPEC.replace(""""anyOf":[{""", """"oneOf":[{""")
    check(oneOf != ACCOUNT_SPEC) { "the spec of the test no longer says anyOf" }

    val spec = lensed(oneOf, account)

    assertEquals(
      mapOf("\$ref" to "#/components/schemas/SignInAnswer"),
      spec.at(
        "paths", "/user/authorize", "post", "responses", "200", "content", "application/json",
        "schema",
      ),
    )
  }

  @Test
  fun `An answer named as a type the spec already has stops the build`() {
    val failure = fails(
      ACCOUNT_SPEC,
      account.with(responseUnions = mapOf("POST /user/authorize" to "Profile")),
    )

    assertTrue(failure.contains("already has a type called Profile"), failure)
  }

  // --- helpers ---

  private fun unionsMapped(extra: Map<String, String> = emptyMap()) = unionsMapped(config, extra)

  private fun unionsMapped(config: LensConfig, extra: Map<String, String> = emptyMap()) =
    config.with(unions = mapOf("Thing.shape" to "Shape", "Thing.shapes" to "Shape") + extra)

  private fun LensConfig.with(
    unions: Map<String, String> = this.unions,
    int64Properties: Set<String> = this.int64Properties,
    undeclaredQueryParameters: Map<String, List<String>> = this.undeclaredQueryParameters,
    droppedHeaders: Set<String> = this.droppedHeaders,
    droppedPaths: Set<String> = this.droppedPaths,
    responseUnions: Map<String, String> = this.responseUnions,
    bearerSchemes: Map<String, String> = this.bearerSchemes,
  ) = LensConfig(
    pathPrefix = pathPrefix,
    operationIdMarker = operationIdMarker,
    unions = unions,
    int64Properties = int64Properties,
    undeclaredQueryParameters = undeclaredQueryParameters,
    droppedHeaders = droppedHeaders,
    droppedPaths = droppedPaths,
    responseUnions = responseUnions,
    bearerSchemes = bearerSchemes,
  )

  /** The spec after the pre-pass. Unions are mapped unless the test is about them. */
  private fun lensed(
    json: String = SPEC,
    config: LensConfig = unionsMapped(),
  ): MutableMap<String, Any?> = parse(json).also { OpenApiLens.apply(it, config) }

  private fun fails(json: String = SPEC, config: LensConfig = unionsMapped()): String =
    assertThrows(OpenApiLensException::class.java) {
      OpenApiLens.apply(parse(json), config)
    }.message.orEmpty()

  @Suppress("UNCHECKED_CAST")
  private fun parse(json: String) = JsonSlurper().parseText(json) as MutableMap<String, Any?>

  private fun Map<String, Any?>.at(vararg path: String): Any? =
    path.fold(this as Any?) { node, key -> (node as Map<*, *>)[key] }

  @Suppress("UNCHECKED_CAST")
  private fun Map<String, Any?>.map(vararg path: String) = at(*path) as Map<String, Any?>

  private fun Map<String, Any?>.list(vararg path: String) = at(*path) as List<*>

  private fun Map<String, Any?>.schemas() = map("components", "schemas")

  @Suppress("UNCHECKED_CAST")
  private fun Map<String, Any?>.parameter(
    path: String,
    name: String,
    method: String = "get",
  ): Map<String, Any?> = list("paths", path, method, "parameters")
    .map { it as Map<String, Any?> }
    .single { it["name"] == name }

  private companion object {
    private const val UNION =
      """{"oneOf":[{"${'$'}ref":"#/components/schemas/Circle"},{"${'$'}ref":"#/components/schemas/Square"}],"discriminator":{"propertyName":"type","mapping":{"circle":"#/components/schemas/Circle","square":"#/components/schemas/Square"}}}"""

    private val SPEC = """
      {"openapi":"3.1.0","paths":{
        "/api/v1/things":{"get":{
          "operationId":"_list_things_api_v1_things_get",
          "parameters":[
            {"name":"limit","in":"query","required":false,"schema":{"type":"integer","default":25}},
            {"name":"sort","in":"query","required":false,"schema":{"anyOf":[{"${'$'}ref":"#/components/schemas/Sort"},{"type":"null"}],"title":"Sort"}},
            {"name":"X-Variant","in":"header","required":false,"schema":{"anyOf":[{"type":"string"},{"type":"null"}]}}
          ],
          "responses":{
            "200":{"content":{"application/json":{"schema":{"${'$'}ref":"#/components/schemas/ThingsResponse"}}}},
            "422":{"content":{"application/json":{"schema":{"${'$'}ref":"#/components/schemas/HTTPValidationError"}}}}
          }}},
        "/api/v1/things/{id}":{"put":{
          "operationId":"_put_thing_api_v1_things__id__put",
          "parameters":[{"name":"id","in":"path","required":true,"schema":{"type":"string"}}],
          "requestBody":{"content":{"application/json":{"schema":{"${'$'}ref":"#/components/schemas/ThingRequest"}}}},
          "responses":{"200":{"content":{"application/json":{"schema":{"${'$'}ref":"#/components/schemas/Thing"}}}}}
        }}
      },"components":{"schemas":{
        "Sort":{"type":"string","enum":["a","b"]},
        "ThingsResponse":{"type":"object","required":["items"],"properties":{
          "items":{"type":"array","items":{"${'$'}ref":"#/components/schemas/Thing"}},
          "next_cursor":{"anyOf":[{"type":"string"},{"type":"null"}],"title":"Next"}}},
        "Thing":{"type":"object","required":["id","count"],"properties":{
          "id":{"type":"string"},
          "count":{"type":"integer"},
          "size":{"anyOf":[{"type":"integer"},{"type":"null"}]},
          "default":{"type":"string","default":"x"},
          "required":{"type":"boolean"},
          "const":{"type":"string"},
          "kind":{"type":"string","const":"thing","default":"thing"},
          "owner":{"anyOf":[{"${'$'}ref":"#/components/schemas/Owner"},{"type":"null"}],"description":"Who has it"},
          "shape":$UNION,
          "shapes":{"type":"array","items":$UNION}}},
        "Owner":{"type":"object","properties":{"size":{"type":"integer"}}},
        "Circle":{"type":"object","properties":{"type":{"type":"string","const":"circle"}}},
        "Square":{"type":"object","properties":{"type":{"type":"string","const":"square"}}},
        "ThingRequest":{"type":"object","required":["name"],"properties":{
          "name":{"type":"string"},
          "detail":{"anyOf":[{"${'$'}ref":"#/components/schemas/RequestDetail"},{"type":"null"}]}}},
        "RequestDetail":{"type":"object","required":["level"],"properties":{"level":{"type":"integer","default":1}}},
        "HTTPValidationError":{"type":"object","properties":{"detail":{"type":"array","items":{"${'$'}ref":"#/components/schemas/ValidationError"}}}},
        "ValidationError":{"type":"object","properties":{"loc":{"type":"array","items":{"anyOf":[{"type":"string"},{"type":"integer"}]}}}}
      }}}
    """.trimIndent()

    private val ACCOUNT_SPEC = """
      {"openapi":"3.1.0","paths":{
        "/user/authorize":{"post":{
          "operationId":"authorize_user_authorize_post",
          "parameters":[{"name":"type","in":"query","required":true,"schema":{"type":"string"}}],
          "requestBody":{"content":{"application/json":{"schema":{"${'$'}ref":"#/components/schemas/Credentials"}}}},
          "responses":{"200":{"content":{"application/json":{"schema":{"anyOf":[{"${'$'}ref":"#/components/schemas/CodeAnswer"},{"${'$'}ref":"#/components/schemas/TokenAnswer"}],"title":"Response Authorize"}}}}}
        }},
        "/user/me":{"get":{
          "operationId":"get_me_user_me_get",
          "responses":{
            "200":{"content":{"application/json":{"schema":{"${'$'}ref":"#/components/schemas/Profile"}}}},
            "401":{"description":"Missing, invalid, or expired Bearer token"}
          },"security":[{"HTTPBearer":[]}]
        }},
        "/.well-known/keys.json":{"get":{
          "operationId":"_keys__well_known_keys_json_get",
          "responses":{"200":{"content":{"application/json":{"schema":{"${'$'}ref":"#/components/schemas/KeySet"}}}}}
        }}
      },"components":{"schemas":{
        "Credentials":{"type":"object","required":["credential"],"properties":{"credential":{"type":"string"}}},
        "CodeAnswer":{"type":"object","properties":{"type":{"type":"string","default":"CODE"},"state":{"type":"string"}}},
        "TokenAnswer":{"type":"object","properties":{"type":{"type":"string","default":"OAUTH2"},"token":{"type":"string"}}},
        "Profile":{"type":"object","properties":{"email":{"type":"string"}}},
        "KeySet":{"type":"object","properties":{"keys":{"type":"array","items":{"${'$'}ref":"#/components/schemas/Key"}}}},
        "Key":{"type":"object","properties":{"kid":{"type":"string"}}}
      },"securitySchemes":{"HTTPBearer":{"type":"http","scheme":"bearer"}}}}
    """.trimIndent()
  }
}
