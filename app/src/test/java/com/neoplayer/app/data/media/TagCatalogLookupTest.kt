package com.neoplayer.app.data.media

import java.io.IOException
import java.net.SocketTimeoutException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class TagCatalogLookupTest {
    private class Source : TagCatalogSource {
        val calls = mutableListOf<String>()
        var appleCall: suspend (String) -> List<ITunesTrackItem> = { emptyList() }
        var artistCall: suspend (Long) -> List<ITunesTrackItem> = { emptyList() }
        override suspend fun appleArtistSongs(artistId: Long): List<ITunesTrackItem> {
            calls += "artist:$artistId"; return artistCall(artistId)
        }
        var deezerCall: suspend (String) -> List<DeezerTrackItem> = { emptyList() }
        override suspend fun apple(query: String): List<ITunesTrackItem> {
            calls += "apple:$query"; return appleCall(query)
        }
        override suspend fun deezer(query: String): List<DeezerTrackItem> {
            calls += "deezer:$query"; return deezerCall(query)
        }
    }
    private val apple = ITunesTrackItem(trackName = "Digits", artistName = "Young Thug")
    private val deezer = DeezerTrackItem(title = "Digits", artist = DeezerArtist(name = "Young Thug"))

    @Test fun `valid empty searches are complete and distinct from failure`() = runTest {
        val matches = TagCatalogLookup(Source()).search(listOf("song"))
        val report = CandidateSearchReport(emptyList(), matches.failures)
        assertTrue(report.isComplete); assertNull(report.notice)
    }

    @Test fun `Apple first Deezer second with trimmed unique bounded queries`() = runTest {
        val source = Source()
        TagCatalogLookup(source).search(listOf(" one ", "one", "two", "three", "four", " "))
        assertEquals(listOf("apple:one", "apple:two", "apple:three", "deezer:one", "deezer:two", "deezer:three"), source.calls)
    }

    @Test fun `blank queries do not contact either provider`() = runTest {
        val source = Source(); TagCatalogLookup(source).search(listOf("", " "))
        assertTrue(source.calls.isEmpty())
    }

    @Test fun `Apple offline preserves Deezer fallback without saying no match`() = runTest {
        val source = Source().apply {
            appleCall = { throw IOException("private URL or query must not be displayed") }
            deezerCall = { listOf(deezer) }
        }
        val result = TagCatalogLookup(source).search(listOf("song", "artist"))
        assertEquals(listOf(deezer, deezer), result.deezer)
        assertEquals(CatalogFailureKind.UNREACHABLE, result.failures.single().kind)
        assertEquals(1, source.calls.count { it.startsWith("apple:") })
        val notice = CandidateSearchReport(emptyList(), result.failures).notice!!
        assertTrue(notice.contains("unreachable")); assertFalse(notice.contains("no match", true))
        assertFalse(notice.contains("private URL"))
    }

    @Test fun `one healthy empty provider cannot disguise the other provider failure`() = runTest {
        val source = Source().apply { appleCall = { throw IOException() } }
        val result = TagCatalogLookup(source).search(listOf("song"))
        assertFalse(CandidateSearchReport(emptyList(), result.failures).isComplete)
    }

    @Test fun `later Apple failure preserves earlier rows and still runs Deezer`() = runTest {
        val source = Source().apply {
            appleCall = { if (it == "one") listOf(apple) else throw IOException() }
            deezerCall = { listOf(deezer) }
        }
        val result = TagCatalogLookup(source).search(listOf("one", "two", "three"))
        assertEquals(listOf(apple), result.apple)
        assertEquals(3, result.deezer.size)
        assertEquals(1, result.failures.size)
    }

    @Test fun `provider budgets retain partial results and reserve time for fallback`() = runTest {
        val source = Source().apply {
            appleCall = { if (it == "one") listOf(apple) else { delay(20000); emptyList() } }
            deezerCall = { listOf(deezer) }
        }
        val result = TagCatalogLookup(source).search(listOf("one", "two"))
        assertEquals(10000L, testScheduler.currentTime)
        assertEquals(listOf(apple), result.apple)
        assertEquals(2, result.deezer.size)
        assertEquals(CatalogFailureKind.TIMEOUT, result.failures.single().kind)
    }

    @Test fun `both unreachable and both timeouts stay failures not empty success`() = runTest {
        val offline = Source().apply {
            appleCall = { throw IOException() }; deezerCall = { throw IOException() }
        }
        assertEquals(2, TagCatalogLookup(offline).search(listOf("song")).failures.size)
        val slow = Source().apply {
            appleCall = { awaitCancellation() }; deezerCall = { awaitCancellation() }
        }
        val result = TagCatalogLookup(slow).search(listOf("song"))
        assertEquals(16000L, testScheduler.currentTime)
        assertTrue(result.failures.all { it.kind == CatalogFailureKind.TIMEOUT })
    }

    @Test fun `external cancellation propagates and never starts fallback`() = runTest {
        val entered = CompletableDeferred<Unit>()
        val source = Source().apply { appleCall = { entered.complete(Unit); awaitCancellation() } }
        val job = async { TagCatalogLookup(source).search(listOf("song")) }
        entered.await(); job.cancelAndJoin()
        assertTrue(job.isCancelled)
        assertEquals(listOf("apple:song"), source.calls)
    }

    @Test fun `pacer serializes simultaneous callers using monotonic start times`() = runTest {
        val pacer = AppleSearchPacer(nowMs = { testScheduler.currentTime })
        val starts = mutableListOf<Long>()
        val jobs = List(3) { async { pacer.call { starts += testScheduler.currentTime } } }
        jobs.forEach { it.await() }
        assertEquals(listOf(0L, 3100L, 6200L), starts)
    }

    @Test fun `failed and cancelled paced calls do not burst or poison lock`() = runTest {
        val pacer = AppleSearchPacer(nowMs = { testScheduler.currentTime })
        try { pacer.call { throw IOException() } } catch (_: IOException) { }
        val cancelled = async { pacer.call { fail("cancelled waiter must not call HTTP") } }
        runCurrent(); cancelled.cancelAndJoin()
        var calledAt = -1L
        pacer.call { calledAt = testScheduler.currentTime }
        assertEquals(3100L, calledAt)
    }

    @Test fun `socket timeout has a retry message not a no match message`() {
        val failure = TagCatalogLookup.classify(TagCatalogProvider.APPLE, SocketTimeoutException())
        assertEquals(CatalogFailureKind.TIMEOUT, failure.kind)
        assertTrue(failure.message.contains("timed out"))
    }
    @Test fun `artist id selection is exact positive and unambiguous`() {
        val row = apple.copy(artistId = 42)
        assertEquals(42L, selectAppleArtistId(listOf(row, row), " young thug "))
        for (rows in listOf(emptyList(), listOf(row.copy(artistId = null)), listOf(row.copy(artistId = 0)),
                listOf(row, row.copy(artistId = 43)), listOf(row, row.copy(artistId = null)),
                listOf(row.copy(artistName = "Young Thug Tribute")))) {
            assertNull(selectAppleArtistId(rows, "Young Thug"))
        }
        assertNull(selectAppleArtistId(listOf(row.copy(artistName = "Unknown Artist")), "Unknown Artist"))
    }

    @Test fun `artist lookup replaces artist text slot without adding requests`() = runTest {
        val source = Source().apply {
            appleCall = { if (it == "Young Thug Digits") listOf(apple.copy(trackName = "Other", artistId = 42)) else emptyList() }
            artistCall = { assertEquals(42L, it); listOf(apple) }
        }
        val result = TagCatalogLookup(source).search(listOf("Young Thug Digits", "Young Thug", "Digits"), "Young Thug")
        assertTrue(result.failures.isEmpty()); assertTrue(result.apple.contains(apple))
        assertEquals(listOf("apple:Young Thug Digits", "artist:42", "apple:Digits",
            "deezer:Young Thug Digits", "deezer:Young Thug", "deezer:Digits"), source.calls)
    }

    @Test fun `ambiguous ids retain normal artist search`() = runTest {
        val source = Source().apply { appleCall = { listOf(apple.copy(artistId = 42), apple.copy(artistId = 43)) } }
        TagCatalogLookup(source).search(listOf("combined", "Young Thug", "Digits"), "Young Thug")
        assertTrue(source.calls.contains("apple:Young Thug")); assertFalse(source.calls.any { it.startsWith("artist:") })
    }

    @Test fun `manual searches do not infer artist context from result names`() = runTest {
        val source = Source().apply { appleCall = { listOf(apple.copy(artistId = 42)) } }
        TagCatalogLookup(source).search(listOf("combined", "Young Thug"))
        assertFalse(source.calls.any { it.startsWith("artist:") })
    }

    @Test fun `failed artist lookup retains combined results and Deezer without retry`() = runTest {
        val source = Source().apply {
            appleCall = { listOf(apple.copy(artistId = 42)) }
            artistCall = { throw IOException() }; deezerCall = { listOf(deezer) }
        }
        val result = TagCatalogLookup(source).search(listOf("combined", "Young Thug", "Digits"), "Young Thug")
        assertEquals(1, result.apple.size); assertEquals(3, result.deezer.size)
        assertEquals(CatalogFailureKind.UNREACHABLE, result.failures.single().kind)
        assertEquals(listOf("apple:combined", "artist:42"), source.calls.take(2))
        assertFalse(source.calls.contains("apple:Digits")); assertFalse(source.calls.contains("apple:Young Thug"))
    }

    @Test fun `artist lookup shares original provider deadline`() = runTest {
        val source = Source().apply {
            appleCall = { listOf(apple.copy(artistId = 42)) }; artistCall = { awaitCancellation() }
        }
        val result = TagCatalogLookup(source).search(listOf("combined", "Young Thug"), "Young Thug")
        assertEquals(10000L, testScheduler.currentTime)
        assertEquals(1, result.apple.size); assertEquals(CatalogFailureKind.TIMEOUT, result.failures.single().kind)
        assertTrue(source.calls.contains("deezer:combined"))
    }

    @Test fun `external cancellation during lookup propagates before Deezer`() = runTest {
        val entered = CompletableDeferred<Unit>()
        val source = Source().apply {
            appleCall = { listOf(apple.copy(artistId = 42)) }
            artistCall = { entered.complete(Unit); awaitCancellation() }
        }
        val job = async { TagCatalogLookup(source).search(listOf("combined", "Young Thug"), "Young Thug") }
        entered.await(); job.cancelAndJoin()
        assertTrue(job.isCancelled); assertEquals(listOf("apple:combined", "artist:42"), source.calls)
    }

}
