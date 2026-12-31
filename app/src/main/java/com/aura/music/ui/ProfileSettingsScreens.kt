package com.aura.music.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun ProfileScreen(
    viewModel: MainViewModel,
    onSettings: () -> Unit,
    onGoogleSignIn: () -> Unit,
) {
    val account by viewModel.accountName.collectAsState()
    val history by viewModel.history.collectAsState()
    val favourites by viewModel.favourites.collectAsState()
    val playlists by viewModel.playlists.collectAsState()
    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp)) {
        Text("Profile", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(20.dp))
        AuraArtwork(null, Modifier.fillMaxWidth().height(180.dp), rounded = 24)
        Spacer(Modifier.height(16.dp))
        Text("AURA Music", style = MaterialTheme.typography.headlineSmall)
        Text("Sound, made immersive.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(16.dp))
        Text("${history.size} recent tracks · ${favourites.size} favourites · ${playlists.size} playlists")
        Spacer(Modifier.height(20.dp))
        Button(onClick = onSettings, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Rounded.Settings, contentDescription = null); Spacer(Modifier.padding(horizontal = 4.dp)); Text("Settings")
        }
        HorizontalDivider(modifier = Modifier.padding(vertical = 20.dp))
        Text("Google account", style = MaterialTheme.typography.titleMedium)
        Text(account ?: "Not connected", color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
        if (viewModel.googleSignInAvailable) {
            Button(onClick = onGoogleSignIn, modifier = Modifier.padding(top = 12.dp)) { Text(if (account == null) "Connect with Google" else "Reconnect Google account") }
            TextButton(onClick = viewModel::disconnectGoogle) { Text("Disconnect") }
        } else {
            Text(
                "Google sign-in needs a Google OAuth web client ID in local build configuration. No password is collected by AURA.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 10.dp),
            )
        }
        Text("YouTube Music library synchronisation is unsupported in this build.", color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 12.dp))
    }
}

@Composable
fun SettingsScreen(viewModel: MainViewModel, onBack: () -> Unit) {
    val settings by viewModel.settings.collectAsState()
    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.Rounded.ArrowBack, contentDescription = "Back") }
            Text("Settings", style = MaterialTheme.typography.headlineSmall)
        }
        Spacer(Modifier.height(18.dp))
        LiquidGlassSurface(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text("Audio clarity", style = MaterialTheme.typography.titleLarge)
                Text(
                    "Decoded-audio EQ with continuous per-song bass adaptation. Automatic normalisation is off.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 6.dp),
                )
                Spacer(Modifier.height(18.dp))
                Text("Sub-bass · ${"%.1f".format(settings.subbassDb)} dB")
                Slider(
                    value = settings.subbassDb,
                    onValueChange = { viewModel.setEq(it, settings.bassDb, settings.trebleDb) },
                    valueRange = -12f..12f,
                )
                Text("Bass · ${"%.1f".format(settings.bassDb)} dB")
                Slider(
                    value = settings.bassDb,
                    onValueChange = { viewModel.setEq(settings.subbassDb, it, settings.trebleDb) },
                    valueRange = -12f..12f,
                )
                Text("Treble · ${"%.1f".format(settings.trebleDb)} dB")
                Slider(
                    value = settings.trebleDb,
                    onValueChange = { viewModel.setEq(settings.subbassDb, settings.bassDb, it) },
                    valueRange = -12f..12f,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = { viewModel.setEq(0f, 0f, 0f) }) { Text("Flat") }
                    TextButton(onClick = { viewModel.setEq(12f, 3f, 10f) }) { Text("AURA") }
                    TextButton(onClick = { viewModel.setEq(0f, -1f, 3f) }) { Text("Bright") }
                }
                HorizontalDivider(modifier = Modifier.padding(vertical = 14.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Bass intelligence", fontWeight = FontWeight.Medium)
                        Text(
                            "Adapts bass from decoded audio; sub-bass and treble stay at your chosen levels.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 13.sp,
                        )
                    }
                    Switch(
                        checked = settings.bassIntelligenceEnabled,
                        onCheckedChange = viewModel::setBassIntelligenceEnabled,
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Dark liquid glass", fontWeight = FontWeight.Medium)
                        Text("Use the light crystal theme when off.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
                    }
                    Switch(checked = settings.darkTheme, onCheckedChange = viewModel::setDarkTheme)
                }
            }
        }
        HorizontalDivider(modifier = Modifier.padding(vertical = 18.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Reactive bubble", fontWeight = FontWeight.Medium)
                Text("Uses decoded playback audio only", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
            }
            Switch(checked = settings.visualiserEnabled, onCheckedChange = viewModel::setVisualiserEnabled)
        }
        Spacer(Modifier.height(18.dp))
        Text("Automatic normalisation", fontWeight = FontWeight.Medium)
        Text("Off · AURA preserves the original dynamics.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        HorizontalDivider(modifier = Modifier.padding(vertical = 18.dp))
        Text("Providers", style = MaterialTheme.typography.titleLarge)
        Text("JioSaavn · unavailable: automated API access requires valid authorization", modifier = Modifier.padding(top = 8.dp))
        Text("YouTube Music · InnerTube catalog and NewPipe resolution", color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text("InnerTube is undocumented and may change. Provider availability varies by track and region.", color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp))
    }
}
