package com.neoplayer.app.playback

import android.app.Application
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.neoplayer.app.data.local.*
import com.neoplayer.app.ui.stats.replayPreviewStart
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class HookDetectorTest {
    @Test fun `final five hundred milliseconds fade smoothly to silence`() {
        assertEquals(1f, replayFadeGain(15_000), 0f)
        assertEquals(1f, replayFadeGain(500), 0f)
        assertEquals(0.5f, replayFadeGain(250), 0f)
        assertEquals(0f, replayFadeGain(0), 0f)
        assertEquals(0f, replayFadeGain(-1), 0f)
    }
    @Test fun `structural fallback handles short unknown and long media`() {
        assertEquals(0L, replayPreviewStart(-1)); assertEquals(0L, replayPreviewStart(44_999))
        assertEquals(25_000L, replayPreviewStart(45_000)); assertEquals(64_000L, replayPreviewStart(200_000)); assertEquals(75_000L, replayPreviewStart(900_000))
    }
    @Test fun `repeated chorus block wins over unique verse`() {
        val lrc = "[00:10]we sing this chorus\n[00:14]all of us together\n[00:55]a unique little verse\n[01:10]we sing this chorus\n[01:14]all of us together"
        assertEquals(68_500L, lyricsHookStart(lrc, 120_000))
    }
    @Test fun `density finds fifteen second word cluster with natural lead in`() {
        assertEquals(58_500L, lyricsHookStart("[00:31]one\n[01:00]many more words in this line\n[01:04]and even more words to sing\n[01:29]quiet", 120_000))
    }
    @Test fun `lyrics absent outside middle or untimed return no guess`() {
        assertNull(lyricsHookStart("just a chorus", 120_000))
        assertNull(lyricsHookStart("[00:05]intro\n[01:59]outro", 120_000))
        assertNull(lyricsHookStart("[00:15]some text", 30_000))
    }
    @Test fun `energy chooses strongest complete fifteen second window`() {
        assertEquals(40_000L, energyHookStart(List(40) { 0.01 } + List(60) { 0.9 } + List(40) { 0.01 }, 30_000))
    }
    @Test fun `silence invalid samples and partial windows are rejected`() {
        assertNull(energyHookStart(List(59) { 1.0 }, 0))
        assertNull(energyHookStart(List(60) { 0.0 }, 0))
        assertNull(energyHookStart(List(60) { Double.NaN }, 0))
        assertNull(energyHookStart(List(60) { Double.POSITIVE_INFINITY }, 0))
    }
    @Test fun `transient punch breaks equal rms ties`() {
        val steady = List(60) { 0.5 }
        val punch = List(60) { if (it % 2 == 0) 0.0 else kotlin.math.sqrt(0.5) }
        assertTrue(energyHookStart(steady + punch, 0)!! > 0L)
    }
    private fun database() = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Application>(), NeoPlayerDatabase::class.java)
        .allowMainThreadQueries().build()
    private suspend fun song(db: NeoPlayerDatabase): TrackEntity {
        val track = TrackEntity(title = "Track", artist = "Artist", album = "Album", contentUri = "content://media/external/audio/media/1", durationMs = 120_000)
        return track.copy(id = db.trackDao().insertTrack(track))
    }
    @Test fun `lyrics take priority and cache survives detector recreation`() = runBlocking {
        val db = database()
        try {
            val t = song(db)
            db.lyricsDao().upsertLyrics(LyricsEntity(t.id, syncedLrc = "[01:00]one lovely chorus"))
            val detector = HookDetector(ApplicationProvider.getApplicationContext(), db) { error("PCM must not run") }
            assertEquals(58_500L, detector.detect(t))
            db.lyricsDao().deleteLyrics(t.id)
            assertEquals(58_500L, HookDetector(ApplicationProvider.getApplicationContext(), db) { error("Use cache") }.detect(t))
            assertEquals(58_500L, db.trackDao().getTrackById(t.id)!!.catchyStartMs)
        } finally { db.close() }
    }
    @Test fun `successful energy result is cached without overwriting metadata`() = runBlocking {
        val db = database()
        try {
            val t = song(db); var scans = 0
            val detector = HookDetector(ApplicationProvider.getApplicationContext(), db) { scans++; 45_000L }
            assertEquals(45_000L, detector.detect(t)); assertEquals(45_000L, detector.detect(t))
            assertEquals(1, scans); assertEquals(t.title, db.trackDao().getTrackById(t.id)!!.title)
        } finally { db.close() }
    }
    @Test fun `provider failure fallback is not permanently cached`() = runBlocking {
        val db = database()
        try {
            val t = song(db)
            assertEquals(38_400L, HookDetector(ApplicationProvider.getApplicationContext(), db) { null }.detect(t))
            assertNull(db.trackDao().getTrackById(t.id)!!.catchyStartMs)
        } finally { db.close() }
    }
    @Test fun `cancellation never becomes a cached fallback`() = runBlocking {
        val db = database()
        try {
            val t = song(db)
            try { HookDetector(ApplicationProvider.getApplicationContext(), db) { throw CancellationException("cancel") }.detect(t); fail("Expected cancellation") }
            catch (_: CancellationException) { }
            assertNull(db.trackDao().getTrackById(t.id)!!.catchyStartMs)
        } finally { db.close() }
    }
    @Test fun `cache write rejects changed file identity`() = runBlocking {
        val db = database()
        try {
            val t = song(db)
            db.trackDao().cacheHook(t.id, "content://different", t.durationMs, 0, 0, 50_000)
            assertNull(db.trackDao().getTrackById(t.id)!!.catchyStartMs)
        } finally { db.close() }
    }
}
