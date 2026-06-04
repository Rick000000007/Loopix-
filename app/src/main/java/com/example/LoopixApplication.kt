package com.example

import android.app.Application
import com.example.audio.NativeAudioEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class LoopixApplication : Application() {
    override fun onCreate() {
        super.onCreate()
    }
    
    private fun isTestEnvironment(): Boolean {
        return try {
            Class.forName("org.robolectric.RobolectricTestRunner")
            true
        } catch (e: ClassNotFoundException) {
            false
        }
    }
}
