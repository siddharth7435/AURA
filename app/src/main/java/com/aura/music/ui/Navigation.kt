package com.aura.music.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.aura.music.domain.ProviderId

@Composable
fun AuraApp(viewModel: MainViewModel) {
    val navController = rememberNavController()
    val backEntry by navController.currentBackStackEntryAsState()
    val route = backEntry?.destination?.route.orEmpty()
    val playback by viewModel.playback.collectAsState()
    val analysis by viewModel.analysis.collectAsState()
    val lyrics by viewModel.lyricsDetail.collectAsState()
    val message by viewModel.message.collectAsState()
    val snackbar = remember { SnackbarHostState() }
    val googleLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        viewModel.handleGoogleResult(result.data)
    }
    val topLevel = setOf("home", "search", "library", "profile")

    LaunchedEffect(message) {
        message?.let {
            snackbar.showSnackbar(it)
            viewModel.clearMessage()
        }
    }
    LaunchedEffect(playback.currentTrack?.key) {
        playback.currentTrack?.let(viewModel::loadLyrics)
    }

    Box(modifier = Modifier.fillMaxSize()) {
        LiquidBackground(modifier = Modifier.fillMaxSize())
        Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = Color.Transparent,
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            Column {
                if (playback.currentTrack != null && route != "now_playing") {
                    MiniPlayer(
                        state = playback,
                        onOpen = { navController.navigate("now_playing") },
                        onPlayPause = viewModel::togglePlayPause,
                        onNext = viewModel::next,
                    )
                }
                if (route in topLevel) {
                    AuraBottomBar(route) { destination ->
                        navController.navigate(destination) {
                            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    }
                }
            }
        },
    ) { padding ->
        NavHost(
            navController = navController,
            startDestination = "home",
            modifier = Modifier.fillMaxSize().padding(padding),
        ) {
            // Scaffold insets keep the mini-player and system bars clear of content.
            composable("home") {
                HomeScreen(
                    viewModel = viewModel,
                    onSearch = { navController.navigate("search") },
                    onLibrary = { navController.navigate("library") },
                    onAlbum = { provider, id -> navController.navigate("album/${provider.name}/${Uri.encode(id)}") },
                    onRemotePlaylist = { provider, id -> navController.navigate("remote_playlist/${provider.name}/${Uri.encode(id)}") },
                )
            }
            composable("search") {
                SearchScreen(
                    viewModel = viewModel,
                    onArtist = { provider, id -> navController.navigate("artist/${provider.name}/${Uri.encode(id)}") },
                    onAlbum = { provider, id -> navController.navigate("album/${provider.name}/${Uri.encode(id)}") },
                    onRemotePlaylist = { provider, id -> navController.navigate("remote_playlist/${provider.name}/${Uri.encode(id)}") },
                )
            }
            composable("library") { LibraryScreen(viewModel) { id -> navController.navigate("playlist/$id") } }
            composable("profile") {
                ProfileScreen(
                    viewModel = viewModel,
                    onSettings = { navController.navigate("settings") },
                    onGoogleSignIn = { viewModel.googleSignInIntent()?.let(googleLauncher::launch) },
                )
            }
            composable("settings") { SettingsScreen(viewModel, onBack = navController::popBackStack) }
            composable("now_playing") {
                NowPlayingScreen(
                    viewModel = viewModel,
                    onBack = navController::popBackStack,
                    onQueue = { navController.navigate("queue") },
                    onLyrics = { navController.navigate("lyrics") },
                )
            }
            composable("queue") { QueueScreen(viewModel, onBack = navController::popBackStack) }
            composable("lyrics") { LyricsScreen(viewModel, onBack = navController::popBackStack) }
            composable("playlist/{id}") { entry ->
                LocalPlaylistScreen(viewModel, entry.arguments?.getString("id")?.toIntOrNull() ?: 0, onBack = navController::popBackStack)
            }
            composable("album/{provider}/{id}") { entry ->
                val provider = entry.arguments?.getString("provider")?.let { ProviderId.valueOf(it) } ?: return@composable
                val id = entry.arguments?.getString("id")?.let { Uri.decode(it) }.orEmpty()
                AlbumScreen(viewModel, provider, id, onBack = navController::popBackStack)
            }
            composable("artist/{provider}/{id}") { entry ->
                val provider = entry.arguments?.getString("provider")?.let { ProviderId.valueOf(it) } ?: return@composable
                val id = entry.arguments?.getString("id")?.let { Uri.decode(it) }.orEmpty()
                ArtistScreen(viewModel, provider, id, onBack = navController::popBackStack, onAlbum = { p, albumId -> navController.navigate("album/${p.name}/${Uri.encode(albumId)}") })
            }
            composable("remote_playlist/{provider}/{id}") { entry ->
                val provider = entry.arguments?.getString("provider")?.let { ProviderId.valueOf(it) } ?: return@composable
                val id = entry.arguments?.getString("id")?.let { Uri.decode(it) }.orEmpty()
                RemotePlaylistScreen(viewModel, provider, id, onBack = navController::popBackStack)
            }
        }
        }
        if (playback.isPlaying && playback.currentTrack != null && route != "now_playing" && route != "lyrics") {
            FloatingPlaybackBubble(
                playback = playback,
                analysis = analysis,
                lyrics = lyrics,
                onOpen = { navController.navigate("now_playing") },
                modifier = Modifier.align(Alignment.BottomCenter).padding(
                    bottom = if (route in topLevel) 170.dp else 90.dp,
                ),
            )
        }
    }
}
