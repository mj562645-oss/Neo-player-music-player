package com.neoplayer.app.data.media

import android.util.AtomicFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File

/** Transient, bounded app-private UI cache, never a library/playlist/consent owner.
 * Bundles contain only UUID references. Missing/corrupt/evicted snapshots fail closed.
 * Every file is immutable and atomically published; an in-flight reference cannot load stale IDs.
 */
class SongUiSnapshotStore(private val directory: File) {
    private val mutex = Mutex()
    suspend fun saveSelection(value: SongSelection): String = withContext(Dispatchers.IO) { mutex.withLock {
        require(value.restoreReference == null)
        write(value.checkpointKey,value)
        value.checkpointKey
    } }
    suspend fun saveCollection(ids: List<Long>): String = withContext(Dispatchers.Default) {
        saveSelection(SongSelection(sourceIds=ids.filter { it>0 }.distinct()))
    }
    suspend fun load(reference: String): SongSelection? = withContext(Dispatchers.IO) { mutex.withLock {
        val file = file(reference) ?: return@withLock null
        if(!file.isFile || file.length() !in 1..MAX_FILE_BYTES) return@withLock null
        runCatching {
            DataInputStream(file.inputStream().buffered()).use { input ->
                require(input.readInt()==VERSION)
                val source = readIds(input)
                val selected = readIds(input).toSet()
                val playlist = input.readLong().takeIf { it>0 }
                val active = input.readBoolean()
                val key = input.readUTF()
                val membership=source.toHashSet()
                require(input.read()==-1 && selected.all { it in membership })
                SongSelection(source,selected,playlist,active,key)
            }
        }.getOrNull()
    } }
    private fun write(reference: String, value: SongSelection) {
        require(value.sourceIds.size<=MAX_IDS && value.selectedIds.size<=MAX_IDS)
        directory.mkdirs()
        val destination = requireNotNull(file(reference))
        if(destination.exists()) return
        val atomic = AtomicFile(destination)
        val out = atomic.startWrite()
        try {
            val data=DataOutputStream(out)
            data.writeInt(VERSION)
            writeIds(data,value.sourceIds);writeIds(data,value.selectedIds.toList())
            data.writeLong(value.playlistId ?: -1);data.writeBoolean(value.active);data.writeUTF(value.sourceKey.take(512))
            data.flush();atomic.finishWrite(out)
        } catch(t: Throwable) { atomic.failWrite(out);throw t }
        val latest=directory.listFiles()?.filter { it!=destination }?.maxOfOrNull { it.lastModified() } ?: 0
        destination.setLastModified(maxOf(System.currentTimeMillis(),latest+1))
        var bytes=directory.listFiles()?.sumOf { it.length() } ?: 0
        val files=directory.listFiles()?.filter { it.extension=="bin" }?.sortedByDescending { it.lastModified() }.orEmpty()
        files.forEachIndexed { i,f ->
            if(f!=destination && (i>=MAX_FILES || bytes>MAX_CACHE_BYTES)) { val size=f.length();if(f.delete()) bytes-=size }
        }
    }
    private fun file(reference: String): File? = if(REFERENCE.matches(reference)) File(directory,"$reference.bin") else null
    private fun writeIds(out: DataOutputStream, ids: List<Long>) {
        out.writeInt(ids.size);ids.forEach { require(it>0);out.writeLong(it) }
    }
    private fun readIds(input: DataInputStream): List<Long> {
        val count=input.readInt();require(count in 0..MAX_IDS)
        val ids=List(count) { input.readLong().also { require(it>0) } };require(ids.distinct().size==ids.size)
        return ids
    }
    companion object {
        const val MAX_IDS=250_000
        const val MAX_FILES=64
        const val MAX_CACHE_BYTES=32L*1024*1024
        const val MAX_FILE_BYTES=MAX_IDS*16L+4096
        private const val VERSION=1
        private val REFERENCE=Regex("[a-f0-9]{8}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{12}")
    }
}
