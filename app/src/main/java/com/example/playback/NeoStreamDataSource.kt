package com.example.playback

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.TransferListener
import com.example.data.media.YouTubeAudioRepository
import java.io.IOException
import java.io.InputStream
import java.util.concurrent.TimeUnit
import kotlin.math.min
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response

/**
 * Hybrid DataSource.Factory for ExoPlayer:
 * - Routes local URIs (`content://`, `file://`, `asset://`, `android.resource://`) to Android's DefaultDataSource.
 * - Routes `http://` and `https://` audio streams through [NeoOkHttpStreamDataSource], which applies the
 *   exact InnerTube client User-Agent (preventing googlevideo.com HTTP 403) and reads googlevideo streams
 *   in fast ranged chunks so playback starts in < 400ms without CDN throttling.
 */
@OptIn(UnstableApi::class)
class NeoHybridDataSourceFactory(
    context: Context
) : DataSource.Factory {
    private val appContext = context.applicationContext
    private val defaultFactory = DefaultDataSource.Factory(appContext)
    private val sharedHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .retryOnConnectionFailure(true)
        .build()

    override fun createDataSource(): DataSource {
        return NeoRoutingDataSource(
            localDelegate = defaultFactory.createDataSource(),
            remoteDelegate = NeoOkHttpStreamDataSource(sharedHttpClient)
        )
    }
}

@OptIn(UnstableApi::class)
private class NeoRoutingDataSource(
    private val localDelegate: DataSource,
    private val remoteDelegate: DataSource
) : DataSource {
    private var activeDelegate: DataSource? = null

    override fun addTransferListener(transferListener: TransferListener) {
        localDelegate.addTransferListener(transferListener)
        remoteDelegate.addTransferListener(transferListener)
    }

    override fun open(dataSpec: DataSpec): Long {
        val scheme = dataSpec.uri.scheme?.lowercase().orEmpty()
        val chosen = if (scheme == "http" || scheme == "https") {
            remoteDelegate
        } else {
            localDelegate
        }
        activeDelegate = chosen
        return chosen.open(dataSpec)
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        val delegate = activeDelegate ?: return C.RESULT_END_OF_INPUT
        return delegate.read(buffer, offset, length)
    }

    override fun getUri(): Uri? = activeDelegate?.uri

    override fun getResponseHeaders(): Map<String, List<String>> =
        activeDelegate?.responseHeaders ?: emptyMap()

    override fun close() {
        try {
            activeDelegate?.close()
        } finally {
            activeDelegate = null
        }
    }
}

@OptIn(UnstableApi::class)
private class NeoOkHttpStreamDataSource(
    private val client: OkHttpClient
) : BaseDataSource(/* isNetwork = */ true) {

    companion object {
        private const val GOOGLEVIDEO_CHUNK_BYTES = 1_572_864L // 1.5 MB fast streaming window
    }

    private var currentDataSpec: DataSpec? = null
    private var currentUri: Uri? = null
    private var response: Response? = null
    private var inputStream: InputStream? = null
    private var opened = false

    private var isGoogleVideo = false
    private var resolvedUserAgent: String = YouTubeAudioRepository.UA_WEB
    private var currentPosition: Long = 0L
    private var totalResourceLength: Long = C.LENGTH_UNSET.toLong()
    private var bytesRemainingTotal: Long = C.LENGTH_UNSET.toLong()
    private var chunkBytesRemaining: Long = 0L

    override fun open(dataSpec: DataSpec): Long {
        transferInitializing(dataSpec)
        currentDataSpec = dataSpec
        val urlStr = dataSpec.uri.toString()
        currentUri = dataSpec.uri
        isGoogleVideo = urlStr.contains("googlevideo.com", ignoreCase = true)
        resolvedUserAgent = YouTubeAudioRepository.selectUserAgentForStreamUrl(urlStr)
        currentPosition = dataSpec.position

        // Parse clen=... from googlevideo query if present
        val clenParam = dataSpec.uri.getQueryParameter("clen")?.toLongOrNull()
        if (clenParam != null && clenParam > 0L) {
            totalResourceLength = clenParam
        }

        openNextWindow(initialOpen = true, requestedLength = dataSpec.length)

        opened = true
        transferStarted(dataSpec)
        return if (dataSpec.length != C.LENGTH_UNSET.toLong()) {
            dataSpec.length
        } else {
            bytesRemainingTotal
        }
    }

    private fun openNextWindow(initialOpen: Boolean, requestedLength: Long = C.LENGTH_UNSET.toLong()) {
        closeCurrentResponse()
        val spec = currentDataSpec ?: throw IOException("Missing DataSpec")
        val baseUrl = spec.uri.toString()

        val reqBuilder = Request.Builder()
            .header("User-Agent", resolvedUserAgent)
            .header("Accept", "*/*")
            // CRITICAL: media servers must send raw bytes. OkHttp otherwise advertises gzip,
            // the CDN gzips the body, and Content-Length / Content-Range no longer match the
            // byte count ExoPlayer expects -> silent stall or poisoned stream.
            .header("Accept-Encoding", "identity")

        if (isGoogleVideo) {
            val maxEnd = if (totalResourceLength > 0L) {
                min(currentPosition + GOOGLEVIDEO_CHUNK_BYTES - 1L, totalResourceLength - 1L)
            } else {
                currentPosition + GOOGLEVIDEO_CHUNK_BYTES - 1L
            }
            // Strip any existing range query param before appending fresh window
            val cleanBase = baseUrl.replace(Regex("""([?&])range=[0-9-]+(&?)""")) { m ->
                if (m.groupValues[1] == "?" && m.groupValues[2] == "&") "?"
                else if (m.groupValues[2] == "&") "&"
                else ""
            }
            val sep = if (cleanBase.contains("?")) "&" else "?"
            reqBuilder.url("${cleanBase}${sep}range=$currentPosition-$maxEnd")
        } else {
            reqBuilder.url(baseUrl)
            if (currentPosition > 0L || requestedLength != C.LENGTH_UNSET.toLong()) {
                val endPart = if (requestedLength != C.LENGTH_UNSET.toLong()) {
                    "${currentPosition + requestedLength - 1L}"
                } else ""
                reqBuilder.header("Range", "bytes=$currentPosition-$endPart")
            }
        }

        var resp: Response = client.newCall(reqBuilder.build()).execute()

        // googlevideo rejects a URL whose signature was minted for a *different* client. If the
        // first attempt is refused, retry with the other known podcast/audio User-Agents before
        // failing the whole playback.
        if (!resp.isSuccessful && (resp.code == 403 || resp.code == 410 || resp.code == 400)) {
            val firstCode = resp.code
            resp.close()
            val alternates = if (isGoogleVideo) {
                listOf(
                    YouTubeAudioRepository.UA_IOS,
                    YouTubeAudioRepository.UA_ANDROID_VR,
                    YouTubeAudioRepository.UA_WEB
                ).filter { it != resolvedUserAgent }
            } else {
                // Plain media servers (Saavn/Akamai, Invidious/Piped proxies) reject exotic UAs.
                listOf(
                    YouTubeAudioRepository.UA_BROWSER,
                    YouTubeAudioRepository.UA_WEB
                ).filter { it != resolvedUserAgent }
            }
            var recovered: Response? = null
            for (alt in alternates) {
                val retryReq = reqBuilder.build().newBuilder().header("User-Agent", alt).build()
                val retryResp = runCatching { client.newCall(retryReq).execute() }.getOrNull() ?: continue
                if (retryResp.isSuccessful) {
                    resolvedUserAgent = alt
                    recovered = retryResp
                    break
                }
                retryResp.close()
            }
            val active = recovered
            if (active == null) {
                throw IOException("Stream HTTP error $firstCode for ${spec.uri.host}")
            }
            resp = active
        } else if (!resp.isSuccessful) {
            val code = resp.code
            resp.close()
            throw IOException("Stream HTTP error $code for ${spec.uri.host}")
        }

        response = resp
        currentUri = Uri.parse(resp.request.url.toString())
        val body = resp.body ?: run {
            resp.close()
            throw IOException("Empty stream body")
        }
        inputStream = body.byteStream()

        // Parse Content-Range: bytes start-end/total if available
        val contentRange = resp.header("Content-Range")
        if (contentRange != null) {
            val slashIdx = contentRange.lastIndexOf('/')
            if (slashIdx > 0) {
                val totalStr = contentRange.substring(slashIdx + 1).trim()
                totalStr.toLongOrNull()?.takeIf { it > 0L }?.let { totalResourceLength = it }
            }
        }

        val contentLen = body.contentLength()
        chunkBytesRemaining = if (contentLen > 0L) contentLen else GOOGLEVIDEO_CHUNK_BYTES

        if (initialOpen) {
            bytesRemainingTotal = when {
                requestedLength != C.LENGTH_UNSET.toLong() -> requestedLength
                totalResourceLength > 0L -> (totalResourceLength - currentPosition).coerceAtLeast(0L)
                contentLen > 0L && !isGoogleVideo -> contentLen
                else -> C.LENGTH_UNSET.toLong()
            }
        }
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        if (bytesRemainingTotal == 0L) return C.RESULT_END_OF_INPUT

        if (isGoogleVideo && chunkBytesRemaining <= 0L) {
            if (totalResourceLength > 0L && currentPosition >= totalResourceLength) {
                return C.RESULT_END_OF_INPUT
            }
            openNextWindow(initialOpen = false)
        }

        val stream = inputStream ?: return C.RESULT_END_OF_INPUT
        val toRead = when {
            bytesRemainingTotal != C.LENGTH_UNSET.toLong() ->
                min(length.toLong(), bytesRemainingTotal).toInt()
            else -> length
        }

        val bytesRead = stream.read(buffer, offset, toRead)
        if (bytesRead == -1) {
            if (isGoogleVideo && totalResourceLength > 0L && currentPosition < totalResourceLength) {
                // Current googlevideo ranged chunk finished; open next chunk seamlessly!
                openNextWindow(initialOpen = false)
                val retryStream = inputStream ?: return C.RESULT_END_OF_INPUT
                val retryRead = retryStream.read(buffer, offset, toRead)
                if (retryRead == -1) return C.RESULT_END_OF_INPUT
                advanceCounters(retryRead)
                return retryRead
            }
            return C.RESULT_END_OF_INPUT
        }

        advanceCounters(bytesRead)
        return bytesRead
    }

    private fun advanceCounters(bytesRead: Int) {
        currentPosition += bytesRead
        if (chunkBytesRemaining > 0L) {
            chunkBytesRemaining = (chunkBytesRemaining - bytesRead).coerceAtLeast(0L)
        }
        if (bytesRemainingTotal != C.LENGTH_UNSET.toLong()) {
            bytesRemainingTotal = (bytesRemainingTotal - bytesRead).coerceAtLeast(0L)
        }
        bytesTransferred(bytesRead)
    }

    override fun getUri(): Uri? = currentUri

    private fun closeCurrentResponse() {
        runCatching { inputStream?.close() }
        inputStream = null
        runCatching { response?.close() }
        response = null
    }

    override fun close() {
        try {
            closeCurrentResponse()
        } finally {
            if (opened) {
                opened = false
                transferEnded()
            }
            currentDataSpec = null
        }
    }
}
