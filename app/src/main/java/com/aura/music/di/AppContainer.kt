package com.aura.music.di

import android.content.Context
import com.aura.music.data.AuraDatabase
import com.aura.music.data.AuraHttpClient
import com.aura.music.data.GoogleAccountManager
import com.aura.music.data.JioSaavnProvider
import com.aura.music.data.LibraryRepository
import com.aura.music.data.LyricsRepository
import com.aura.music.data.LocalMusicImporter
import com.aura.music.data.MusicRepository
import com.aura.music.data.NewPipeStreamResolver
import com.aura.music.data.SettingsRepository
import com.aura.music.data.YouTubeMusicProvider
import com.aura.music.domain.ProviderRegistry
import com.aura.music.playback.PlaybackManager
import com.aura.music.playback.SpectrumAnalyzer
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

class AppContainer(context: Context) {
    private val appContext = context.applicationContext
    val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .addInterceptor { chain ->
            val request = chain.request().newBuilder()
                .header("User-Agent", chain.request().header("User-Agent") ?: "AURA-Music/1.0 (Android)")
                .build()
            chain.proceed(request)
        }
        .build()
    val http = AuraHttpClient(httpClient)
    val database: AuraDatabase by lazy { AuraDatabase.build(appContext) }
    val library: LibraryRepository by lazy { LibraryRepository(database) }
    val settings: SettingsRepository by lazy { SettingsRepository(appContext) }
    val account: GoogleAccountManager by lazy { GoogleAccountManager(appContext) }
    val localImporter: LocalMusicImporter by lazy { LocalMusicImporter(appContext) }
    val analysis: SpectrumAnalyzer by lazy { SpectrumAnalyzer() }
    val lyrics: LyricsRepository by lazy { LyricsRepository(http, library) }
    val music: MusicRepository by lazy {
        val resolver = NewPipeStreamResolver(httpClient)
        val providers = ProviderRegistry(listOf(
            JioSaavnProvider(http),
            YouTubeMusicProvider(http, resolver),
        ))
        MusicRepository(providers, library)
    }
    val playback: PlaybackManager by lazy {
        PlaybackManager(appContext, music, library, analysis)
    }
}
