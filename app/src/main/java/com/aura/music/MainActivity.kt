package com.aura.music

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.ViewModelProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.aura.music.ui.AuraApp
import com.aura.music.ui.AuraTheme
import com.aura.music.ui.MainViewModel
import com.aura.music.ui.MainViewModelFactory

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = (application as AuraApplication).container
        val viewModel = ViewModelProvider(this, MainViewModelFactory(container))[MainViewModel::class.java]
        setContent {
            val settings by viewModel.settings.collectAsState()
            AuraTheme(darkTheme = settings.darkTheme) { AuraApp(viewModel) }
        }
    }
}
