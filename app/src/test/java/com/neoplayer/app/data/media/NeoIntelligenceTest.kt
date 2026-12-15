package com.neoplayer.app.data.media

import com.neoplayer.app.data.local.*
import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayInputStream

class NeoIntelligenceTest {
    private val now=100L*86_400_000
    private fun track(id: Long, artist: String="A")=TrackEntity(id=id,title="Song $id",artist=artist,album="Album",genre="Jazz",durationMs=100000,contentUri="content://fixture/$id")
    private fun rank(tracks: List<TrackEntity>, request: PlaylistRequest=PlaylistRequest(), stats: List<ListeningStatsEntity> = emptyList(), features: List<TrackFeatureEntity> = emptyList()) =
        OfflineNeoIntelligence.generate(request,IntelligenceInput(tracks,stats,features,now))
    @Test fun `outputs accessible unique local identities only`() {
        assertEquals(listOf(1L),rank(listOf(track(1),track(1),track(-1),track(2).copy(isExcluded=true),track(3).copy(availability="MISSING"))).map { it.track.id })
    }
    @Test fun `ranking deterministic with stable tie break and no shuffle`() {
        val tracks=(1L..50).map { track(it,"Artist $it") }
        assertEquals(rank(tracks),rank(tracks.reversed()))
        assertEquals(30,rank(tracks).size)
    }
    @Test fun `favourite influences ranking with evidence`() {
        val out=rank(listOf(track(1,"B"),track(2).copy(isFavourite=true)))
        assertEquals(2L,out.first().track.id);assertTrue(out.first().reasons.any { it.contains("favourite") })
    }
    @Test fun `measured completions replays rank above repeated skips`() {
        val out=rank(listOf(track(1),track(2)),stats=listOf(ListeningStatsEntity(1,plays=4,skips=4),ListeningStatsEntity(2,plays=4,completions=4,replays=2)))
        assertEquals(2L,out.first().track.id);assertTrue(out.first().reasons.any { it.contains("completions") })
    }
    @Test fun `legacy lifetime count is not measured completion evidence`() {
        val out=rank(listOf(track(1).copy(playCount=9999),track(2)))
        assertFalse(out.any { row -> row.reasons.any { it.contains("completions") } })
        assertEquals(0.0,out.first().score,0.01)
    }
    @Test fun `forgotten requires prior interest and thirty days absence`() {
        val tracks=listOf(track(1).copy(isFavourite=true),track(2),track(3).copy(playCount=1,lastPlayedAt=now-1000))
        assertEquals(listOf(1L),rank(tracks,PlaylistRequest(kind="forgotten")).map { it.track.id })
    }
    @Test fun `unknown tempo and energy are never imputed`() {
        assertTrue(rank(listOf(track(1)),PlaylistRequest(minTempo=90.0,maxTempo=120.0)).isEmpty())
        assertTrue(rank(listOf(track(1)),PlaylistRequest(minEnergy=0.5)).isEmpty())
    }
    @Test fun `known tempo filters include provenance`() {
        val out=rank(listOf(track(1),track(2)),PlaylistRequest(minTempo=90.0,maxTempo=120.0),features=listOf(TrackFeatureEntity(1,"sig",tempoBpm=100.0,provenance="local ID3 TBPM")))
        assertEquals(1L,out.single().track.id);assertTrue(out.single().reasons.any { it.contains("TBPM") })
    }
    @Test fun `radio seed relationships and exclude window are respected`() {
        val tracks=listOf(track(1),track(2),track(3,"B").copy(genre="Rock"))
        assertEquals(listOf(2L,3L),rank(tracks,PlaylistRequest(kind="radio",seedIds=setOf(1),exclude=setOf(1))).map { it.track.id })
    }
    @Test fun `sparse tags do not invent mood`() {
        val t=track(1).copy(genre="Other")
        assertEquals("",OfflineNeoIntelligence.mood(t))
        assertEquals("",NeoSonicCurator.classifyTrack(t).moodTag)
    }
    @Test fun `explicit prompt filters and supported natural language parse`() {
        val r=LocalPlaylistParser.parse("happy favourites artist:Alice; genre:Pop; bpm:90-120; limit:12;")
        assertTrue(r.issues.isEmpty());assertEquals("happy",r.mood);assertEquals("Alice",r.artist)
        assertEquals(90.0,r.minTempo!!,0.01);assertEquals(12,r.limit);assertTrue(r.favouritesOnly)
    }
    @Test fun `ambiguous unknown prompts fail visibly rather than pretend generation`() {
        val r=LocalPlaylistParser.parse("sound exactly like an imaginary cloud song")
        assertTrue(r.issues.isNotEmpty());assertTrue(rank(listOf(track(1)),r).isEmpty())
    }
    @Test fun `invalid ranges and limits are rejected`() {
        for(prompt in listOf("bpm:200-100;","energy:0.3-8;","limit:999;","bpm:NaN-120;","")) assertTrue(LocalPlaylistParser.parse(prompt).issues.isNotEmpty())
    }
    @Test fun `mood and text filters never widen to unrelated fallback`() {
        assertTrue(rank(listOf(track(1)),PlaylistRequest(artist="Absent")).isEmpty())
        assertTrue(rank(listOf(track(1)),PlaylistRequest(mood="energetic")).isEmpty())
    }
    @Test fun `explicit bpm tag parses but malformed and oversized frames do not`() {
        fun bytes(value: String): ByteArray {
            val payload=byteArrayOf(0)+value.toByteArray()
            val size=payload.size
            val frame="TBPM".toByteArray()+byteArrayOf(0,0,0,size.toByte(),0,0)+payload
            return "ID3".toByteArray()+byteArrayOf(3,0,0,0,0,0,frame.size.toByte())+frame
        }
        assertEquals(123.0,LocalTempoTags.parse(ByteArrayInputStream(bytes("123")))!!,0.01)
        assertNull(LocalTempoTags.parse(ByteArrayInputStream(bytes("fast"))))
        assertNull(LocalTempoTags.parse(ByteArrayInputStream(bytes("9999"))))
        assertNull(LocalTempoTags.parse(ByteArrayInputStream(bytes("123").copyOf(12))))
    }
    @Test fun `non mp3 and unsupported id3 headers have no fabricated bpm`() {
        assertNull(LocalTempoTags.parse(ByteArrayInputStream("RIFFxxxxWAVE".toByteArray())))
        assertNull(LocalTempoTags.parse(ByteArrayInputStream(byteArrayOf(73,68,51,2,0,0,0,0,0,0))))
    }
    @Test fun `tempo reader obeys hard read bound on untrusted tag size`() {
        val bytes="ID3".toByteArray()+byteArrayOf(3,0,0,127,127,127,127)
        var count=0
        val stream=object : java.io.InputStream() {
            override fun read(): Int { val v=if(count<bytes.size) bytes[count].toInt() and 255 else 0; count++;return v }
        }
        assertNull(LocalTempoTags.parse(stream));assertEquals(10+LocalTempoTags.MAX_TAG_BYTES,count)
    }

    @Test fun `artist and genre preference transfers to unplayed related tracks`() {
        val favourite=track(1).copy(isFavourite=true)
        val related=track(2)
        val unrelated=track(3,"B").copy(genre="Rock")
        val out=rank(listOf(favourite,related,unrelated),PlaylistRequest(kind="discovery",exclude=setOf(1)))
        assertEquals(2L,out.first().track.id)
        assertTrue(out.first().reasons.any { it.contains("Artist related") })
    }

    @Test fun `primary mood tag takes precedence over secondary metadata mood`() {
        assertEquals("sad",OfflineNeoIntelligence.mood(track(1).copy(moodTag="Sad Vibes · Chill & Unwind",genre="Ambient")))
        assertEquals("energetic",OfflineNeoIntelligence.mood(track(2).copy(moodTag="Workout & Hype · Sad Vibes")))
    }

    @Test fun `retained mixes immediately omit missing and excluded tracks after failed refresh`() {
        val a=track(1);val b=track(2);val c=track(3)
        val mix=NeoGeneratedMix("saved","Saved","OFFLINE","Snapshot","Local",listOf(a,b,c),mapOf(1L to listOf("why"),2L to listOf("why")))
        val output=accessibleMixes(listOf(mix),listOf(a,b.copy(availability="MISSING"),c.copy(isExcluded=true)))
        assertEquals(listOf(1L),output.single().tracks.map { it.id });assertEquals(setOf(1L),output.single().explanations.keys)
        assertTrue(accessibleMixes(listOf(mix),emptyList()).isEmpty())
    }
    @Test fun `retained mixes refresh metadata without changing cached selection order`() {
        val a=track(1);val b=track(2)
        val mix=NeoGeneratedMix("saved","Saved","OFFLINE","Snapshot","Local",listOf(b,a,b))
        val output=accessibleMixes(listOf(mix),listOf(a,b.copy(title="Updated",contentUri="content://fixture/moved"))).single()
        assertEquals(listOf(2L,1L),output.tracks.map { it.id });assertEquals("Updated",output.tracks.first().title)
        assertEquals("content://fixture/moved",output.tracks.first().contentUri)
    }

}
