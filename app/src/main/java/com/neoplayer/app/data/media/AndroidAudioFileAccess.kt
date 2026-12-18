package com.neoplayer.app.data.media

import android.app.RecoverableSecurityException
import android.content.Context
import android.content.IntentSender
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import android.provider.MediaStore
import java.io.File

sealed interface AudioDeleteResult {
    data object Deleted : AudioDeleteResult
    data class Consent(val sender: IntentSender) : AudioDeleteResult
    data class Failed(val reason: String) : AudioDeleteResult
}

enum class FileAction { DELETE, TRASH }
enum class FilePresence { PRESENT, ABSENT, TRASHED, UNKNOWN }

/** Android boundary separated from the durable operation policy for deterministic tests. */
interface AudioFileAccess {
    val sdk: Int
    fun isMediaUri(value: String): Boolean
    fun inspect(value: String): FilePresence
    fun delete(value: String): AudioDeleteResult
    fun request(values: List<String>, action: FileAction): IntentSender
}

class AndroidAudioFileAccess(
    private val context: Context,
    override val sdk: Int = Build.VERSION.SDK_INT
) : AudioFileAccess {
    private val resolver get() = context.contentResolver

    override fun isMediaUri(value: String): Boolean {
        val uri = Uri.parse(value)
        val parts = uri.pathSegments
        return uri.scheme == "content" && uri.authority == MediaStore.AUTHORITY && parts.size == 4 &&
            parts[0].isNotBlank() && parts[1] == "audio" && parts[2] == "media" &&
            (parts[3].toLongOrNull() ?: 0) > 0
    }

    override fun inspect(value: String): FilePresence = try {
        val uri = Uri.parse(value)
        when {
            isMediaUri(value) -> {
                val columns = if (sdk >= 30) arrayOf(MediaStore.MediaColumns._ID, MediaStore.MediaColumns.IS_TRASHED)
                    else arrayOf(MediaStore.MediaColumns._ID)
                // Explicitly include trashed rows: a normal query hides them even when not deleted.
                val cursor = if (sdk >= 30) resolver.query(uri, columns, android.os.Bundle().apply {
                    putInt(MediaStore.QUERY_ARG_MATCH_TRASHED, MediaStore.MATCH_INCLUDE)
                }, null) else resolver.query(uri, columns, null, null, null)
                cursor?.use {
                    if (!it.moveToFirst()) FilePresence.ABSENT
                    else if (sdk >= 30 && it.getInt(1) != 0) FilePresence.TRASHED else FilePresence.PRESENT
                } ?: FilePresence.UNKNOWN
            }
            uri.scheme == "file" && privateFile(uri) != null ->
                if (privateFile(uri)!!.isFile) FilePresence.PRESENT else FilePresence.ABSENT
            DocumentsContract.isDocumentUri(context, uri) -> resolver.query(uri,
                arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID), android.os.Bundle(), null)?.use {
                if (it.moveToFirst()) FilePresence.PRESENT else FilePresence.ABSENT
            } ?: FilePresence.UNKNOWN
            uri.scheme in setOf("content", "file") -> resolver.openAssetFileDescriptor(uri, "r")?.use {
                FilePresence.PRESENT
            } ?: FilePresence.UNKNOWN
            else -> FilePresence.UNKNOWN
        }
    } catch (_: Exception) { FilePresence.UNKNOWN }

    override fun request(values: List<String>, action: FileAction): IntentSender {
        require(sdk >= 30 && values.isNotEmpty() && values.size <= 500 && values.all(::isMediaUri))
        val uris = values.map(Uri::parse)
        // Keep the real runtime API guard even when tests inject a policy SDK.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            return when (action) {
                FileAction.DELETE -> MediaStore.createDeleteRequest(resolver, uris).intentSender
                FileAction.TRASH -> MediaStore.createTrashRequest(resolver, uris, true).intentSender
            }
        }
        throw UnsupportedOperationException("System batch operations require Android 11+")
    }

    override fun delete(value: String): AudioDeleteResult {
        val uri = Uri.parse(value)
        return try {
            val deleted = when {
                isMediaUri(value) -> resolver.delete(uri, null, null) > 0
                DocumentsContract.isDocumentUri(context, uri) -> {
                    val supported = resolver.query(uri, arrayOf(DocumentsContract.Document.COLUMN_FLAGS), android.os.Bundle(), null)?.use {
                        it.moveToFirst() && (it.getInt(0) and DocumentsContract.Document.FLAG_SUPPORTS_DELETE) != 0
                    } ?: false
                    if (!supported) return AudioDeleteResult.Failed("Document provider does not support deletion")
                    DocumentsContract.deleteDocument(resolver, uri)
                }
                uri.scheme == "file" -> {
                    val file = privateFile(uri) ?: return AudioDeleteResult.Failed("Shared file URI is not writable here; use the device file manager")
                    file.isFile && file.delete()
                }
                else -> return AudioDeleteResult.Failed("Unsupported URI; use the device file manager")
            }
            if (deleted) AudioDeleteResult.Deleted else AudioDeleteResult.Failed("Provider did not delete the file")
        } catch (error: SecurityException) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && sdk == 29 && error is RecoverableSecurityException) AudioDeleteResult.Consent(error.userAction.actionIntent.intentSender)
            else AudioDeleteResult.Failed("Permission denied; file was not deleted")
        } catch (_: Exception) { AudioDeleteResult.Failed("Storage or provider error; deletion not confirmed") }
    }

    /** Never fall back from a denied content URI to TrackEntity.filePath. */
    private fun privateFile(uri: Uri): File? {
        if (uri.scheme != "file") return null
        val file = File(uri.path ?: return null).canonicalFile
        val roots = listOfNotNull(context.filesDir, context.cacheDir) + context.getExternalFilesDirs(null).filterNotNull()
        return file.takeIf { target -> roots.any { root -> target.path.startsWith(root.canonicalPath + File.separator) } }
    }
}
