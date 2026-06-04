package com.example.project

import com.example.arrangement.PluginNode
import com.example.arrangement.ArrangementTrack
import com.google.gson.Gson
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

class PresetSerializer(private val projectEngine: ProjectEngine) {
    private val gson: Gson by lazy { 
        com.google.gson.GsonBuilder().setPrettyPrinting().create() 
    }

    suspend fun saveSynthPreset(plugin: PluginNode, name: String) = withContext(Dispatchers.IO) {
        val file = File(projectEngine.presetsDir, "Synths/$name.lxps")
        file.writeText(gson.toJson(plugin))
    }

    suspend fun saveFxPreset(plugin: PluginNode, name: String) = withContext(Dispatchers.IO) {
        val file = File(projectEngine.presetsDir, "FX/$name.lxpf")
        file.writeText(gson.toJson(plugin))
    }

    suspend fun saveRackPreset(track: ArrangementTrack, name: String) = withContext(Dispatchers.IO) {
        val file = File(projectEngine.presetsDir, "Racks/$name.lxpr")
        // Just save a simplified track model without clips
        val rack = track.copy(clips = emptyList(), mixerChannelBinding = -1)
        file.writeText(projectEngine.gson.toJson(rack))
    }
}
