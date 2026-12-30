package com.neoplayer.app.data.media

import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okhttp3.MediaType.Companion.toMediaType
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory

/** Real Retrofit/Moshi conversion, synthetic bodies, interceptor short-circuit: no live network. */
class TagCatalogTransportTest {
    private val clients = mutableListOf<OkHttpClient>()
    private val requests = CopyOnWriteArrayList<Request>()
    private val songFixture get() = javaClass.getResource("/catalog/apple-song.json")!!.readText()

    private fun source(
        appleBody: String = "{\"resultCount\":0,\"results\":[]}",
        appleCode: Int = 200,
        deezerBody: String = "{\"data\":[]}",
        deezerCode: Int = 200
    ): TagCatalogSource {
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            requests += request
            val apple = request.url.host == "apple.invalid"
            Response.Builder().request(request).protocol(Protocol.HTTP_1_1)
                .code(if (apple) appleCode else deezerCode).message("Fixture response")
                .body((if (apple) appleBody else deezerBody).toResponseBody("application/json".toMediaType()))
                .build()
        }.build().also { clients += it }
        val converter = MoshiConverterFactory.create(Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build())
        fun retrofit(host: String) = Retrofit.Builder().baseUrl("https://$host/")
            .client(client).addConverterFactory(converter).build()
        return RetrofitTagCatalogSource(
            retrofit("apple.invalid").create(ITunesApi::class.java),
            retrofit("deezer.invalid").create(DeezerApi::class.java),
            AppleSearchPacer(minGapMs = 0)
        )
    }

    @After fun closeClients() {
        clients.forEach { it.dispatcher.executorService.shutdown(); it.connectionPool.evictAll() }
    }

    @Test fun `Apple fixture decodes actual field names and optional metadata`() = runBlocking {
        val item = source(appleBody = songFixture).apple("Young Thug Digits").single()
        assertEquals("Digits", item.trackName); assertEquals("Young Thug", item.artistName)
        assertEquals(101010L, item.trackId); assertEquals("Fixture Album", item.collectionName)
        assertEquals("Hip-Hop/Rap", item.primaryGenreName); assertEquals(4, item.trackNumber)
        assertEquals(176000L, item.trackTimeMillis)
        assertTrue(item.artworkUrl100!!.endsWith("100x100bb.jpg"))
    }

    @Test fun `request encodes manual term and restricts Apple response to music songs`() = runBlocking {
        source().apple("Young Thug & Digits")
        val request = requests.single()
        assertEquals("/search", request.url.encodedPath)
        assertEquals("Young Thug & Digits", request.url.queryParameter("term"))
        assertEquals("music", request.url.queryParameter("media"))
        assertEquals("song", request.url.queryParameter("entity"))
        assertEquals("25", request.url.queryParameter("limit"))
    }

    @Test fun `valid empty arrays mean complete no results rather than provider failure`() = runBlocking {
        val result = TagCatalogLookup(source()).search(listOf("song"))
        assertTrue(result.apple.isEmpty()); assertTrue(result.deezer.isEmpty())
        assertTrue(result.failures.isEmpty())
    }

    @Test fun `missing optional song fields remain usable`() = runBlocking {
        val item = source(appleBody = """{"results":[{"trackName":"Digits","artistName":"Young Thug"}]}""")
            .apple("song").single()
        assertNull(item.collectionName); assertNull(item.trackTimeMillis)
    }

    @Test fun `missing results null results invalid types HTML and empty body are failures`() = runBlocking {
        for (body in listOf("{}", "{\"results\":null}", "{\"results\":{}}", "<html>blocked</html>", "")) {
            val result = TagCatalogLookup(source(appleBody = body)).search(listOf("song"))
            assertEquals("body=$body", CatalogFailureKind.INVALID_RESPONSE, result.failures.single().kind)
        }
    }

    @Test fun `wrong result count or song identity is not reported as no match`() = runBlocking {
        for (body in listOf("""{"resultCount":1,"results":[]} """, """{"results":[{"trackName":"Digits"}]}""")) {
            val result = TagCatalogLookup(source(appleBody = body)).search(listOf("song"))
            assertEquals(CatalogFailureKind.INVALID_RESPONSE, result.failures.single().kind)
        }
    }

    @Test fun `429 and 403 and 503 are explicit errors with no automatic retries`() = runBlocking {
        for (code in listOf(429, 403, 503)) {
            val before = requests.size
            val result = TagCatalogLookup(source(appleCode = code)).search(listOf("one", "two", "three"))
            val failure = result.failures.single()
            assertEquals(code, failure.httpCode)
            assertEquals(if (code == 429) CatalogFailureKind.RATE_LIMITED else CatalogFailureKind.HTTP, failure.kind)
            assertEquals(1, requests.drop(before).count { it.url.host == "apple.invalid" })
        }
    }

    @Test fun `Deezer HTTP 200 error envelope is not a successful empty response`() = runBlocking {
        val result = TagCatalogLookup(source(deezerBody = """{"error":{"code":4,"message":"Quota exceeded"}}"""))
            .search(listOf("song"))
        assertEquals(TagCatalogProvider.DEEZER, result.failures.single().provider)
        assertEquals(CatalogFailureKind.INVALID_RESPONSE, result.failures.single().kind)
    }

    @Test fun `valid Deezer rows survive Apple outage`() = runBlocking {
        val result = TagCatalogLookup(source(appleCode = 503, deezerBody = """
            {"data":[{"id":123,"title":"Digits","duration":176,"artist":{"id":2,"name":"Young Thug"}}]}
        """.trimIndent())).search(listOf("song"))
        assertEquals("Digits", result.deezer.single().title)
        assertEquals(TagCatalogProvider.APPLE, result.failures.single().provider)
    }
    private val lookupHeader = """{"wrapperType":"artist","artistId":202020,"artistName":"Young Thug"}"""
    private val lookupSong = """{"wrapperType":"track","kind":"song","trackName":"Digits","artistName":"Young Thug","artistId":202020}"""

    @Test fun `artist lookup encodes provider id and removes valid artist header`() = runBlocking {
        val result = source(appleBody = """{"resultCount":2,"results":[$lookupHeader,$lookupSong]}""")
            .appleArtistSongs(202020)
        assertEquals("Digits", result.single().trackName)
        val url = requests.single().url
        assertEquals("/lookup", url.encodedPath); assertEquals("202020", url.queryParameter("id"))
        assertEquals("song", url.queryParameter("entity")); assertEquals("200", url.queryParameter("limit"))
        assertEquals("yes", url.queryParameter("explicit"))
        assertNull(url.queryParameter("term"))
    }

    @Test fun `artist lookup rejects wrong artist headers counts mixed rows and broken songs`() = runBlocking {
        val bodies = listOf(
            """{"resultCount":1,"results":[$lookupHeader,$lookupSong]}""",
            """{"results":[$lookupSong]}""",
            """{"results":[$lookupHeader,$lookupHeader,$lookupSong]}""",
            """{"results":[${lookupHeader.replace("202020", "999")},$lookupSong]}""",
            """{"results":[$lookupHeader,{"wrapperType":"collection"}]}""",
            """{"results":[$lookupHeader,${lookupSong.replace("Digits", " ")}]}""",
            """{"results":[$lookupHeader,${lookupSong.replace("song", "music-video")}]}"""
        )
        for (body in bodies) {
            try { source(appleBody = body).appleArtistSongs(202020); fail("invalid lookup accepted") }
            catch (_: com.squareup.moshi.JsonDataException) { }
        }
    }

    @Test fun `empty lookup is no results and invalid id never makes HTTP request`() = runBlocking {
        assertTrue(source().appleArtistSongs(202020).isEmpty())
        val before = requests.size
        try { source().appleArtistSongs(0); fail("invalid id accepted") } catch (_: IllegalArgumentException) { }
        assertEquals(before, requests.size)
    }

    @Test fun `artist lookup HTTP refusal is not retried`() = runBlocking {
        for (code in listOf(403, 429, 503)) {
            val before = requests.size
            try { source(appleCode = code).appleArtistSongs(202020); fail("HTTP failure accepted") }
            catch (error: retrofit2.HttpException) { assertEquals(code, error.code()) }
            assertEquals(before + 1, requests.size)
        }
    }

}
