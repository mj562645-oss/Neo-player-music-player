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
import com.example.data.media.OpenCatalogRepository
import java.io.IOException
import java.io.InputStream
import java.util.concurrent.TimeUnit
import kotlin.math.min
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response

/**
 * Hybrid DataSource.Factory for ExoPlayer:
 * - routes local URIs (`content://`, `file://`, `asset://`, `android.resource://`) to Android's
 *   DefaultDataSource,
 * - routes `http(s)://` audio through [NeoOkHttpStreamDataSource], which streams the licensed
 *   catalogue media servers with a normal browser User-Agent, ranges, and identity encoding.
 *
 * All remote audio here comes from providers that permit third-party playback (Deezer previews,
 * Jamendo / Openverse Creative-Commons tracks). No stream extraction of any kind happens here.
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
        /** Used only when a server declines to report a length; lets {@link read} end cleanly. */
        private const val UNKNOWN_LENGTH_WINDOW_BYTES = 1_572_864L

        /** Generic browser UA used for the one-shot retry when a CDN sniffs the client. */
        private const val UA_FALLBACK =
            "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/605.1.15 " +
                "(KHTML, like Gecko) Version/17.4 Safari/605.1.15"
    }

    private var currentDataSpec: DataSpec? = null
    private var currentUri: Uri? = null
    private var response: Response? = null
    private var inputStream: InputStream? = null
    private var opened = false

    private var resolvedUserAgent: String = OpenCatalogRepository.UA_DESKTOP
    private var currentPosition: Long = 0L
    private var totalResourceLength: Long = C.LENGTH_UNSET.toLong()
    private var bytesRemainingTotal: Long = C.LENGTH_UNSET.toLong()
    private var chunkBytesRemaining: Long = 0L

    override fun open(dataSpec: DataSpec): Long {
        transferInitializing(dataSpec)
        currentDataSpec = dataSpec
        val urlStr = dataSpec.uri.toString()
        currentUri = dataSpec.uri
        // Catalogue media servers (Deezer/Akamai, Jamendo, Openverse) are plain HTTP servers that
        // expect an ordinary browser client.
        resolvedUserAgent = OpenCatalogRepository.UA_DESKTOP
        currentPosition = dataSpec.position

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
            .url(baseUrl)
            .header("User-Agent", resolvedUserAgent)
            .header("Accept", "audio/*,*/*;q=0.8")
            // CRITICAL: media servers must send raw bytes. OkHttp otherwise advertises gzip,
            // the server gzips the body, and Content-Length / Content-Range no longer match the
            // byte count ExoPlayer expects -> silent stall or poisoned stream.
            .header("Accept-Encoding", "identity")

        if (currentPosition > 0L || requestedLength != C.LENGTH_UNSET.toLong()) {
            val endPart = if (requestedLength != C.LENGTH_UNSET.toLong() && requestedLength > 0L) {
                "${currentPosition + requestedLength - 1L}"
            } else {
                ""
            }
            reqBuilder.header("Range", "bytes=$currentPosition-$endPart")
        }

        var resp: Response = client.newCall(reqBuilder.build()).execute()

        // Some CDNs refuse an unfamiliar client. If the first attempt is refused, retry with the
        // fallback browser UA before failing the whole playback.
        if (!resp.isSuccessful && (resp.code == 403 || resp.code == 410 || resp.code == 400)) {
            val firstCode = resp.code
            resp.close()
            // A handful of CDNs sniff the UA; retry once with the generic desktop UA.
            val alternates = listOf(OpenCatalogRepository.UA_DESKTOP, UA_FALLBACK)
                .filter { it != resolvedUserAgent }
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
        chunkBytesRemaining = if (contentLen > 0L) contentLen else UNKNOWN_LENGTH_WINDOW_BYTES

        if (initialOpen) {
            bytesRemainingTotal = when {
                requestedLength != C.LENGTH_UNSET.toLong() -> requestedLength
                totalResourceLength > 0L -> (totalResourceLength - currentPosition).coerceAtLeast(0L)
                contentLen > 0L -> contentLen
                else -> C.LENGTH_UNSET.toLong()
            }
        }
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        if (bytesRemainingTotal == 0L) return C.RESULT_END_OF_INPUT

        val stream = inputStream ?: return C.RESULT_END_OF_INPUT
        val toRead = when {
            bytesRemainingTotal != C.LENGTH_UNSET.toLong() ->
                min(length.toLong(), bytesRemainingTotal).toInt()
            else -> length
        }

        val bytesRead = stream.read(buffer, offset, toRead)
        if (bytesRead == -1) {
            // The range the server gave us is exhausted. If the resource is longer than what we
            // received (a truncated response, or a range we did not ask for), continue from where
            // we are instead of ending playback early.
            if (totalResourceLength > 0L && currentPosition < totalResourceLength) {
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
