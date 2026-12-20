package com.aptoide.android.aptoidegames.editorial

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.Text
import androidx.compose.material.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.tooling.preview.PreviewParameterProvider
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.navigation.navDeepLink
import cm.aptoide.pt.aptoide_ui.video.YoutubePlayer
import cm.aptoide.pt.extensions.PreviewDark
import cm.aptoide.pt.extensions.ScreenData
import cm.aptoide.pt.feature_editorial.data.CommentWriting
import cm.aptoide.pt.feature_editorial.data.model.Media
import cm.aptoide.pt.feature_editorial.domain.Article
import cm.aptoide.pt.feature_editorial.domain.ArticleMeta
import cm.aptoide.pt.feature_editorial.domain.randomArticle
import cm.aptoide.pt.feature_editorial.presentation.ArticleCommentsUiState
import cm.aptoide.pt.feature_editorial.presentation.EditorialUiState
import cm.aptoide.pt.feature_home.domain.Bundle
import cm.aptoide.pt.feature_home.domain.BundleSource.MANUAL
import cm.aptoide.pt.feature_home.domain.Type.EDITORIAL
import cm.aptoide.pt.feature_home.domain.WidgetAction
import cm.aptoide.pt.feature_home.domain.WidgetActionType.BUTTON
import com.aptoide.android.aptoidegames.APP_LINK_HOST
import com.aptoide.android.aptoidegames.APP_LINK_SCHEMA
import com.aptoide.android.aptoidegames.AptoideAsyncImageWithFullscreen
import com.aptoide.android.aptoidegames.AptoideFeatureGraphicImage
import com.aptoide.android.aptoidegames.BuildConfig
import com.aptoide.android.aptoidegames.DateUtils
import com.aptoide.android.aptoidegames.R
import com.aptoide.android.aptoidegames.UrlActivity
import com.aptoide.android.aptoidegames.account.DisplayNameDialog
import com.aptoide.android.aptoidegames.account.accountEmailSignInRoute
import com.aptoide.android.aptoidegames.analytics.presentation.AnalyticsContext
import com.aptoide.android.aptoidegames.analytics.presentation.rememberGeneralAnalytics
import com.aptoide.android.aptoidegames.analytics.presentation.withAnalytics
import com.aptoide.android.aptoidegames.appview.buildAppViewRoute
import com.aptoide.android.aptoidegames.design_system.IndeterminateCircularLoading
import com.aptoide.android.aptoidegames.design_system.ResizeForKeyboard
import com.aptoide.android.aptoidegames.design_system.SecondaryButton
import com.aptoide.android.aptoidegames.drawables.icons.getLeftArrow
import com.aptoide.android.aptoidegames.error_views.GenericErrorView
import com.aptoide.android.aptoidegames.error_views.NoConnectionView
import com.aptoide.android.aptoidegames.feature_apps.presentation.AppItem
import com.aptoide.android.aptoidegames.installer.presentation.InstallViewShort
import com.aptoide.android.aptoidegames.installer.presentation.reportingCampaignClick
import com.aptoide.android.aptoidegames.paging.rememberNearsItsEnd
import com.aptoide.android.aptoidegames.percentEncoded
import com.aptoide.android.aptoidegames.theme.AGTypography
import com.aptoide.android.aptoidegames.theme.AptoideTheme
import com.aptoide.android.aptoidegames.theme.FixedColors
import com.aptoide.android.aptoidegames.theme.Palette

private const val ARTICLE_ID = "id"
private const val PATH = "editorial"
private const val SLUG = "slug"

private const val SLUG_PATH = "editorialArticle"

const val editorialRoute = "editorial/{$ARTICLE_ID}"
private const val editorialBySlugRoute = "$SLUG_PATH/{$SLUG}"

fun editorialScreen() = ScreenData.withAnalytics(
  route = editorialRoute,
  screenAnalyticsName = "Editorial",
  deepLinks = listOf(
    navDeepLink { uriPattern = BuildConfig.DEEP_LINK_SCHEMA + editorialRoute },
    navDeepLink { uriPattern = "$APP_LINK_SCHEMA$APP_LINK_HOST/$PATH/{$SLUG}" }
  )
) { arguments, navigate, navigateBack ->
  val source = arguments?.getString(ARTICLE_ID)
    ?.let { "$ARTICLE_ID=$it" }
    ?: arguments?.getString(SLUG)!!
      .let { "$SLUG=$it" }

  EditorialScreen(source = source, navigate = navigate, navigateBack = navigateBack)
}

/**
 * The article of a slug, as the lists of the new services name theirs. Reached from inside
 * the app only: the links to an article that come from outside keep to [editorialScreen].
 */
fun editorialBySlugScreen() = ScreenData.withAnalytics(
  route = editorialBySlugRoute,
  screenAnalyticsName = "Editorial",
) { arguments, navigate, navigateBack ->
  EditorialScreen(
    source = "$SLUG=${arguments?.getString(SLUG)!!}",
    navigate = navigate,
    navigateBack = navigateBack,
  )
}

@Composable
private fun EditorialScreen(
  source: String,
  navigate: (String) -> Unit,
  navigateBack: () -> Unit,
) {
  val viewModel = editorialViewModel(source)
  val analyticsContext = AnalyticsContext.current
  val generalAnalytics = rememberGeneralAnalytics()
  val uiState by viewModel.uiState.collectAsState()
  // Only an article of the new services goes by a slug, and only they have comments
  val slug = (uiState as? EditorialUiState.Idle)?.article?.slug
  val (comments, loadMoreComments) = slug?.let { rememberArticleComments(it) } ?: (null to {})
  // Where the reader writes under it. None in a build without an account to sign with
  val commentBox = slug?.let { rememberCommentBox(it) }
  val box = commentBox?.uiState?.collectAsState()?.value ?: CommentBoxUiState()
  // Only where there is something to write in: elsewhere the article is as it always was
  if (box.writing == CommentWriting.READY) ResizeForKeyboard()

  if (box.asksName && commentBox != null) {
    DisplayNameDialog(
      current = null,
      onSave = commentBox::nameChosen,
      onDismiss = commentBox::nameDismissed,
    )
  }

  EditorialViewScreen(
    state = uiState,
    comments = comments,
    commentBox = box,
    onWriteComment = { commentBox?.write(it) },
    onSendComment = { commentBox?.send() },
    navigateBack = {
      generalAnalytics.sendBackButtonClick(analyticsContext)
      navigateBack()
    },
    navigate = { navigate(it) },
    onRetryNetwork = viewModel::reload,
    onRetryError = viewModel::reload,
    onLoadMoreComments = loadMoreComments,
  )
}

fun buildEditorialRoute(articleId: String): String = "$PATH/$articleId"

/**
 * The way to an article of a list: by its slug when the new services listed it, by the id
 * of its v7 card otherwise.
 */
fun buildEditorialRoute(article: ArticleMeta): String =
  article.slug?.let(::buildEditorialRouteBySlug) ?: buildEditorialRoute(article.id)

/** The way to an article of the new services, which goes by its slug. */
fun buildEditorialRouteBySlug(slug: String): String = "$SLUG_PATH/${slug.percentEncoded()}"

@Composable
private fun EditorialViewScreen(
  state: EditorialUiState,
  comments: ArticleCommentsUiState? = null,
  commentBox: CommentBoxUiState = CommentBoxUiState(),
  navigateBack: () -> Unit,
  navigate: (String) -> Unit,
  onRetryNetwork: () -> Unit,
  onRetryError: () -> Unit,
  onLoadMoreComments: () -> Unit = {},
  onWriteComment: (String) -> Unit = {},
  onSendComment: () -> Unit = {},
) {
  when (state) {
    is EditorialUiState.Loading -> LoadingView()
    is EditorialUiState.NoConnection -> NoConnectionView(onRetryClick = onRetryNetwork)
    is EditorialUiState.Error -> GenericErrorView(onRetryError)
    is EditorialUiState.Idle -> ArticleViewContent(
      article = state.article,
      comments = comments,
      commentBox = commentBox,
      navigateBack = navigateBack,
      navigate = navigate,
      onLoadMoreComments = onLoadMoreComments,
      onWriteComment = onWriteComment,
      onSendComment = onSendComment,
    )
  }
}

@Composable
private fun LoadingView() {
  Column(
    modifier = Modifier.fillMaxSize(),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.Center
  ) {
    IndeterminateCircularLoading(color = Palette.Primary)
  }
}

@Composable
private fun ArticleViewContent(
  article: Article?,
  comments: ArticleCommentsUiState?,
  commentBox: CommentBoxUiState,
  navigateBack: () -> Unit,
  navigate: (String) -> Unit,
  onLoadMoreComments: () -> Unit,
  onWriteComment: (String) -> Unit,
  onSendComment: () -> Unit,
) {
  val lazyListState = rememberLazyListState()
  // The comments read on as the end of the article comes near. Run again whenever they
  // change, so that a page that landed with the end still near is followed by the next
  val nearsItsEnd by rememberNearsItsEnd(lazyListState)
  LaunchedEffect(nearsItsEnd, comments) {
    if (comments?.asksForMore(nearsItsEnd) == true) onLoadMoreComments()
  }
  var scrolledY = 0f
  var previousOffset = 0
  Box(
    modifier = Modifier.background(color = Palette.Black)
  ) {
    AptoideFeatureGraphicImage(
      modifier = Modifier
        .graphicsLayer {
          scrolledY -= lazyListState.firstVisibleItemScrollOffset - previousOffset
          translationY = scrolledY * 0.2f
          previousOffset = lazyListState.firstVisibleItemScrollOffset
        }
        .aspectRatio(360 / 200f)
        .fillMaxWidth(),
      data = article?.image,
      contentDescription = "Background Image"
    )
    LazyColumn(
      state = lazyListState,
      contentPadding = PaddingValues(bottom = 32.dp)
    ) {
      item {
        Box(
          modifier = Modifier
            .aspectRatio(360 / 200f)
            .padding(horizontal = 16.dp)
        ) {
          TopAppBar(
            backgroundColor = Color.Transparent.copy(alpha = 0.0f),
            elevation = 0.dp
          ) {
            Image(
              imageVector = getLeftArrow(Palette.Primary, FixedColors.Dark),
              contentDescription = stringResource(id = R.string.button_back_title),
              modifier = Modifier
                .clickable(onClick = navigateBack)
                .size(32.dp)
            )
          }
        }
      }
      article?.run {
        item {
          Text(
            text = title,
            style = AGTypography.Title,
            color = Palette.White,
            modifier = Modifier
              .fillMaxSize()
              .background(color = Palette.Black)
              .padding(top = 24.dp, bottom = 8.dp)
              .padding(horizontal = 16.dp)
          )
        }
        content.forEach { content ->
          content.title?.ifBlank { null }?.let {
            item {
              ArticleText(
                text = it,
                formatted = content.formatted,
                style = AGTypography.InputsL,
                modifier = Modifier
                  .fillMaxWidth()
                  .background(color = Palette.Black)
                  .padding(vertical = 8.dp)
                  .padding(horizontal = 16.dp)
              )
            }
          }
          content.message?.ifBlank { null }?.let {
            item {
              ArticleText(
                text = it,
                formatted = content.formatted,
                style = AGTypography.ArticleText,
                modifier = Modifier
                  .fillMaxWidth()
                  .background(color = Palette.Black)
                  .padding(vertical = 8.dp, horizontal = 16.dp)
              )
            }
          }
          content.media.firstOrNull()?.let {
            item {
              ContentMedia(
                modifier = Modifier
                  .fillMaxWidth()
                  .aspectRatio(328 / 192f)
                  .background(color = Palette.Black)
                  .padding(vertical = 8.dp, horizontal = 16.dp),
                media = it
              )
            }
          }
          content.app?.let {
            item {
              val openAppView = { navigate(buildAppViewRoute(it)) }
              AppItem(
                app = it,
                onClick = openAppView,
                modifier = Modifier.padding(horizontal = 16.dp)
              ) {
                InstallViewShort(
                  app = it,
                  onNavigateToAppView = openAppView.reportingCampaignClick(it),
                )
              }
            }
          }
          content.action?.let {
            item {
              ActionButton(
                modifier = Modifier
                  .background(color = Palette.Black)
                  .padding(vertical = 8.dp, horizontal = 16.dp)
                  .fillMaxWidth(),
                title = it.title,
                url = it.url
              )
            }
          }
        }
        // An article the new services give no date for says nothing of when it was written
        if (date.isNotBlank()) {
          item {
            Text(
              modifier = Modifier
                .fillMaxWidth()
                .background(color = Palette.Black)
                .padding(16.dp),
              text = DateUtils.getTimeDiffPublishedString(LocalContext.current, date),
              style = AGTypography.SmallGames,
              color = Palette.White,
            )
          }
        }
        item {
          EditorialBundle(
            modifier = Modifier.padding(top = 24.dp),
            bundle = Bundle(
              title = stringResource(R.string.editorial_more_articles_title),
              actions = listOf(WidgetAction(type = BUTTON, tag = "editorial-more", url = "null")),
              type = EDITORIAL,
              tag = article.relatedTag,
              view = "",
              bundleSource = MANUAL,
              timestamp = "0"
            ),
            listenForPosition = false,
            filterId = article.id,
            subtype = subtype.toString(),
            navigate = navigate,
            // Under an article of v7 are the articles of v7, which open as it did
            readsV7 = article.slug == null,
          )
        }
        articleComments(
          comments = comments,
          onLoadMore = onLoadMoreComments,
          box = commentBox,
          onWrite = onWriteComment,
          onSend = onSendComment,
          // A comment is signed with the Aptoide account, so that is the sign-in it leads to
          onSignIn = { navigate(accountEmailSignInRoute) },
          room = { lazyListState.layoutInfo.viewportSize.height },
        )
      }
    }
  }
}

/**
 * A title or a text of an article. One that is [formatted] marks bold, italic and links the
 * way markdown does, and is drawn so, a link opening as a button of the article does.
 */
@Composable
private fun ArticleText(
  text: String,
  formatted: Boolean,
  style: TextStyle,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val linkColor = Palette.Primary
  val shown = remember(text, formatted, linkColor) {
    if (formatted) {
      parseInlineMarkdown(text).toAnnotatedString(linkColor) { UrlActivity.open(context, it) }
    } else {
      AnnotatedString(text)
    }
  }
  Text(text = shown, style = style, color = Palette.White, modifier = modifier)
}

private fun List<InlineSpan>.toAnnotatedString(
  linkColor: Color,
  onLink: (String) -> Unit,
): AnnotatedString = buildAnnotatedString {
  this@toAnnotatedString.forEach { span ->
    val style = SpanStyle(
      fontWeight = FontWeight.Bold.takeIf { span.bold },
      fontStyle = FontStyle.Italic.takeIf { span.italic },
    )
    val address = span.link
    if (address == null) {
      withStyle(style) { append(span.text) }
    } else {
      val link = LinkAnnotation.Clickable(
        tag = address,
        styles = TextLinkStyles(
          SpanStyle(color = linkColor, textDecoration = TextDecoration.Underline)
        ),
      ) { onLink(address) }
      withLink(link) { withStyle(style) { append(span.text) } }
    }
  }
}

@Composable
private fun ActionButton(
  modifier: Modifier = Modifier,
  title: String,
  url: String,
) {
  val context = LocalContext.current
  SecondaryButton(
    onClick = { UrlActivity.open(context, url) },
    modifier = modifier,
    title = title,
  )
}

@Composable
private fun ContentMedia(
  modifier: Modifier = Modifier,
  media: Media,
) {
  val mediaImage = media.image.takeIf { media.type == "image" && it != null }
  val mediaUrl = media.url.takeIf { media.type == "video_webview" && it != null }

  if (mediaImage != null || mediaUrl != null) {
    Column(modifier = modifier) {
      mediaImage?.let {
        AptoideAsyncImageWithFullscreen(
          modifier = Modifier
            .fillMaxSize(),
          data = it,
          contentDescription = "Background Image",
          images = listOf(it)
        )
      }
      mediaUrl?.let {
        AndroidView(
          modifier = Modifier.fillMaxSize(),
          factory = { context ->
            YoutubePlayer(context).apply {
              //can potentially set listeners here.
            }
          },
          update = { it.loadVideo(mediaUrl, false) }
        )
      }
    }
  }
}

@PreviewDark
@Composable
private fun EditorialViewScreenPreview(
  @PreviewParameter(EditorialUiStateProvider::class) state: EditorialUiState,
) {
  AptoideTheme(darkTheme = isSystemInDarkTheme()) {
    EditorialViewScreen(
      state = state,
      navigateBack = {},
      navigate = {},
      onRetryNetwork = {},
      onRetryError = {}
    )
  }
}

private class EditorialUiStateProvider : PreviewParameterProvider<EditorialUiState> {
  override val values: Sequence<EditorialUiState> = sequenceOf(
    EditorialUiState.Idle(randomArticle),
    EditorialUiState.Error,
    EditorialUiState.NoConnection,
    EditorialUiState.Loading,
  )
}
