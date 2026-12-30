package com.neoplayer.app.data.media

import android.content.Context
import android.net.Uri
import com.neoplayer.app.data.local.TrackEntity
import java.io.InputStream

/** Explicit ID3 TBPM only, not beat detection. At most 256 KiB read, no file copy/decoder/network. */
object LocalTempoTags {
    const val MAX_TAG_BYTES = 256 * 1024
    fun read(context: Context, track: TrackEntity): Double? = runCatching {
        if(track.mimeType !in setOf("audio/mpeg","audio/mp3")) return null
        context.contentResolver.openInputStream(Uri.parse(track.contentUri))?.use(::parse)
    }.getOrNull()

    fun parse(stream: InputStream): Double? {
        fun read(size: Int): ByteArray {
            val out=ByteArray(size); var total=0
            while(total<size) { val n=stream.read(out,total,size-total); if(n<=0) return out.copyOf(total); total+=n }
            return out
        }
        val header=read(10)
        if(header.size != 10 || String(header,0,3,Charsets.ISO_8859_1) != "ID3") return null
        val version=header[3].toInt()
        if(version !in 3..4 || (header[5].toInt() and 0xC0) != 0) return null // unsupported extended/unsynchronised tags
        fun sync(bytes: ByteArray, offset: Int): Int? {
            var n=0
            repeat(4) { val b=bytes[offset+it].toInt() and 255; if(b>=128) return null; n=(n shl 7) or b }
            return n
        }
        val size=sync(header,6) ?: return null
        val data=read(size.coerceAtMost(MAX_TAG_BYTES)); var pos=0
        while(pos+10<=data.size) {
            val id=String(data,pos,4,Charsets.ISO_8859_1)
            val length=if(version==4) sync(data,pos+4) ?: return null else {
                val n=(0..3).fold(0L) { acc,i -> (acc shl 8) or (data[pos+4+i].toLong() and 255) }
                if(n>MAX_TAG_BYTES) return null else n.toInt()
            }
            if(length<=0 || length>data.size-pos-10) return null
            if(id=="TBPM") {
                // Reject compression/encryption/grouping instead of misreading a flagged payload.
                if(data[pos+8].toInt()!=0 || data[pos+9].toInt()!=0) return null
                val encoding=when(data[pos+10].toInt()) { 0 -> Charsets.ISO_8859_1; 1 -> Charsets.UTF_16; 2 -> Charsets.UTF_16BE; 3 -> Charsets.UTF_8; else -> return null }
                return String(data,pos+11,length-1,encoding).trim('\u0000',' ','\n','\r').toDoubleOrNull()?.takeIf { it.isFinite() && it in 30.0..300.0 }
            }
            pos+=10+length
        }
        return null
    }
}
