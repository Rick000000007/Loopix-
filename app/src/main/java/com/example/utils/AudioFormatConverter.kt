package com.example.utils

import android.content.Context
import com.example.recording.AndroidAudioDecoder
import java.io.File

object AudioFormatConverter {
    fun getCachedWavPath(context: Context, sourcePath: String): String {
        if (sourcePath.lowercase().endsWith(".wav")) return sourcePath
        
        val decoder = AndroidAudioDecoder()
        val cacheDir = context.cacheDir
        
        // Simple hash to avoid huge file names, or just take last path segment
        val fileName = File(sourcePath).name
        val safeName = fileName.replace(Regex("[^a-zA-Z0-9.-]"), "_") + ".wav"
        val cachedFile = File(cacheDir, safeName)
        
        if (!cachedFile.exists()) {
            decoder.decodeToWav(context, sourcePath, cachedFile.absolutePath)
        }
        return cachedFile.absolutePath
    }
}
