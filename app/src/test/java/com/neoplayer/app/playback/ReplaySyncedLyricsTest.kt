package com.neoplayer.app.playback

import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import org.junit.Assert.*
import org.junit.Test

class ReplaySyncedLyricsTest {
    private fun sync(size: Int) = byteArrayOf(((size shr 21) and 127).toByte(), ((size shr 14) and 127).toByte(), ((size shr 7) and 127).toByte(), (size and 127).toByte())
    private fun tag(version: Int = 3, encoding: Int = 3, unit: Int = 2): ByteArray {
        val data = ByteArrayOutputStream()
        DataOutputStream(data).use { out ->
            out.writeByte(encoding); out.writeBytes("eng"); out.writeByte(unit); out.writeByte(1)
            val charset = if (encoding == 1) Charsets.UTF_16 else Charsets.UTF_8
            fun text(value: String) { out.write(value.toByteArray(charset)); out.writeByte(0); if (encoding == 1) out.writeByte(0) }
            text("")
            text("we sing this chorus"); out.writeInt(60_000)
            text("we sing this chorus"); out.writeInt(90_000)
        }
        val body = data.toByteArray()
        val frame = ByteArrayOutputStream()
        DataOutputStream(frame).use { out ->
            out.writeBytes("SYLT")
            if (version == 4) out.write(sync(body.size)) else out.writeInt(body.size)
            out.writeShort(0); out.write(body)
        }
        val payload = frame.toByteArray()
        return "ID3".toByteArray() + byteArrayOf(version.toByte(), 0, 0) + sync(payload.size) + payload
    }
    @Test fun `id3 version three millisecond sylt feeds the lyrics hook detector`() {
        val lrc = parseReplaySylt(tag())!!
        assertTrue(lrc.contains("[1:00.000]we sing this chorus"))
        assertEquals(58_500L, lyricsHookStart(lrc, 180_000))
    }
    @Test fun `id3 version four synchsafe frames are supported`() {
        assertTrue(parseReplaySylt(tag(version = 4))!!.contains("[1:30.000]"))
    }
    @Test fun `utf sixteen lyrics retain word boundaries`() {
        assertTrue(parseReplaySylt(tag(encoding = 1))!!.contains("we sing this chorus"))
    }
    @Test fun `mpeg frame timestamps are not misread as milliseconds`() {
        assertNull(parseReplaySylt(tag(unit = 1)))
    }
    @Test fun `truncated corrupt and unsupported tags are rejected`() {
        assertNull(parseReplaySylt(byteArrayOf()))
        val valid = tag()
        assertNull(parseReplaySylt(valid.copyOf(valid.size - 1)))
        assertNull(parseReplaySylt(valid.copyOf().apply { this[5] = 64 }))
        assertNull(parseReplaySylt(valid.copyOf().apply { this[6] = (-1).toByte() }))
    }
}
