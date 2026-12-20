package cm.aptoide.pt.device_api.union

import cm.aptoide.pt.device_api.editorial.generated.model.AppEmbedBlockResponse
import cm.aptoide.pt.device_api.editorial.generated.model.CtaActionBlockResponse
import cm.aptoide.pt.device_api.editorial.generated.model.HeadingBlockResponse
import cm.aptoide.pt.device_api.editorial.generated.model.ImageBlockResponse
import cm.aptoide.pt.device_api.editorial.generated.model.ParagraphBlockResponse
import cm.aptoide.pt.device_api.editorial.generated.model.VideoBlockResponse
import com.google.gson.JsonDeserializationContext
import com.google.gson.JsonDeserializer
import com.google.gson.JsonElement
import com.google.gson.annotations.JsonAdapter
import java.lang.reflect.Type

/**
 * One block of the body of an article of `GET editorials/{slug}`, told apart by its `kind`.
 *
 * As with [HomeSection], a kind this build does not know is [Unknown] and never a failure:
 * the article is shown without that block.
 */
// Not null-safe, so that a null found in the list of blocks reaches the reader and becomes
// an [Unknown]: the list holds no null, as its type says
@JsonAdapter(ArticleBlockReader::class, nullSafe = false)
sealed interface ArticleBlock {
  data class Heading(val block: HeadingBlockResponse) : ArticleBlock
  data class Paragraph(val block: ParagraphBlockResponse) : ArticleBlock
  data class Image(val block: ImageBlockResponse) : ArticleBlock
  data class AppEmbed(val block: AppEmbedBlockResponse) : ArticleBlock
  data class Video(val block: VideoBlockResponse) : ArticleBlock
  data class CtaAction(val block: CtaActionBlockResponse) : ArticleBlock

  /** A block this build does not know: to be skipped. [kind] is what the service sent. */
  data class Unknown(val kind: String?) : ArticleBlock
}

/** Reads an [ArticleBlock] by its `kind`. Gson finds it through the annotation on the type. */
internal class ArticleBlockReader : JsonDeserializer<ArticleBlock> {

  override fun deserialize(
    json: JsonElement,
    typeOfT: Type,
    context: JsonDeserializationContext,
  ): ArticleBlock = when (val kind = json.discriminator(name = "kind")) {
    "heading" -> ArticleBlock.Heading(context.read(json))
    "paragraph" -> ArticleBlock.Paragraph(context.read(json))
    "image" -> ArticleBlock.Image(context.read(json))
    "app_embed" -> ArticleBlock.AppEmbed(context.read(json))
    "video" -> ArticleBlock.Video(context.read(json))
    "cta_action" -> ArticleBlock.CtaAction(context.read(json))
    else -> ArticleBlock.Unknown(kind)
  }
}
