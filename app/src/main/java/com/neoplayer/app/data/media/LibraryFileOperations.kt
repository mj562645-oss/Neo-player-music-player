package com.neoplayer.app.data.media

import android.content.IntentSender
import androidx.room.withTransaction
import com.neoplayer.app.data.local.FileOperationEntity
import com.neoplayer.app.data.local.NeoPlayerDatabase
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

sealed interface FileOperationProgress {
    data class Consent(val operationId: String, val sender: IntentSender, val requestToken: String) : FileOperationProgress
    data class Message(val text: String) : FileOperationProgress
}

/** One application-owned file-operation coordinator, sharing the scanner's mutation boundary. */
class LibraryFileOperations(
    private val db: NeoPlayerDatabase,
    private val scanner: MediaStoreScanner,
    private val access: AudioFileAccess,
    private val onConfirmedDelete: suspend (String, Long) -> Unit = { _, _ -> }
) {
    private val mutex = Mutex()
    private val ledger get() = db.fileOperationDao()
    val pending = ledger.observeActive()
    val excluded = db.trackDao().observeExcludedTracks()

    suspend fun removeFromNeo(ids: List<Long>): FileOperationProgress = withContext(Dispatchers.IO) {
        mutex.withLock { scanner.withLibraryMutation {
            if (ledger.active().isNotEmpty()) return@withLibraryMutation FileOperationProgress.Message("Finish the pending file operation first")
            val rows = ids.distinct().mapNotNull { db.trackDao().getTrackById(it) }.filterNot { it.isExcluded }
            db.withTransaction {
                db.trackDao().setExcluded(rows.map { it.id }, true)
                refreshProjections()
            }
            FileOperationProgress.Message("Removed ${rows.size} song(s) from Neo. Files untouched; restore in Settings.")
        } }
    }

    suspend fun restoreRemoved(): FileOperationProgress = withContext(Dispatchers.IO) {
        mutex.withLock { scanner.withLibraryMutation {
            if (ledger.active().isNotEmpty()) return@withLibraryMutation FileOperationProgress.Message("Finish the pending file operation first")
            val rows = db.trackDao().getTrackedTracksOnce().filter { it.isExcluded }
            db.withTransaction {
                for (row in rows) {
                    val state = when (access.inspect(row.contentUri)) {
                        FilePresence.PRESENT -> LibraryAvailability.AVAILABLE
                        FilePresence.ABSENT -> LibraryAvailability.MISSING
                        FilePresence.TRASHED -> "TRASHED"
                        FilePresence.UNKNOWN -> LibraryAvailability.UNREADABLE
                    }
                    db.trackDao().setAvailability(row.id, state)
                }
                db.trackDao().setExcluded(rows.map { it.id }, false)
                refreshProjections()
            }
            FileOperationProgress.Message("Restored ${rows.size} removed song(s). Deleted or inaccessible files stay unavailable.")
        } }
    }

    suspend fun start(ids: List<Long>, action: FileAction): FileOperationProgress = withContext(Dispatchers.IO) {
        mutex.withLock { scanner.withLibraryMutation {
            if (ledger.active().isNotEmpty()) return@withLibraryMutation FileOperationProgress.Message("A file operation is pending. Continue or cancel it first.")
            val op = UUID.randomUUID().toString()
            val selected = ids.distinct().mapNotNull { db.trackDao().getTrackById(it) }
            val targets=selected.map { access.identity(it.contentUri) }.toSet()
            // Same physical MediaStore item can have audio/file/document aliases in legacy imports.
            // Never deduplicate by fingerprint: different copies are different physical files.
            val rows = (selected + db.trackDao().getTrackedTracksOnce().filter { access.identity(it.contentUri) in targets }).distinctBy { it.id }
            if (rows.isEmpty()) return@withLibraryMutation FileOperationProgress.Message("No local songs to process")
            val now = System.currentTimeMillis()
            ledger.insert(rows.mapIndexed { index, row -> FileOperationEntity(op, row.id, row.contentUri, action.name, index, createdAt = now,targetUri=access.resolve(row.contentUri)) })
            advance(op)
        } }
    }

    /** Callback is bound to a persisted ID, never to an ephemeral Compose list of track IDs. */
    suspend fun consentResult(id: String, granted: Boolean, requestToken: String): FileOperationProgress = withContext(Dispatchers.IO) {
        mutex.withLock { scanner.withLibraryMutation {
            val waiting = ledger.active().filter { it.operationId == id && it.state == "AWAITING_CONSENT" && it.message == requestToken }
            if (waiting.isEmpty()) return@withLibraryMutation FileOperationProgress.Message("This file request has already finished")
            for (item in waiting) {
                when {
                    !granted -> ledger.update(item.copy(state = "DENIED", message = "System request cancelled or denied"))
                    !identityStillMatches(item) -> ledger.update(item.copy(state = "FAILED", message = "File identity changed; select it again"))
                    access.sdk >= 30 -> verifySystemResult(item)
                    else -> {
                        val aliases=ledger.forOperation(id).filter { it.state=="READY" && access.identity(target(it))==access.identity(target(item)) }
                        attemptDirect(item, allowConsent = false)
                        if(ledger.forOperation(id).any { it.trackId==item.trackId && it.state=="SUCCEEDED" }) {
                            aliases.forEach { alias -> if(identityStillMatches(alias)) complete(alias) }
                        }
                    }
                }
            }
            if (!granted) ledger.active().filter { it.operationId == id }.forEach {
                ledger.update(it.copy(state = "CANCELLED", message = "Remaining batch cancelled"))
            }
            advance(id)
        } }
    }

    /** Explicit user action after process death/event loss. Never automatically deletes on startup. */
    suspend fun continuePending(): FileOperationProgress = withContext(Dispatchers.IO) {
        mutex.withLock { scanner.withLibraryMutation {
            val active = ledger.active()
            val id = active.firstOrNull()?.operationId
                ?: return@withLibraryMutation FileOperationProgress.Message("No pending file operation")
            for (saved in active) {
                val item=if(saved.targetUri.isBlank()) saved.copy(targetUri=access.resolve(saved.contentUri)).also { ledger.update(it) } else saved
                when (item.state) {
                    "EXECUTING" -> ledger.update(item.copy(state = "FAILED", message = "Interrupted; outcome unknown. Rescan before retrying."))
                    "AWAITING_CONSENT" -> {
                        // An Android 11+ dialog may have completed before its callback was lost.
                        if (access.sdk >= 30 && identityStillMatches(item) && systemCompleted(item)) complete(item)
                        else ledger.update(item.copy(state = "READY"))
                    }
                }
            }
            advance(id)
        } }
    }

    suspend fun cancelPending(): FileOperationProgress = withContext(Dispatchers.IO) {
        mutex.withLock { scanner.withLibraryMutation {
            val active = ledger.active()
            for (item in active) {
                // Cancellation cannot undo a system operation that already succeeded.
                if (item.state == "AWAITING_CONSENT" && access.sdk >= 30 && identityStillMatches(item) && systemCompleted(item)) complete(item)
                else ledger.update(item.copy(state = "CANCELLED", message = "Cancelled; no further file changes requested"))
            }
            active.firstOrNull()?.let { summary(it.operationId) } ?: FileOperationProgress.Message("No pending file operation")
        } }
    }

    private suspend fun advance(id: String): FileOperationProgress {
        val identities=ledger.forOperation(id).associate { it.trackId to access.identity(target(it)) }
        for (item in ledger.forOperation(id).filter { it.state == "READY" }) {
            if (ledger.forOperation(id).none { it.trackId == item.trackId && it.state == "READY" }) continue
            if (!identityStillMatches(item)) {
                ledger.update(item.copy(state = "FAILED", message = "File identity changed; select it again")); continue
            }
            val action = FileAction.valueOf(item.action)
            val presence=access.inspect(target(item))
            if (presence == FilePresence.ABSENT || (presence==FilePresence.TRASHED && action==FileAction.TRASH)) {
                ledger.update(item.copy(state = "FAILED", message = "File is missing, trashed, disconnected or inaccessible")); continue
            }
            if (access.sdk >= 30 && access.isMediaUri(target(item))) {
                val batch = ledger.forOperation(id).filter { it.state == "READY" && it.action == item.action &&
                    access.isMediaUri(target(it)) && identityStillMatches(it) && access.inspect(target(it)) != FilePresence.ABSENT }
                    .groupBy { identities[it.trackId] }.values.take(500).flatten()
                if(batch.isEmpty()) {
                    ledger.update(item.copy(state="FAILED",message="File changed while preparing the system request"));continue
                }
                try {
                    val sender = access.request(batch.distinctBy { access.identity(target(it)) }.map { target(it) }, action)
                    val token = UUID.randomUUID().toString()
                    db.withTransaction { batch.forEach { ledger.update(it.copy(state = "AWAITING_CONSENT", message = token)) } }
                    return consentProgress(id, sender)
                } catch (cancel: CancellationException) { throw cancel }
                catch (_: Exception) {
                    batch.forEach { ledger.update(it.copy(state = "FAILED", message = "System request could not be opened")) }
                }
            } else if (action == FileAction.TRASH) {
                ledger.update(item.copy(state = "FAILED", message = "Trash requires Android 11+ MediaStore audio. Choose Delete explicitly instead."))
            } else {
                val consent = attemptDirect(item, allowConsent = true)
                if (consent != null) return consentProgress(id, consent)
                if(ledger.forOperation(id).any { it.trackId==item.trackId && it.state=="SUCCEEDED" }) {
                    // Already confirmed absent: remove all aliases without deleting the file twice.
                    ledger.forOperation(id).filter { it.state=="READY" && identities[it.trackId]==identities[item.trackId] }
                        .forEach { alias -> if(identityStillMatches(alias)) complete(alias) }
                }
            }
        }
        return summary(id)
    }

    private suspend fun attemptDirect(item: FileOperationEntity, allowConsent: Boolean): IntentSender? {
        ledger.update(item.copy(state = "EXECUTING"))
        return when (val result = access.delete(target(item))) {
            AudioDeleteResult.Deleted -> {
                if(access.inspect(target(item))==FilePresence.ABSENT) complete(item)
                else ledger.update(item.copy(state="FAILED",message="Provider reported deletion but absence could not be verified; file kept in Neo"))
                null
            }
            is AudioDeleteResult.Failed -> { ledger.update(item.copy(state = "FAILED", message = result.reason)); null }
            is AudioDeleteResult.Consent -> {
                if (allowConsent) { ledger.update(item.copy(state = "AWAITING_CONSENT", message = UUID.randomUUID().toString())); result.sender }
                else { ledger.update(item.copy(state = "FAILED", message = "Permission was not granted; file kept")); null }
            }
        }
    }

    private fun target(item: FileOperationEntity)=item.targetUri.ifBlank { item.contentUri }

    private suspend fun identityStillMatches(item: FileOperationEntity): Boolean =
        db.trackDao().getTrackById(item.trackId)?.contentUri == item.contentUri

    private fun systemCompleted(item: FileOperationEntity): Boolean = when (FileAction.valueOf(item.action)) {
        FileAction.DELETE -> access.inspect(target(item)) == FilePresence.ABSENT
        FileAction.TRASH -> access.inspect(target(item)) == FilePresence.TRASHED
    }

    private suspend fun verifySystemResult(item: FileOperationEntity) {
        if (systemCompleted(item)) complete(item)
        else ledger.update(item.copy(state = "FAILED", message = "System did not confirm the requested file change"))
    }

    private suspend fun complete(item: FileOperationEntity) {
        // OS deletion is already confirmed. Evict decoder/queue occurrences before deleting Room rows.
        val removed=db.trackDao().getTrackById(item.trackId)
        if (item.action == FileAction.DELETE.name && identityStillMatches(item)) {
            try { onConfirmedDelete(item.contentUri, item.trackId) }
            catch(cancel: CancellationException) { throw cancel }
            catch(error: Exception) { android.util.Log.w("NeoFileDelete","Playback eviction callback failed; Room invalidation will evict the deleted item",error) }
        }
        db.withTransaction {
            if (!identityStillMatches(item)) {
                ledger.update(item.copy(state = "FAILED", message = "File identity changed during operation"))
                return@withTransaction
            }
            if (item.action == FileAction.TRASH.name) db.trackDao().setAvailability(item.trackId, "TRASHED")
            else {
                db.playlistDao().removeDeletedTrack(item.trackId)
                db.lyricsDao().deleteLyrics(item.trackId)
                db.intelligenceDao().deleteFeatures(item.trackId)
                db.downloadDao().detachDeletedFile(item.trackId,item.contentUri,target(item),System.currentTimeMillis())
                db.trackDao().deleteTracksByIds(listOf(item.trackId))
                db.queueDao().pruneUnavailable()
            }
            ledger.update(item.copy(state = "SUCCEEDED", message = if (item.action == "TRASH") "Moved to device trash" else "Deleted from device"))
        }
        if(item.action==FileAction.DELETE.name && db.trackDao().getTrackById(item.trackId)==null) {
            scanner.cleanupDeletedArtwork(removed?.artworkUri)
        }
    }

    private suspend fun consentProgress(id: String, sender: IntentSender): FileOperationProgress.Consent {
        db.withTransaction { refreshProjections() }
        val token = ledger.active().first { it.operationId == id && it.state == "AWAITING_CONSENT" }.message
        return FileOperationProgress.Consent(id, sender, token)
    }

    private suspend fun refreshProjections() {
        db.queueDao().pruneUnavailable()
        scanner.rebuildAlbumsAndArtists()
    }

    private suspend fun summary(id: String): FileOperationProgress.Message {
        db.withTransaction { refreshProjections() }
        val rows = ledger.forOperation(id)
        val ok = rows.count { it.state == "SUCCEEDED" }
        val denied = rows.count { it.state == "DENIED" || it.state == "CANCELLED" }
        val failed = rows.count { it.state == "FAILED" }
        val action = if (rows.firstOrNull()?.action == "TRASH") "trashed" else "deleted"
        val reason = rows.firstOrNull { it.state == "FAILED" }?.message
        return FileOperationProgress.Message("$ok/${rows.size} file(s) $action · $denied cancelled/denied · $failed failed" +
            (reason?.let { ". $it" } ?: ""))
    }
}
