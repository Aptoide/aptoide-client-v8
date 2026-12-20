package cm.aptoide.pt.device_api.contract

import cm.aptoide.pt.device_api.auth.generated.api.UserApi
import cm.aptoide.pt.device_api.auth.generated.model.AuthorizeBody
import cm.aptoide.pt.device_api.auth.generated.model.AuthorizeType
import cm.aptoide.pt.device_api.auth.generated.model.ConfirmDeletionBody
import cm.aptoide.pt.device_api.error.DeviceApiException
import cm.aptoide.pt.device_api.error.deviceApiCall
import cm.aptoide.pt.device_api.union.AuthorizeResult
import cm.aptoide.pt.test.gherkin.coScenario
import cm.aptoide.pt.test.gherkin.scenario
import com.google.gson.Gson
import com.google.gson.JsonParser
import kotlinx.coroutines.ExperimentalCoroutinesApi
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.io.File

/**
 * The client generated from the auth contract: the steps of signing in on the one route they
 * share, the routes that take a token, and what must not break when the service answers
 * something this build does not know.
 */
@ExperimentalCoroutinesApi
internal class AuthContractTest {

  private val gson = Gson()
  private val server = MockWebServer()
  private lateinit var api: UserApi

  @BeforeEach
  fun setUp() {
    server.start()
    api = Retrofit.Builder()
      .baseUrl(server.url("/"))
      .addConverterFactory(GsonConverterFactory.create())
      .build()
      .create(UserApi::class.java)
  }

  @AfterEach
  fun tearDown() = server.shutdown()

  private fun answer(body: String) = server.enqueue(MockResponse().setBody(body))

  private fun answerNothing() = server.enqueue(MockResponse().setResponseCode(204))

  @Test
  fun `The email step names its type and sends the address as the credential`() = coScenario {
    m Given "a service that answers that a code was sent"
    answer(Fixtures.auth("code_requested"))

    m When "a code is asked for an address"
    val result = api.authorize(
      type = AuthorizeType.EMAIL,
      authorizeBody = AuthorizeBody(credential = "someone@example.com"),
    )

    m Then "the step goes in the query of the one route, with nothing else"
    val request = server.takeRequest()
    val url = request.requestUrl!!
    assertEquals("POST", request.method)
    assertEquals("/user/authorize", url.encodedPath)
    assertEquals(setOf("type"), url.queryParameterNames)
    assertEquals("EMAIL", url.queryParameter("type"))
    m And "the address is the credential, and nothing is sent that was not chosen"
    assertEquals("""{"credential":"someone@example.com"}""", request.body.readUtf8())
    m And "the answer is a code request, with the state the next step gives back"
    val code = assertInstanceOf(AuthorizeResult.Code::class.java, result)
    assertEquals("st-7f3a", code.answer.state)
    assertEquals("someone@example.com", code.answer.email)
  }

  @Test
  fun `The code step gives the state back and sends each accepted term apart`() = coScenario {
    m Given "a service that answers a pair of tokens"
    answer(Fixtures.auth("tokens"))

    m When "the code is exchanged, with the state of the first step and two accepted terms"
    val result = api.authorize(
      type = AuthorizeType.CODE,
      authorizeBody = AuthorizeBody(credential = "123456"),
      state = "st-7f3a",
      accepted = listOf("TOS", "PRIVACY"),
    )

    m Then "the state and each term go in the query, the terms under the name of the contract"
    val request = server.takeRequest()
    val url = request.requestUrl!!
    assertEquals("CODE", url.queryParameter("type"))
    assertEquals("st-7f3a", url.queryParameter("state"))
    assertEquals(listOf("TOS", "PRIVACY"), url.queryParameterValues("accepted[]"))
    assertEquals("""{"credential":"123456"}""", request.body.readUtf8())
    m And "the answer is the pair, with how long the access token lasts"
    val tokens = assertInstanceOf(AuthorizeResult.OAuth2::class.java, result).answer
    assertEquals("access-1", tokens.data?.accessToken)
    assertEquals("refresh-1", tokens.data?.refreshToken)
    assertEquals(3600, tokens.data?.expiresIn)
    assertEquals(true, tokens.signup)
  }

  @Test
  fun `A renewal sends the refresh token as the credential`() = coScenario {
    m Given "a service that answers a new pair of tokens"
    answer(Fixtures.auth("tokens"))

    m When "the pair is renewed"
    val result = api.authorize(
      type = AuthorizeType.REFRESH,
      authorizeBody = AuthorizeBody(credential = "refresh-0"),
    )

    m Then "the step is a refresh and the old token is its credential"
    val request = server.takeRequest()
    assertEquals("REFRESH", request.requestUrl!!.queryParameter("type"))
    assertEquals("""{"credential":"refresh-0"}""", request.body.readUtf8())
    assertInstanceOf(AuthorizeResult.OAuth2::class.java, result)
  }

  @Test
  fun `An answer of a type this build does not know is unknown, not fatal`() = scenario {
    m Given "answers of a later type, without a type, and that are not an object"
    val answers = listOf("""{"type":"PASSKEY","challenge":"x"}""", """{"state":"s"}""", "[]")

    m When "each is read"
    val read = answers.map { gson.read<AuthorizeResult>(it) }

    m Then "each is unknown, with the type that was sent when there was one"
    assertEquals(
      listOf(
        AuthorizeResult.Unknown("PASSKEY"),
        AuthorizeResult.Unknown(null),
        AuthorizeResult.Unknown(null),
      ),
      read,
    )
  }

  @Test
  fun `Every answer type of signing in that the contract declares is known`() = scenario {
    m Given "the types the vendored contract gives the answers of the route"
    // Unit tests run from the module directory
    val contract = File("openapi/auth.json")
    check(contract.isFile) { "No contract at ${contract.absolutePath}: run from :device-api" }
    val spec = JsonParser.parseString(contract.readText()).asJsonObject
    val schemas = spec["components"].asJsonObject["schemas"].asJsonObject
    val members = spec["paths"].asJsonObject["/user/authorize"].asJsonObject["post"]
      .asJsonObject["responses"].asJsonObject["200"].asJsonObject["content"]
      .asJsonObject["application/json"].asJsonObject["schema"].asJsonObject["anyOf"].asJsonArray
      .map { it.asJsonObject["\$ref"].asString.substringAfterLast('/') }
    val types = members.map {
      schemas[it].asJsonObject["properties"].asJsonObject["type"].asJsonObject["default"].asString
    }

    m When "an answer of each type is read"
    val read = types.associateWith { gson.read<AuthorizeResult>("""{"type":"$it"}""") }

    m Then "none is unknown: a type added to the contract needs a decision here"
    assertFalse(types.isEmpty())
    val unknown = read.filterValues { it is AuthorizeResult.Unknown }.keys.toList()
    assertEquals(emptyList<String>(), unknown)
  }

  @Test
  fun `A pair of tokens does not print itself`() = scenario {
    m Given "a pair of tokens as the service answers it"
    val result = gson.read<AuthorizeResult>(Fixtures.auth("tokens"))

    m When "it is turned into text, as a log or a crash report would"
    val text = "$result"

    m Then "neither token is in it"
    assertFalse(text.contains("access-1"), text)
    assertFalse(text.contains("refresh-1"), text)
  }

  @Test
  fun `A route that needs a token carries it as given`() = coScenario {
    m Given "a service that answers the profile of the account"
    answer(Fixtures.auth("profile"))

    m When "the profile is read with a bearer"
    val profile = api.getMe(authorization = "Bearer access-1")

    m Then "the bearer is the authorization of the request"
    val request = server.takeRequest()
    assertEquals("GET", request.method)
    assertEquals("/user/me", request.requestUrl!!.encodedPath)
    assertEquals("Bearer access-1", request.getHeader("Authorization"))
    m And "the profile is read"
    assertEquals("someone@example.com", profile.email)
    assertEquals(listOf("email-otp"), profile.providers)
  }

  @Test
  fun `Deleting the account is asked for, then confirmed with its state and code`() = coScenario {
    m Given "a service that sends a code for the deletion, then deletes"
    answer(Fixtures.auth("deletion_requested"))
    answerNothing()

    m When "the deletion is asked for and confirmed"
    val asked = api.requestDeletion(authorization = "Bearer access-1")
    api.confirmDeletion(
      authorization = "Bearer access-1",
      confirmDeletionBody = ConfirmDeletionBody(state = asked.state!!, code = "654321"),
    )

    m Then "both carry the bearer, and the confirmation the state it was given"
    val request = server.takeRequest()
    assertEquals("/user/delete/request", request.requestUrl!!.encodedPath)
    assertEquals("Bearer access-1", request.getHeader("Authorization"))
    val confirmation = server.takeRequest()
    assertEquals("/user/delete/confirm", confirmation.requestUrl!!.encodedPath)
    assertEquals("Bearer access-1", confirmation.getHeader("Authorization"))
    assertEquals("""{"state":"del-91c2","code":"654321"}""", confirmation.body.readUtf8())
  }

  @Test
  fun `Signing out everywhere is a post with the bearer and no answer`() = coScenario {
    m Given "a service that ends every session"
    answerNothing()

    m When "it is asked to"
    api.logoutAll(authorization = "Bearer access-1")

    m Then "the route is called with the bearer"
    val request = server.takeRequest()
    assertEquals("POST", request.method)
    assertEquals("/user/logout-all", request.requestUrl!!.encodedPath)
    assertEquals("Bearer access-1", request.getHeader("Authorization"))
  }

  @Test
  fun `A refused code is an unauthorized failure`() = coScenario {
    m Given "a service that refuses the code, as the dev service does"
    server.enqueue(
      MockResponse()
        .setResponseCode(401)
        .setHeader("Content-Type", "application/problem+json")
        .setBody(Fixtures.auth("problem_401"))
    )

    m When "the code is exchanged through the call wrapper"
    val failure = runCatching {
      deviceApiCall {
        api.authorize(AuthorizeType.CODE, AuthorizeBody(credential = "000000"), state = "st")
      }
    }.exceptionOrNull()

    m Then "the failure is typed, with the status and the title of the problem"
    val refused = assertInstanceOf(DeviceApiException.Unauthorized::class.java, failure)
    assertEquals(401, refused.statusCode)
    assertEquals("Unauthorized", refused.message)
    assertNull(server.takeRequest().getHeader("Authorization"))
  }
}
