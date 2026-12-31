package com.aura.music.data

import com.aura.music.domain.ProviderErrorKind
import com.aura.music.domain.ProviderException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class HttpResult(val code: Int, val body: String, val headers: Map<String, List<String>>)

/** Small suspend HTTP transport with bounded retries, caching and in-flight de-duplication. */
class AuraHttpClient(private val client: OkHttpClient) {
    private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val cache = ConcurrentHashMap<String, Pair<Long, JsonElement>>()
    private val active = ConcurrentHashMap<String, Deferred<JsonElement>>()
    private val activeLock = Mutex()

    suspend fun getJson(
        url: String,
        headers: Map<String, String> = emptyMap(),
        cacheMinutes: Long = 5,
    ): JsonElement {
        val key = "GET|$url|$headers"
        cache[key]?.let { (expires, value) ->
            if (expires > System.currentTimeMillis()) return value
            cache.remove(key)
        }
        val deferred = activeLock.withLock {
            active[key] ?: scope.async {
                val result = requestWithRetry(Request.Builder().url(url).get().applyHeaders(headers).build(), key)
                json.parseToJsonElement(result.body)
            }.also { active[key] = it }
        }
        return try {
            deferred.await().also { value ->
                if (cacheMinutes > 0) cache[key] = System.currentTimeMillis() + cacheMinutes * 60_000 to value
            }
        } finally {
            active.remove(key, deferred)
        }
    }

    suspend fun getText(url: String, headers: Map<String, String> = emptyMap()): String =
        requestWithRetry(Request.Builder().url(url).get().applyHeaders(headers).build(), "TEXT|$url").body

    suspend fun postJson(
        url: String,
        body: JsonObject,
        headers: Map<String, String> = emptyMap(),
    ): JsonElement {
        val request = Request.Builder().url(url)
            .post(body.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
            .applyHeaders(headers)
            .build()
        return requestWithRetry(request, "POST|$url|$body").let { json.parseToJsonElement(it.body) }
    }

    private suspend fun requestWithRetry(request: Request, key: String): HttpResult {
        var lastError: Throwable? = null
        for (attempt in 0..2) {
            try {
                val result = execute(request)
                if (result.code in 200..299) return result
                val kind = when {
                    result.code == 429 -> ProviderErrorKind.RATE_LIMIT
                    result.code == 408 || result.code >= 500 -> ProviderErrorKind.NETWORK
                    else -> ProviderErrorKind.UNAVAILABLE
                }
                val error = ProviderException("Provider returned HTTP ${result.code}", kind)
                if (kind != ProviderErrorKind.NETWORK && kind != ProviderErrorKind.RATE_LIMIT || attempt == 2) throw error
                lastError = error
            } catch (error: ProviderException) {
                if (error.kind != ProviderErrorKind.NETWORK && error.kind != ProviderErrorKind.RATE_LIMIT || attempt == 2) throw error
                lastError = error
            } catch (error: IOException) {
                if (attempt == 2) throw ProviderException("Network request failed", ProviderErrorKind.NETWORK, error)
                lastError = error
            }
            if (attempt < 2) delay(300L * (1 shl attempt))
        }
        throw ProviderException("Request failed: ${key.substringBefore('|')}", ProviderErrorKind.NETWORK, lastError)
    }

    private suspend fun execute(request: Request): HttpResult = suspendCancellableCoroutine { continuation ->
        val call = client.newCall(request)
        continuation.invokeOnCancellation { call.cancel() }
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, error: IOException) {
                continuation.resumeWithException(error)
            }

            override fun onResponse(call: Call, response: Response) {
                response.use {
                    val result = HttpResult(
                        code = it.code,
                        body = it.body?.string().orEmpty(),
                        headers = it.headers.toMultimap(),
                    )
                    continuation.resume(result)
                }
            }
        })
    }

    private fun Request.Builder.applyHeaders(headers: Map<String, String>): Request.Builder = apply {
        headers.forEach { (name, value) -> header(name, value) }
        header("Accept", "application/json")
    }

    fun parse(value: String): JsonElement = json.parseToJsonElement(value)
}
