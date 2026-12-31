package com.aura.music

import com.aura.music.data.AuraHttpClient
import com.aura.music.data.JioSaavnProvider
import com.aura.music.data.NewPipeStreamResolver
import com.aura.music.data.YouTubeMusicProvider
import com.aura.music.domain.ProviderErrorKind
import com.aura.music.domain.ProviderException
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.junit.Assume.assumeTrue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.TimeUnit

class ProviderSmokeTest {
    private fun enabled(): Boolean = System.getProperty("aura.provider.smoke") == "true"

    private fun client(): OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    @Test fun `JioSaavn automation is blocked without authorization`() {
        assumeTrue(enabled())
        val provider = JioSaavnProvider(AuraHttpClient(client()))
        val error = runCatching { runBlocking { provider.searchSongs("Adele") } }.exceptionOrNull()
        println("JioSaavn authorization diagnostic: ${error?.message}")
        assertTrue("Expected an explicit authorization error", error is ProviderException)
        assertEquals(ProviderErrorKind.UNSUPPORTED, (error as ProviderException).kind)
        assertTrue(error.message.orEmpty().contains("No catalog, lyrics, or playback request was made"))
    }

    @Test fun `real YouTube Music catalog responds with usable metadata`() {
        assumeTrue(enabled())
        val httpClient = client()
        val provider = YouTubeMusicProvider(
            AuraHttpClient(httpClient),
            NewPipeStreamResolver(httpClient),
        )
        val tracks = runBlocking { provider.searchSongs("Adele") }
        println("YouTube Music catalog results: ${tracks.size}")
        assertTrue("Expected a real YouTube Music catalog response", tracks.isNotEmpty())
        assertTrue("Catalog tracks must include artist metadata", tracks.all { it.artist.isNotBlank() })
    }
}
