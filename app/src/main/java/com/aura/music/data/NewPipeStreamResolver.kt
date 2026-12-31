package com.aura.music.data

import com.aura.music.domain.ProviderErrorKind
import com.aura.music.domain.ProviderException
import com.aura.music.domain.ResolvedStream
import com.aura.music.domain.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.RequestBody.Companion.toRequestBody
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Request
import org.schabi.newpipe.extractor.downloader.Response as NewPipeResponse
import org.schabi.newpipe.extractor.services.youtube.YoutubeService
import org.schabi.newpipe.extractor.stream.StreamInfo
import java.io.IOException
import java.util.concurrent.atomic.AtomicBoolean

/** OkHttp transport required by NewPipe Extractor. Requests remain on NewPipe's worker thread. */
private class OkHttpDownloader(private val client: OkHttpClient) : Downloader() {
    override fun execute(request: Request): NewPipeResponse {
        val builder = okhttp3.Request.Builder().url(request.url())
        request.headers().forEach { (name, values) -> values.forEach { builder.addHeader(name, it) } }
        val body = request.dataToSend()?.toRequestBody() ?: ByteArray(0).toRequestBody()
        val outgoing = when (request.httpMethod().uppercase()) {
            "GET" -> builder.get()
            "HEAD" -> builder.head()
            "POST" -> builder.post(body)
            else -> throw IOException("Unsupported NewPipe HTTP method: ${request.httpMethod()}")
        }
        return client.newCall(outgoing.build()).execute().use { response ->
            NewPipeResponse(
                response.code,
                response.message,
                response.headers.toMultimap(),
                response.body?.string().orEmpty(),
                response.request.url.toString(),
            )
        }
    }
}

/** Maintained extractor adapter. It never invents a stream and never bypasses access controls. */
class NewPipeStreamResolver(private val client: OkHttpClient) {
    private val initialized = AtomicBoolean(false)
    private val downloader = OkHttpDownloader(client)

    suspend fun resolve(track: Track): ResolvedStream = withContext(Dispatchers.IO) {
        if (track.providerId.isBlank()) throw ProviderException("Missing YouTube video identifier.", ProviderErrorKind.INVALID_RESPONSE)
        try {
            if (initialized.compareAndSet(false, true)) NewPipe.init(downloader)
            val info = StreamInfo.getInfo(
                YoutubeService(0),
                "https://www.youtube.com/watch?v=${track.providerId}",
            )
            val candidates = info.audioStreams.filter { stream ->
                stream.isUrl && stream.content.startsWith("https://")
            }
            val selected = candidates.maxByOrNull { it.averageBitrate }
                ?: throw ProviderException(
                    "NewPipe could not find a compatible audio stream; the track may require an unsupported account or protection mechanism.",
                    ProviderErrorKind.UNSUPPORTED,
                )
            val url = selected.content
            if (!url.startsWith("https://")) throw ProviderException("Extractor returned an unsafe URL.", ProviderErrorKind.INVALID_RESPONSE)
            ResolvedStream(
                track = track,
                url = url,
                mimeType = selected.format?.mimeType,
                bitrateKbps = selected.averageBitrate.takeIf { it > 0 }?.div(1000),
                // NewPipe does not expose a reliable sample-rate field on every stream.
                sampleRateHz = null,
                headers = mapOf("User-Agent" to "AURA-Music/1.0 (Android)"),
            )
        } catch (error: ProviderException) {
            throw error
        } catch (error: Exception) {
            throw ProviderException(
                "YouTube playback is unavailable for this recording. NewPipe reported: ${error.message?.take(160).orEmpty()}",
                ProviderErrorKind.UNSUPPORTED,
                error,
            )
        }
    }
}
