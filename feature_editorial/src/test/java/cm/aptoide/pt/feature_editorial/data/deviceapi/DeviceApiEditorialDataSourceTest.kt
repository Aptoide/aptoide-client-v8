package cm.aptoide.pt.feature_editorial.data.deviceapi

import cm.aptoide.pt.device_api.catalog.CatalogVariant
import cm.aptoide.pt.device_api.editorial.generated.api.EditorialsApi
import cm.aptoide.pt.device_api.editorial.generated.model.AppEmbedBlockResponse
import cm.aptoide.pt.device_api.editorial.generated.model.CommentResponse
import cm.aptoide.pt.device_api.editorial.generated.model.CommentWriteRequest
import cm.aptoide.pt.device_api.editorial.generated.model.CommentsListResponse
import cm.aptoide.pt.device_api.editorial.generated.model.CtaActionBlockResponse
import cm.aptoide.pt.device_api.editorial.generated.model.EditorialListItemResponse
import cm.aptoide.pt.device_api.editorial.generated.model.EditorialListResponse
import cm.aptoide.pt.device_api.editorial.generated.model.EditorialResponse
import cm.aptoide.pt.device_api.editorial.generated.model.HeadingBlockResponse
import cm.aptoide.pt.device_api.editorial.generated.model.ImageBlockResponse
import cm.aptoide.pt.device_api.editorial.generated.model.ParagraphBlockResponse
import cm.aptoide.pt.device_api.editorial.generated.model.Subtype
import cm.aptoide.pt.device_api.editorial.generated.model.VideoBlockResponse
import cm.aptoide.pt.device_api.error.DeviceApiException
import cm.aptoide.pt.device_api.union.ArticleBlock
import cm.aptoide.pt.feature_apps.domain.AppOrigin
import cm.aptoide.pt.feature_editorial.data.model.Media
import cm.aptoide.pt.feature_editorial.domain.Action
import cm.aptoide.pt.feature_editorial.domain.ArticleComment
import cm.aptoide.pt.feature_editorial.domain.ArticleMeta
import cm.aptoide.pt.feature_editorial.domain.ArticleType
import cm.aptoide.pt.feature_editorial.domain.Paragraph
import cm.aptoide.pt.test.fakes.notFaked
import cm.aptoide.pt.test.gherkin.coScenario
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import retrofit2.HttpException
import retrofit2.Response
import java.time.ZoneId
import java.time.ZoneOffset

// The editorial service lists articles newest first, a page at a time, and addresses each by
// its slug. An article is a list of typed blocks, which the screen shows one after another.
@ExperimentalCoroutinesApi
internal class DeviceApiEditorialDataSourceTest {

  private val fortnite = EditorialListItemResponse(
    slug = "app-of-the-week-fortnite",
    locale = "en",
    subtype = Subtype.APP_OF_THE_WEEK,
    title = "App of the Week",
    summary = "Drop in.",
    coverImageUrl = "https://img.test/fortnite.jpg",
    publishedAt = "2026-07-20T09:59:15.335022Z",
    viewCount = 33,
  )
  private val roblox = fortnite.copy(slug = "game-of-the-week-roblox", title = "Roblox")

  @Test
  fun `The articles are asked within the catalog, in the language of the device`() =
    coScenario { scope ->
      m Given "the data source of Aptoide Games on a device in Portuguese"
      val service = FakeEditorialService(pages = listOf(page(fortnite)))
      val dataSource = dataSource(service, scope, CatalogVariant.AptoideGames) { "pt-PT" }

      m When "the first articles are read"
      dataSource.articles().next()

      m Then "the catalog and the language go, with a page size and nothing else"
      assertEquals(
        ListCall(locale = "pt-PT", variant = "aptoide-games", limit = 25),
        service.lists.single(),
      )
    }

  @Test
  fun `The whole catalog is asked without naming one`() = coScenario { scope ->
    m Given "the data source of the whole catalog, on a device whose language is not known"
    val service = FakeEditorialService(pages = listOf(page(fortnite)))
    val dataSource = dataSource(service, scope, CatalogVariant.Whole) { null }

    m When "the first articles are read"
    dataSource.articles().next()

    m Then "neither a catalog nor a language is sent"
    assertEquals(ListCall(locale = null, variant = null, limit = 25), service.lists.single())
  }

  @Test
  fun `Only the articles of a kind are asked for when one is given`() = coScenario { scope ->
    m Given "a service with articles"
    val service = FakeEditorialService(pages = listOf(page(fortnite), page(fortnite)))
    val dataSource = dataSource(service, scope)

    m When "the games of the week are read, and then the articles of no kind the service has"
    dataSource.articles(kind = ArticleType.GAME_OF_THE_WEEK).next()
    dataSource.articles(kind = ArticleType.OTHER).next()

    m Then "the first asks for that kind and the second for every article"
    assertEquals(listOf(Subtype.GAME_OF_THE_WEEK, null), service.lists.map { it.subtype })
  }

  @Test
  fun `The next articles are asked from where the last ones ended`() = coScenario { scope ->
    m Given "a service with two pages of articles"
    val service = FakeEditorialService(
      pages = listOf(page(fortnite, nextCursor = "ZWRsOjE="), page(roblox))
    )
    val pager = dataSource(service, scope).articles()

    m When "both pages are read"
    val first = pager.next()
    val second = pager.next()
    val third = pager.next()

    m Then "the second is asked with the cursor the first one gave"
    assertEquals(listOf(null, "ZWRsOjE="), service.lists.map { it.cursor })
    m And "each brings its articles, and the list ends with the second"
    assertEquals(listOf("app-of-the-week-fortnite"), first?.items?.map { it.id })
    assertTrue(first!!.hasMore)
    assertEquals(listOf("game-of-the-week-roblox"), second?.items?.map { it.id })
    assertFalse(second!!.hasMore)
    assertNull(third)
  }

  @Test
  fun `A cursor the service no longer takes starts the list over`() = coScenario { scope ->
    m Given "a service that refuses the cursor it gave"
    val service = FakeEditorialService(
      pages = listOf(page(fortnite, nextCursor = "old"), page(roblox)),
      refusedCursor = "old",
    )
    val pager = dataSource(service, scope).articles()
    pager.next()

    m When "the next articles are read"
    val step = pager.next()

    m Then "the list is read again from its first page, and says so"
    assertEquals(listOf(null, "old", null), service.lists.map { it.cursor })
    assertTrue(step!!.restarted)
    assertEquals(listOf("game-of-the-week-roblox"), step.items.map { it.id })
  }

  @Test
  fun `An article of the list carries what its card shows and is addressed by its slug`() =
    coScenario { scope ->
      m Given "a service with an article"
      val dataSource = dataSource(FakeEditorialService(pages = listOf(page(fortnite))), scope)

      m When "the articles are read"
      val article = dataSource.articles().next()!!.items.single()

      m Then "the article is the one served, with its slug for an address and no v7 one"
      assertEquals(
        ArticleMeta(
          id = "app-of-the-week-fortnite",
          title = "App of the Week",
          url = "",
          caption = "",
          summary = "Drop in.",
          image = "https://img.test/fortnite.jpg",
          subtype = ArticleType.APP_OF_THE_WEEK,
          date = "2026-07-20 09:59:15",
          views = 33,
          slug = "app-of-the-week-fortnite",
        ),
        article,
      )
    }

  @Test
  fun `Each kind of article the service has is the kind the app knows`() = coScenario { scope ->
    m Given "a service with an article of each kind, and one of a kind added after this build"
    val kinds = Subtype.entries + listOf(null)
    val service = FakeEditorialService(
      pages = listOf(
        page(*kinds.mapIndexed { i, kind -> fortnite.copy(slug = "a$i", subtype = kind) }
          .toTypedArray())
      )
    )

    m When "the articles are read"
    val read = dataSource(service, scope).articles().next()!!.items.map { it.subtype }

    m Then "each is of its kind, and the one this build does not know is of none"
    assertEquals(
      listOf(
        ArticleType.APP_OF_THE_WEEK,
        ArticleType.GAME_OF_THE_WEEK,
        ArticleType.COLLECTION,
        ArticleType.NEWS,
        ArticleType.NEW_APP,
        ArticleType.OTHER,
      ),
      read,
    )
  }

  @Test
  fun `An article that says little is shown with what it says`() = coScenario { scope ->
    m Given "a service with an article that has a slug and nothing else, and one with no slug"
    val service = FakeEditorialService(
      pages = listOf(
        page(
          EditorialListItemResponse(slug = "bare"),
          EditorialListItemResponse(slug = " ", title = "Nowhere"),
          EditorialListItemResponse(slug = null, title = "Nowhere"),
          fortnite.copy(slug = "odd-date", publishedAt = "yesterday"),
        )
      )
    )

    m When "the articles are read"
    val read = dataSource(service, scope).articles().next()!!.items

    m Then "the one that cannot be addressed is left out"
    assertEquals(listOf("bare", "odd-date"), read.map { it.id })
    m And "the bare one has empty texts, no date and no views"
    assertEquals(
      ArticleMeta(
        id = "bare",
        title = "",
        url = "",
        caption = "",
        summary = "",
        image = "",
        subtype = ArticleType.OTHER,
        date = "",
        views = 0,
        slug = "bare",
      ),
      read[0],
    )
    m And "a date that cannot be read is no date"
    assertEquals("", read[1].date)
  }

  @Test
  fun `The articles about an app are asked by its package`() = coScenario { scope ->
    m Given "a service with articles about an app"
    val service = FakeEditorialService(pages = listOf(page(fortnite, roblox, nextCursor = "c")))
    val dataSource = dataSource(service, scope, CatalogVariant.AptoideGames) { "en-GB" }

    m When "the articles about the app are read"
    val related = dataSource.relatedTo(packageName = "com.epicgames.fortnite")

    m Then "the package goes with the catalog and the language"
    assertEquals(
      ListCall(
        locale = "en-GB",
        variant = "aptoide-games",
        limit = 10,
        app = "com.epicgames.fortnite",
      ),
      service.lists.single(),
    )
    m And "the articles served come back, and no more are asked for"
    assertEquals(
      listOf("app-of-the-week-fortnite", "game-of-the-week-roblox"),
      related.map { it.id },
    )
  }

  @Test
  fun `An article is read by its slug`() = coScenario { scope ->
    m Given "a service with an article"
    val service = FakeEditorialService(
      article = EditorialResponse(
        slug = "app-of-the-week-fortnite",
        locale = "en",
        subtype = Subtype.NEWS,
        title = "Fortnite",
        summary = "Drop in.",
        coverImageUrl = "https://img.test/cover.jpg",
        blocks = listOf(ArticleBlock.Paragraph(ParagraphBlockResponse(text = "Hello"))),
        publishedAt = "2026-07-20T10:59:15+01:00",
        viewCount = 7,
      )
    )

    m When "the article of the slug is read"
    val article = dataSource(service, scope).article(slug = "app-of-the-week-fortnite")

    m Then "the slug is what was asked"
    assertEquals(listOf("app-of-the-week-fortnite"), service.slugs)
    m And "the article carries its slug, its texts and its cover"
    assertEquals("app-of-the-week-fortnite", article.id)
    assertEquals("app-of-the-week-fortnite", article.slug)
    assertEquals("Fortnite", article.title)
    assertEquals("", article.caption)
    assertEquals(ArticleType.NEWS, article.subtype)
    assertEquals("https://img.test/cover.jpg", article.image)
    assertEquals(7, article.views)
    m And "its date is the instant it was published at"
    assertEquals("2026-07-20 09:59:15", article.date)
    m And "its only block is its only paragraph"
    assertEquals(1, article.content.size)
  }

  @Test
  fun `Each block of an article is shown as what it is, in the written order`() =
    coScenario { scope ->
      m Given "an article with one block of each kind"
      val service = FakeEditorialService(
        article = EditorialResponse(
          slug = "s",
          blocks = listOf(
            ArticleBlock.Heading(HeadingBlockResponse(text = "A *new* season", level = 2)),
            ArticleBlock.Paragraph(ParagraphBlockResponse(text = "**Squad up** and drop in.")),
            ArticleBlock.Image(ImageBlockResponse(url = "https://img.test/1.jpg", alt = "Art")),
            ArticleBlock.Video(VideoBlockResponse(url = "https://www.youtube.com/embed/abc")),
            ArticleBlock.AppEmbed(
              AppEmbedBlockResponse(
                packageName = "com.epicgames.fortnite",
                name = "Fortnite",
                iconUrl = "https://img.test/icon.png",
                summary = null,
              )
            ),
            ArticleBlock.CtaAction(
              CtaActionBlockResponse(label = "Read more", url = "https://aptoide.com/x")
            ),
          ),
        )
      )

      m When "the article is read"
      val content = dataSource(service, scope).article(slug = "s").content

      m Then "the heading and the paragraph are texts that carry their marks"
      assertEquals(paragraph(title = "A *new* season", formatted = true), content[0])
      assertEquals(paragraph(message = "**Squad up** and drop in.", formatted = true), content[1])
      m And "the image and the video are media of their own"
      assertEquals(
        paragraph(
          media = listOf(
            Media(type = "image", description = "Art", image = "https://img.test/1.jpg", url = null)
          )
        ),
        content[2],
      )
      assertEquals(
        paragraph(
          media = listOf(
            Media(
              type = "video_webview",
              description = null,
              image = null,
              url = "https://www.youtube.com/embed/abc",
            )
          )
        ),
        content[3],
      )
      m And "the app is one of the new services, to be opened and installed by its package"
      val app = content[4].app!!
      assertEquals("com.epicgames.fortnite", app.packageName)
      assertEquals("Fortnite", app.name)
      assertEquals("https://img.test/icon.png", app.icon)
      assertEquals(AppOrigin.DEVICE_API, app.origin)
      assertEquals("apps", app.store.storeName)
      assertEquals(content[4].copy(app = null), paragraph())
      m And "the button leads where it says"
      assertEquals(
        paragraph(action = Action(title = "Read more", url = "https://aptoide.com/x")),
        content[5],
      )
      assertEquals(6, content.size)
    }

  @Test
  fun `A block with nothing to show, or of a kind this build does not know, is left out`() =
    coScenario { scope ->
      m Given "an article with blocks that say nothing between two that do"
      val service = FakeEditorialService(
        article = EditorialResponse(
          slug = "s",
          blocks = listOf(
            ArticleBlock.Paragraph(ParagraphBlockResponse(text = "First")),
            ArticleBlock.Unknown("quote"),
            ArticleBlock.Heading(HeadingBlockResponse(text = " ")),
            ArticleBlock.Paragraph(ParagraphBlockResponse(text = null)),
            ArticleBlock.Image(ImageBlockResponse(url = null, alt = "Art")),
            ArticleBlock.Video(VideoBlockResponse(url = "")),
            ArticleBlock.AppEmbed(AppEmbedBlockResponse(packageName = null, name = "Nameless")),
            ArticleBlock.AppEmbed(AppEmbedBlockResponse(packageName = "not a package")),
            ArticleBlock.CtaAction(CtaActionBlockResponse(label = "", url = "https://a.test")),
            ArticleBlock.CtaAction(CtaActionBlockResponse(label = "Go", url = null)),
            ArticleBlock.Paragraph(ParagraphBlockResponse(text = "Last")),
          ),
        )
      )

      m When "the article is read"
      val content = dataSource(service, scope).article(slug = "s").content

      m Then "only the two that say something are shown"
      assertEquals(listOf("First", "Last"), content.map { it.message })
    }

  @Test
  fun `A block that leads anywhere but to a web page is left out`() = coScenario { scope ->
    // The service only stores web addresses. Should another ever come, it is not for the app
    // to open it or to load it
    m Given "an article whose button, image and video have addresses that are not of the web"
    val service = FakeEditorialService(
      article = EditorialResponse(
        slug = "s",
        blocks = listOf(
          ArticleBlock.CtaAction(CtaActionBlockResponse(label = "Go", url = "javascript:alert(1)")),
          ArticleBlock.CtaAction(
            CtaActionBlockResponse(label = "Go", url = "intent://x#Intent;scheme=file;end")
          ),
          ArticleBlock.CtaAction(CtaActionBlockResponse(label = "Go", url = "//host.test/path")),
          ArticleBlock.Image(ImageBlockResponse(url = "file:///data/data/x.png")),
          ArticleBlock.Video(VideoBlockResponse(url = "content://media/1")),
          ArticleBlock.CtaAction(CtaActionBlockResponse(label = "Go", url = "HTTPS://a.test/x")),
        ),
      )
    )

    m When "the article is read"
    val content = dataSource(service, scope).article(slug = "s").content

    m Then "only the button that leads to a web page is shown"
    assertEquals(listOf(Action(title = "Go", url = "HTTPS://a.test/x")), content.map { it.action })
  }

  @Test
  fun `A cover or an icon that is not on the web is not loaded`() = coScenario { scope ->
    // What an image loader is handed it reads, the files of the phone included
    m Given "an article and a list whose covers and app icon are not addresses of the web"
    val service = FakeEditorialService(
      pages = listOf(page(fortnite.copy(coverImageUrl = "content://media/external/images/1"))),
      article = EditorialResponse(
        slug = "s",
        coverImageUrl = "file:///data/data/x.png",
        blocks = listOf(
          ArticleBlock.AppEmbed(
            AppEmbedBlockResponse(
              packageName = "com.epicgames.fortnite",
              name = "Fortnite",
              iconUrl = "android.resource://com.epicgames.fortnite/1",
            )
          ),
        ),
      ),
    )
    val dataSource = dataSource(service, scope)

    m When "both are read"
    val listed = dataSource.articles().next()!!.items.single()
    val article = dataSource.article(slug = "s")

    m Then "the article and its app are there, without those pictures"
    assertEquals("", listed.image)
    assertEquals("", article.image)
    assertEquals("", article.content.single().app!!.icon)
    assertEquals("Fortnite", article.content.single().app!!.name)
  }

  @Test
  fun `A date is told in the time of the phone, where the screens read it`() =
    coScenario { scope ->
      // The screens read a date as the time of day of the phone, and say how long ago it was
      m Given "an article published at 09:59 in London, read on a phone two hours ahead"
      val service = FakeEditorialService(
        pages = listOf(page(fortnite)),
        comments = listOf(
          CommentsListResponse(
            items = listOf(
              CommentResponse(id = "c", body = "b", createdAt = "2026-07-20T23:30:00Z")
            ),
          )
        ),
      )
      val dataSource = dataSource(service, scope, zone = ZoneOffset.ofHours(2))

      m When "the article and a comment written at 23:30 are read"
      val listed = dataSource.articles().next()!!.items.single()
      val comment = dataSource.comments("s").pager.next()!!.items.single()

      m Then "each date is the same instant, on the clock of the phone"
      assertEquals("2026-07-20 11:59:15", listed.date)
      assertEquals("2026-07-21 01:30:00", comment.date)
    }

  @Test
  fun `A comment is edited when it was changed, however its dates are written`() =
    coScenario { scope ->
      m Given "a comment whose two dates are one instant written two ways, and one changed"
      val service = FakeEditorialService(
        comments = listOf(
          CommentsListResponse(
            items = listOf(
              CommentResponse(
                id = "same",
                body = "b",
                createdAt = "2026-07-15T11:45:11Z",
                updatedAt = "2026-07-15T12:45:11.000+01:00",
              ),
              CommentResponse(
                id = "changed",
                body = "b",
                createdAt = "2026-07-15T11:45:11Z",
                updatedAt = "2026-07-15T11:45:12Z",
              ),
              CommentResponse(id = "odd", body = "b", createdAt = "then", updatedAt = "now"),
            ),
          )
        ),
      )

      m When "the comments are read"
      val read = dataSource(service, scope).comments("s").pager.next()!!.items

      m Then "only the one whose instant changed is edited"
      assertEquals(listOf(false, true, false), read.map { it.edited })
    }

  @Test
  fun `An article with no blocks, kind or date is still an article`() = coScenario { scope ->
    m Given "an article the service answers with its title alone"
    val service = FakeEditorialService(article = EditorialResponse(title = "Bare"))

    m When "the article is read"
    val article = dataSource(service, scope).article(slug = "asked-for")

    m Then "it goes by the slug it was asked by"
    assertEquals("asked-for", article.id)
    assertEquals("asked-for", article.slug)
    m And "it has its title, no kind, no date and nothing under it"
    assertEquals("Bare", article.title)
    assertEquals(ArticleType.OTHER, article.subtype)
    assertEquals("", article.date)
    assertEquals(0, article.views)
    assertEquals(emptyList<Paragraph>(), article.content)
  }

  @Test
  fun `An article the service does not have reaches the caller typed`() = coScenario { scope ->
    m Given "a service that has no such article"
    val service = FakeEditorialService(failure = refusal(404))

    m When "the article is read"
    val thrown = runCatching { dataSource(service, scope).article(slug = "nope") }
      .exceptionOrNull()

    m Then "the failure says the article is not there"
    assertEquals(404, assertInstanceOf(DeviceApiException::class.java, thrown).statusCode)
  }

  @Test
  fun `The comments of an article are read a page at a time, with how many there are`() =
    coScenario { scope ->
      m Given "an article with twelve comments, two to a page"
      val service = FakeEditorialService(
        comments = listOf(
          CommentsListResponse(
            items = listOf(
              CommentResponse(
                id = "c-2",
                body = "Running great",
                authorName = "Ana",
                createdAt = "2026-07-15T11:45:11.425483Z",
                updatedAt = "2026-07-16T08:00:00Z",
              ),
              CommentResponse(
                id = "c-1",
                body = "First!",
                authorName = " ",
                createdAt = "2026-07-15T11:45:11.131533Z",
                updatedAt = "2026-07-15T11:45:11.131533Z",
              ),
            ),
            total = 12,
            nextCursor = "b2Zm",
          ),
          CommentsListResponse(items = emptyList(), total = 12, nextCursor = null),
        )
      )
      val comments = dataSource(service, scope).comments(slug = "app-of-the-week-fortnite")

      m When "its first comments are read, and then the next ones"
      val countBefore = comments.total
      val first = comments.pager.next()
      comments.pager.next()

      m Then "they are asked under the article, the second page from the cursor of the first"
      assertEquals(
        listOf(
          CommentsCall("app-of-the-week-fortnite", cursor = null, limit = 25),
          CommentsCall("app-of-the-week-fortnite", cursor = "b2Zm", limit = 25),
        ),
        service.commentsAsked,
      )
      m And "how many the article has is known once a page was read"
      assertNull(countBefore)
      assertEquals(12, comments.total)
      m And "each comment has its author when it names one, and says whether it was edited"
      assertEquals(
        listOf(
          ArticleComment(
            id = "c-2",
            author = "Ana",
            body = "Running great",
            date = "2026-07-15 11:45:11",
            edited = true,
          ),
          ArticleComment(
            id = "c-1",
            author = null,
            body = "First!",
            date = "2026-07-15 11:45:11",
            edited = false,
          ),
        ),
        first!!.items,
      )
    }

  @Test
  fun `A comment goes by the way of writes, and nothing else does`() = coScenario { scope ->
    m Given "a service for reading, and the same service as writes reach it"
    val reads = FakeEditorialService(
      comments = listOf(CommentsListResponse(items = emptyList(), total = 0, nextCursor = null))
    )
    val writes = FakeEditorialService()
    val dataSource = DeviceApiEditorialDataSource(
      api = reads,
      variant = CatalogVariant.Whole,
      storeName = "apps",
      locale = { "en" },
      dispatcher = StandardTestDispatcher(scope.testScheduler),
      writes = writes,
    )

    m When "the comments of an article are read, and one is written"
    dataSource.comments("an-article").pager.next()
    dataSource.createComment("an-article", "First!", null, "Bearer t0k3n")

    // The way of writes does not try a failed connection again: twice sent is twice written
    m Then "the comment went by the way of writes, and the reading by the other"
    assertEquals(listOf(1, 0), listOf(writes, reads).map { it.commentsWritten.size })
    assertEquals(listOf(0, 1), listOf(writes, reads).map { it.commentsAsked.size })
  }

  @Test
  fun `A comment is written with the bearer and the name, or with no name at all`() =
    coScenario { scope ->
      m Given "a comment signed Maria, and one with no name"
      val service = FakeEditorialService()
      val dataSource = dataSource(service, scope)

      m When "both are written under an article"
      val kept = dataSource.createComment(
        slug = "an-article",
        body = " Running great \n",
        authorName = "Maria",
        authorization = "Bearer t0k3n",
      )
      dataSource.createComment(
        slug = "an-article",
        body = "First!",
        authorName = " ",
        authorization = "Bearer t0k3n",
      )

      // A name left out is an anonymous comment: an empty one would be a name of nothing
      m Then "each went with the bearer, the text trimmed, the second with no name"
      assertEquals(
        listOf(
          WriteCall(
            slug = "an-article",
            sent = CommentWriteRequest(body = "Running great", authorName = "Maria"),
            authorization = "Bearer t0k3n",
          ),
          WriteCall(
            slug = "an-article",
            sent = CommentWriteRequest(body = "First!", authorName = null),
            authorization = "Bearer t0k3n",
          ),
        ),
        service.commentsWritten,
      )
      m And "the first came back as the service kept it"
      assertEquals(
        ArticleComment(
          id = "c-new",
          author = "Maria",
          body = "Running great",
          date = "2026-07-20 23:30:00",
          edited = false,
        ),
        kept,
      )
    }

  @Test
  fun `A refused token and the limit of a day reach the writer as what they are`() =
    coScenario { scope ->
      m Given "a service that refuses the token, and one that had its comments of the day"
      val refusing = FakeEditorialService(failure = refusal(401))
      val full = FakeEditorialService(failure = refusal(429))

      m When "a comment is written to each"
      val outcomes = listOf(refusing, full).map {
        runCatching {
          dataSource(it, scope).createComment("an-article", "First!", null, "Bearer old")
        }
      }

      // Whoever holds the session renews the token on the first, and tries once more
      m Then "the refusal is told as one, and the limit as a limit"
      assertInstanceOf(
        DeviceApiException.Unauthorized::class.java,
        outcomes[0].exceptionOrNull(),
      )
      assertInstanceOf(
        DeviceApiException.RateLimited::class.java,
        outcomes[1].exceptionOrNull(),
      )
    }

  @Test
  fun `A comment that says nothing is left out`() = coScenario { scope ->
    m Given "comments without a text or without an id among one that has both"
    val service = FakeEditorialService(
      comments = listOf(
        CommentsListResponse(
          items = listOf(
            CommentResponse(id = "c-1", body = " "),
            CommentResponse(id = null, body = "Whose?"),
            CommentResponse(id = "c-3", body = "Kept"),
          ),
          total = null,
          nextCursor = null,
        )
      )
    )
    val comments = dataSource(service, scope).comments(slug = "s")

    m When "the comments are read"
    val read = comments.pager.next()!!.items

    m Then "only the whole one is shown, without a date it does not have"
    assertEquals(
      listOf(ArticleComment(id = "c-3", author = null, body = "Kept", date = "", edited = false)),
      read,
    )
    m And "how many there are is not known"
    assertNull(comments.total)
  }

  private fun paragraph(
    title: String? = null,
    message: String? = null,
    action: Action? = null,
    media: List<Media> = emptyList(),
    formatted: Boolean = false,
  ) = Paragraph(
    title = title,
    message = message,
    action = action,
    media = media,
    app = null,
    formatted = formatted,
  )

  private fun page(vararg items: EditorialListItemResponse, nextCursor: String? = null) =
    EditorialListResponse(items = items.toList(), nextCursor = nextCursor, total = items.size)

  private fun dataSource(
    api: EditorialsApi,
    scope: TestScope,
    variant: CatalogVariant = CatalogVariant.Whole,
    zone: ZoneId = ZoneOffset.UTC,
    locale: () -> String? = { "en" },
  ) = DeviceApiEditorialDataSource(
    api = api,
    variant = variant,
    storeName = "apps",
    locale = locale,
    dispatcher = StandardTestDispatcher(scope.testScheduler),
    zone = { zone },
  )
}

private fun refusal(status: Int) = HttpException(
  Response.error<Any>(status, "{}".toResponseBody("application/problem+json".toMediaType()))
)

private data class ListCall(
  val locale: String?,
  val variant: String?,
  val limit: Int?,
  val app: String? = null,
  val subtype: Subtype? = null,
  val cursor: String? = null,
  val page: Int? = null,
  val country: String? = null,
)

private data class CommentsCall(val slug: String, val cursor: String?, val limit: Int?)

/**
 * Serves [pages] in order to the list, [article] to any slug and [comments] in order, or
 * fails every request with [failure]. A list asked from [refusedCursor] is refused as the
 * service refuses a cursor it no longer takes.
 */
private data class WriteCall(
  val slug: String,
  val sent: CommentWriteRequest,
  val authorization: String?,
)

private class FakeEditorialService(
  pages: List<EditorialListResponse> = emptyList(),
  private val article: EditorialResponse? = null,
  comments: List<CommentsListResponse> = emptyList(),
  private val failure: Throwable? = null,
  private val refusedCursor: String? = null,
) : EditorialsApi by notFaked() {

  private val pages = ArrayDeque(pages)
  private val comments = ArrayDeque(comments)

  val lists = mutableListOf<ListCall>()
  val slugs = mutableListOf<String>()
  val commentsAsked = mutableListOf<CommentsCall>()
  val commentsWritten = mutableListOf<WriteCall>()

  override suspend fun createComment(
    slug: String,
    commentWriteRequest: CommentWriteRequest,
    authorization: String?,
  ): CommentResponse {
    commentsWritten += WriteCall(slug, commentWriteRequest, authorization)
    failure?.let { throw it }
    return CommentResponse(
      id = "c-new",
      body = commentWriteRequest.body,
      authorName = commentWriteRequest.authorName,
      createdAt = "2026-07-20T23:30:00Z",
      updatedAt = "2026-07-20T23:30:00Z",
    )
  }

  override suspend fun listEditorials(
    locale: String?,
    app: String?,
    subtype: Subtype?,
    cursor: String?,
    limit: Int?,
    page: Int?,
    country: String?,
    variant: String?,
  ): EditorialListResponse {
    lists += ListCall(locale, variant, limit, app, subtype, cursor, page, country)
    failure?.let { throw it }
    if (cursor != null && cursor == refusedCursor) throw refusal(422)
    return pages.removeFirst()
  }

  override suspend fun getEditorial(slug: String, country: String?): EditorialResponse {
    slugs += slug
    failure?.let { throw it }
    return article!!
  }

  override suspend fun listComments(
    slug: String,
    cursor: String?,
    limit: Int?,
  ): CommentsListResponse {
    commentsAsked += CommentsCall(slug, cursor, limit)
    failure?.let { throw it }
    return comments.removeFirst()
  }
}
