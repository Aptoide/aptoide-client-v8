package cm.aptoide.pt.device_api.union

import cm.aptoide.pt.device_api.auth.generated.model.CodeAuthResponse
import cm.aptoide.pt.device_api.auth.generated.model.OAuth2Response
import com.google.gson.JsonDeserializationContext
import com.google.gson.JsonDeserializer
import com.google.gson.JsonElement
import com.google.gson.annotations.JsonAdapter
import java.lang.reflect.Type

/**
 * What `POST user/authorize` answers, told apart by its `type`: the one route serves every
 * step of signing in, and each step answers one of these.
 *
 * A type this build does not know is [Unknown] and never a failure to read, as for
 * [HomeSection]: the step that got it decides what that means.
 */
@JsonAdapter(AuthorizeResultReader::class)
sealed interface AuthorizeResult {
  /** A code was sent. Its `state` goes back with the code. */
  data class Code(val answer: CodeAuthResponse) : AuthorizeResult

  /** A pair of tokens. It prints as nothing: a log line must never hold a token. */
  data class OAuth2(val answer: OAuth2Response) : AuthorizeResult {
    override fun toString() = "OAuth2(redacted)"
  }

  /** An answer this build does not know. [type] is what the service sent. */
  data class Unknown(val type: String?) : AuthorizeResult
}

/** Reads an [AuthorizeResult] by its `type`. Gson finds it through the annotation. */
internal class AuthorizeResultReader : JsonDeserializer<AuthorizeResult> {

  override fun deserialize(
    json: JsonElement,
    typeOfT: Type,
    context: JsonDeserializationContext,
  ): AuthorizeResult = when (val type = json.discriminator()) {
    "CODE" -> AuthorizeResult.Code(context.read(json))
    "OAUTH2" -> AuthorizeResult.OAuth2(context.read(json))
    else -> AuthorizeResult.Unknown(type)
  }
}
