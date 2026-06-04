package com.example.project

import android.content.Context
import android.os.Environment
import com.example.arrangement.DawProject
import com.example.arrangement.ArrangementEngine
import com.google.gson.Gson
import com.google.gson.GsonBuilder
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import androidx.compose.ui.graphics.Color
import com.google.gson.JsonDeserializer
import com.google.gson.JsonSerializer
import com.google.gson.JsonElement
import com.google.gson.JsonPrimitive
import com.google.gson.JsonSerializationContext
import com.google.gson.JsonDeserializationContext
import java.lang.reflect.Type

class ColorAdapter : JsonSerializer<Color>, JsonDeserializer<Color> {
    override fun serialize(src: Color, typeOfSrc: Type, context: JsonSerializationContext): JsonElement {
        return JsonPrimitive(src.value.toLong())
    }

    override fun deserialize(json: JsonElement, typeOfT: Type, context: JsonDeserializationContext): Color {
        return Color(json.asLong.toULong())
    }
}

class ProjectEngine(
    private val context: Context, 
    private val arrangementEngine: ArrangementEngine,
    val layoutEngine: com.example.ui.WorkspaceLayoutEngine? = null
) {
    private val _isDirty = kotlinx.coroutines.flow.MutableStateFlow(false)
    val isDirty: kotlinx.coroutines.flow.StateFlow<Boolean> = _isDirty.asStateFlow()

    fun markDirty() {
        _isDirty.value = true
    }

    fun markClean() {
        _isDirty.value = false
    }
    val loopixDir: File
    val projectsDir: File
    val presetsDir: File
    val exportsDir: File
    val samplesDir: File
    val recordingsDir: File

    val gson: Gson

    init {
        val root = context.getExternalFilesDir(null) ?: context.filesDir
        loopixDir = File(root, "Loopix")
        projectsDir = File(loopixDir, "Projects")
        presetsDir = File(loopixDir, "Presets")
        exportsDir = File(loopixDir, "Exports")
        samplesDir = File(loopixDir, "Samples")
        recordingsDir = File(loopixDir, "Recordings")

        loopixDir.mkdirs()
        projectsDir.mkdirs()
        presetsDir.mkdirs()
        exportsDir.mkdirs()
        samplesDir.mkdirs()
        recordingsDir.mkdirs()

        File(exportsDir, "WAV").mkdirs()
        File(exportsDir, "FLAC").mkdirs()
        File(exportsDir, "MP3").mkdirs()
        File(exportsDir, "OGG").mkdirs()
        File(exportsDir, "MIDI").mkdirs()
        File(exportsDir, "ZIP").mkdirs()

        File(presetsDir, "Synths").mkdirs()
        File(presetsDir, "FX").mkdirs()
        File(presetsDir, "Racks").mkdirs()

        gson = GsonBuilder()
            .registerTypeAdapter(Color::class.java, ColorAdapter())
            .setPrettyPrinting()
            .create()
    }

    suspend fun saveProject(project: DawProject, filename: String): Boolean = withContext(Dispatchers.IO) {
        arrangementEngine.syncStateBeforeSave()
        
        // Sync UI state
        val syncedProject = arrangementEngine.project.value
        if (layoutEngine != null) {
            syncedProject.workspaceState.centerMode = layoutEngine.centerMode.value.name
            syncedProject.workspaceState.rightPanelTrackId = layoutEngine.rightPanelTrackId.value
            syncedProject.workspaceState.isBottomPanelExpanded = layoutEngine.isBottomPanelExpanded.value
            syncedProject.workspaceState.isFullscreenMixer = layoutEngine.isFullscreenMixer.value
        }
        syncedProject.workspaceState.selectedTrackId = arrangementEngine.activeTrackId.value
        syncedProject.workspaceState.timelineZoom = arrangementEngine.timelineState.timelineZoom.value
        syncedProject.workspaceState.scrollX = arrangementEngine.timelineState.scrollX.value
        syncedProject.workspaceState.scrollY = arrangementEngine.timelineState.scrollY.value
        syncedProject.workspaceState.playheadPosition = arrangementEngine.timelineState.playheadPositionDouble.value
        syncedProject.name = filename // Update the name internally as well
        arrangementEngine.renameProject(filename)

        try {
            // Versioning: keep older versions up to 5
            for (i in 4 downTo 1) {
                val oldFile = File(projectsDir, "$filename.v$i.lxp")
                if (oldFile.exists()) {
                    val nextFile = File(projectsDir, "$filename.v${i + 1}.lxp")
                    oldFile.renameTo(nextFile)
                }
            }
            val previousFile = File(projectsDir, "$filename.lxp")
            if (previousFile.exists()) {
                val backupFile = File(projectsDir, "$filename.v1.lxp")
                previousFile.renameTo(backupFile)
            }
            
            val file = File(projectsDir, "$filename.lxp")
            val json = gson.toJson(syncedProject)
            file.writeText(json)
            _isDirty.value = false
            true
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }

    suspend fun loadProject(filename: String): DawProject? = withContext(Dispatchers.IO) {
        try {
            val file = File(projectsDir, "$filename.lxp")
            if (!file.exists()) return@withContext null
            val json = file.readText()
            gson.fromJson(json, DawProject::class.java).also { proj ->
                // Basic missing sample recovery using simple filename fallback check
                proj.tracks.forEach { track ->
                    track.clips.forEach { clip ->
                        if (clip.isAudio && clip.filePath != null) {
                            val sample = File(clip.filePath!!)
                            if (!sample.exists()) {
                                // Attempt recovery by looking in Projects directory or Samples directory
                                val nameFallback = sample.name
                                val recoveredFileFallback1 = File(samplesDir, nameFallback)
                                val recoveredFileFallback2 = File(recordingsDir, nameFallback)
                                if (recoveredFileFallback1.exists()) clip.filePath = recoveredFileFallback1.absolutePath
                                else if (recoveredFileFallback2.exists()) clip.filePath = recoveredFileFallback2.absolutePath
                            }
                        }
                    }
                }
                // Clear any crashed autosave lock
                File(projectsDir, "autosave.lxp").delete()
            }
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    suspend fun saveAutosave(): Boolean = withContext(Dispatchers.IO) {
        arrangementEngine.syncStateBeforeSave()
        
        val syncedProject = arrangementEngine.project.value
        if (layoutEngine != null) {
            syncedProject.workspaceState.centerMode = layoutEngine.centerMode.value.name
            syncedProject.workspaceState.rightPanelTrackId = layoutEngine.rightPanelTrackId.value
            syncedProject.workspaceState.isBottomPanelExpanded = layoutEngine.isBottomPanelExpanded.value
            syncedProject.workspaceState.isFullscreenMixer = layoutEngine.isFullscreenMixer.value
        }
        syncedProject.workspaceState.selectedTrackId = arrangementEngine.activeTrackId.value
        syncedProject.workspaceState.timelineZoom = arrangementEngine.timelineState.timelineZoom.value
        syncedProject.workspaceState.scrollX = arrangementEngine.timelineState.scrollX.value
        syncedProject.workspaceState.scrollY = arrangementEngine.timelineState.scrollY.value
        syncedProject.workspaceState.playheadPosition = arrangementEngine.timelineState.playheadPositionDouble.value
        
        try {
            val file = File(projectsDir, "autosave.lxp")
            val json = gson.toJson(syncedProject)
            file.writeText(json)
            true
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }

    suspend fun checkCrashRecovery(): DawProject? = withContext(Dispatchers.IO) {
        try {
            val file = File(projectsDir, "autosave.lxp")
            if (file.exists()) {
                // If it exists on boot, it implies a crash happened
                val json = file.readText()
                val proj = gson.fromJson(json, DawProject::class.java)
                return@withContext proj
            }
            return@withContext null
        } catch (e: Exception) {
            e.printStackTrace()
            return@withContext null
        }
    }

}
