package com.aura.music

import com.aura.music.data.AuraHttpClient
import com.aura.music.data.JioSaavnProvider
import com.aura.music.data.NewPipeStreamResolver
import com.aura.music.data.YouTubeMusicProvider
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.junit.Assume.assumeTrue
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.TimeUnit

class ProviderSmokeTest {
    private fun enabled(): Boolean = System.getProperty("aura.provider.smoke") == "true"

    private fun client(): OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    @Test fun `real JioSaavn catalog responds with usable metadata`() {
        assumeTrue(enabled())
        val provider = JioSaavnProvider(AuraHttpClient(client()))
        val tracks = runBlocking { provider.searchSongs("Adele") }
        println("JioSaavn catalog results: ${tracks.size}")
        assertTrue("Expected a real JioSaavn catalog response", tracks.isNotEmpty())
        assertTrue("Catalog tracks must include artist metadata", tracks.all { it.artist.isNotBlank() })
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
