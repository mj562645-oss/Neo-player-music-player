package com.neoplayer.app.playback

import android.content.Context
import android.net.Uri
import java.io.InputStream
import java.nio.charset.Charset
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/** Bounded ID3 SYLT fallback for songs whose imported lyrics do not contain timed LRC. */
internal suspend fun readReplaySylt(context: Context, value: String): String? {
    val uri = Uri.parse(value)
    if (uri.scheme !in setOf("content", "file")) return null
    return context.contentResolver.openInputStream(uri)?.use { stream ->
        val header = ByteArray(10)
        if (!stream.readFullyOrFalse(header) || String(header, 0, 3, Charsets.ISO_8859_1) != "ID3") return@use null
        val length = synchsafe(header, 6) ?: return@use null
        if (length !in 1..1_048_576) return@use null
        currentCoroutineContext().ensureActive()
        val tag = ByteArray(length)
        if (!stream.readFullyOrFalse(tag)) return@use null
        parseReplaySylt(header + tag)
    }
}

private fun InputStream.readFullyOrFalse(buffer: ByteArray): Boolean {
    var offset = 0
    while (offset < buffer.size) {
        val count = read(buffer, offset, buffer.size - offset)
        if (count <= 0) return false
        offset += count
    }
    return true
}
private fun synchsafe(bytes: ByteArray, offset: Int): Int? {
    if (offset < 0 || offset + 4 > bytes.size) return null
    var result = 0
    for (i in offset until offset + 4) {
        val byte = bytes[i].toInt() and 255
        if (byte > 127) return null
        result = (result shl 7) or byte
    }
    return result
}
private fun unsigned32(bytes: ByteArray, offset: Int): Long =
    (0..3).fold(0L) { value, i -> (value shl 8) or (bytes[offset + i].toLong() and 255) }

/** Supports ordinary ID3v2.3/v2.4 millisecond SYLT. Unsupported tag/frame transforms fall back. */
internal fun parseReplaySylt(bytes: ByteArray): String? {
    if (bytes.size < 10 || bytes.size > 1_048_586 || String(bytes, 0, 3, Charsets.ISO_8859_1) != "ID3") return null
    val version = bytes[3].toInt()
    if (version !in 3..4 || bytes[5].toInt() != 0) return null
    val size = synchsafe(bytes, 6) ?: return null
    val end = 10 + size
    if (end > bytes.size) return null
    var offset = 10
    while (offset + 10 <= end) {
        val name = String(bytes, offset, 4, Charsets.ISO_8859_1)
        val length = if (version == 4) synchsafe(bytes, offset + 4)?.toLong() ?: return null else unsigned32(bytes, offset + 4)
        if (length <= 0 || length > end - offset - 10) return null
        val next = offset + 10 + length.toInt()
        if (name == "SYLT" && bytes[offset + 8].toInt() == 0 && bytes[offset + 9].toInt() == 0) {
            parseSyltBody(bytes.copyOfRange(offset + 10, next))?.let { return it }
        }
        offset = next
    }
    return null
}
private fun parseSyltBody(body: ByteArray): String? {
    if (body.size < 7 || body[4].toInt() != 2 || body[5].toInt() != 1) return null // ms, lyrics
    val encoding = body[0].toInt()
    if (encoding !in 0..3) return null
    val width = if (encoding == 1 || encoding == 2) 2 else 1
    var charset: Charset = when (encoding) {
        0 -> Charsets.ISO_8859_1
        1, 2 -> Charsets.UTF_16BE
        else -> Charsets.UTF_8
    }
    fun terminator(start: Int): Int? {
        var i = start
        while (i + width <= body.size) {
            if (body[i].toInt() == 0 && (width == 1 || body[i + 1].toInt() == 0)) return i
            i += width
        }
        return null
    }
    fun text(start: Int, end: Int): String {
        var from = start
        if (encoding == 1 && end - start >= 2) {
            val bom = ((body[start].toInt() and 255) shl 8) or (body[start + 1].toInt() and 255)
            if (bom == 0xfffe || bom == 0xfeff) {
                charset = if (bom == 0xfffe) Charsets.UTF_16LE else Charsets.UTF_16BE
                from += 2
            }
        }
        return String(body, from, end - from, charset).replace('\n', ' ').replace('\r', ' ').trim()
    }
    val descriptorEnd = terminator(6) ?: return null
    text(6, descriptorEnd) // May declare UTF-16 byte order for following entries.
    var offset = descriptorEnd + width
    val lines = mutableListOf<String>()
    while (offset < body.size && lines.size < 10_000) {
        val stop = terminator(offset) ?: return null
        if (stop + width + 4 > body.size) return null
        val phrase = text(offset, stop)
        val time = unsigned32(body, stop + width)
        if (phrase.isNotBlank()) lines += "[${time / 60_000}:${(time / 1000 % 60).toString().padStart(2, '0')}.${(time % 1000).toString().padStart(3, '0')}]$phrase"
        offset = stop + width + 4
    }
    return lines.takeIf { it.isNotEmpty() }?.joinToString("\n")
}
