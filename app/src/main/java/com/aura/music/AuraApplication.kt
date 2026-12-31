package com.aura.music

import android.app.Application
import com.aura.music.di.AppContainer

class AuraApplication : Application() {
    val container: AppContainer by lazy { AppContainer(this) }
}
