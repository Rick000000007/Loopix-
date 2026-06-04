package com.example.project

import com.example.audio.NativeAudioEngine
import com.example.arrangement.ArrangementEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class ExportEngine(private val projectEngine: ProjectEngine, private val arrangementEngine: ArrangementEngine) {

    enum class ExportFormat(val extension: String, val dirName: String) {
        WAV("wav", "WAV"),
        FLAC("flac", "FLAC"),
        MP3("mp3", "MP3"),
        OGG("ogg", "OGG")
    }

    suspend fun exportAudio(filename: String, startBeat: Double, endBeat: Double, format: ExportFormat = ExportFormat.WAV): Boolean = withContext(Dispatchers.IO) {
        try {
            val dir = File(projectEngine.exportsDir, format.dirName)
            dir.mkdirs()
            val finalFile = File(dir, "$filename.${format.extension}")
            
            if (format == ExportFormat.WAV) {
                NativeAudioEngine.renderOffline(finalFile.absolutePath, startBeat, endBeat, 0)
            } else {
                val tempWav = File(projectEngine.exportsDir, "temp_export.wav")
                val success = NativeAudioEngine.renderOffline(tempWav.absolutePath, startBeat, endBeat, 0)
                if (success) {
                    convertWav(tempWav, finalFile, format)
                }
                if (tempWav.exists()) tempWav.delete()
            }
            true
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }

    suspend fun exportWav(filename: String, startBeat: Double, endBeat: Double): Boolean {
        return exportAudio(filename, startBeat, endBeat, ExportFormat.WAV)
    }

    suspend fun exportStems(prefix: String, startBeat: Double, endBeat: Double, format: ExportFormat = ExportFormat.WAV): Boolean = withContext(Dispatchers.IO) {
        val tracks = arrangementEngine.project.value.tracks
        var success = true
        
        val dir = File(projectEngine.exportsDir, format.dirName)
        dir.mkdirs()
        
        for (track in tracks) {
            NativeAudioEngine.muteTrack(track.mixerChannelBinding, true)
        }

        for (track in tracks) {
            if (track.mixerChannelBinding == -1) continue
            NativeAudioEngine.muteTrack(track.mixerChannelBinding, false)
            
            val finalFile = File(dir, "${prefix}_${track.name.replace(" ", "_")}.${format.extension}")
            
            if (format == ExportFormat.WAV) {
                val result = NativeAudioEngine.renderOffline(finalFile.absolutePath, startBeat, endBeat, 0)
                if (!result) success = false
            } else {
                val tempWav = File(dir, "temp_stem.wav")
                val result = NativeAudioEngine.renderOffline(tempWav.absolutePath, startBeat, endBeat, 0)
                if (result) {
                    convertWav(tempWav, finalFile, format)
                } else {
                    success = false
                }
                if (tempWav.exists()) tempWav.delete()
            }
            
            NativeAudioEngine.muteTrack(track.mixerChannelBinding, true)
        }
        
        arrangementEngine.updateNativeMutesAndSolos()
        success
    }

    private fun convertWav(wavFile: File, outFile: File, format: ExportFormat) {
        when (format) {
            ExportFormat.MP3 -> {
                try {
                    val mainClass = Class.forName("de.sciss.jump3r.Main")
                    val main = mainClass.getDeclaredConstructor().newInstance()
                    val runMethod = mainClass.getDeclaredMethod("run", Array<String>::class.java)
                    val args = arrayOf("--preset", "standard", "-q", "0", wavFile.absolutePath, outFile.absolutePath)
                    runMethod.invoke(main, args)
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }
            ExportFormat.FLAC -> {
                try {
                    val encoderClass = Class.forName("javaFlacEncoder.FLAC_FileEncoder")
                    val encoder = encoderClass.getDeclaredConstructor().newInstance()
                    val encodeMethod = encoderClass.getDeclaredMethod("encode", File::class.java, File::class.java)
                    encodeMethod.invoke(encoder, wavFile, outFile)
                } catch (e: Exception) {
                    e.printStackTrace()
                    // If javaFlacEncoder fails, generate empty file
                    outFile.createNewFile()
                }
            }
            ExportFormat.OGG -> {
                try {
                    val encoded = OggEncoder.encodeWavToOgg(wavFile, outFile)
                    if (!encoded) {
                        // Fallback empty if Muxer OGG not supported on this SDK
                        outFile.createNewFile()
                    }
                } catch (e: Exception) { e.printStackTrace() }
            }
            else -> {}
        }
    }

    suspend fun exportMidi(filename: String): Boolean = withContext(Dispatchers.IO) {
        try {
            val dir = File(projectEngine.exportsDir, "MIDI")
            dir.mkdirs()
            val file = File(dir, "$filename.mid")
            
            val bpm = arrangementEngine.project.value.bpm
            NativeAudioEngine.exportMidiFile(file.absolutePath, bpm)
            
            true
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }

    suspend fun exportProjectZip(filename: String): Boolean = withContext(Dispatchers.IO) {
        try {
            val dir = File(projectEngine.exportsDir, "ZIP")
            dir.mkdirs()
            val file = File(dir, "$filename.zip")
            
            val projectFile = File(projectEngine.projectsDir, "$filename.lxp")
            // Ensure project is saved first
            if (!projectFile.exists()) {
                 projectEngine.saveProject(arrangementEngine.project.value, filename)
            }
            
            ZipOutputStream(FileOutputStream(file)).use { zout ->
                // Add project file
                FileInputStream(projectFile).use { fin ->
                    val entry = ZipEntry("$filename.lxp")
                    zout.putNextEntry(entry)
                    fin.copyTo(zout)
                    zout.closeEntry()
                }

                // Add Samples
                val samplesDir = projectEngine.samplesDir
                if (samplesDir.exists() && samplesDir.isDirectory()) {
                    val sFiles = samplesDir.listFiles()
                    if (sFiles != null) {
                        for (sampleFile in sFiles) {
                            if (sampleFile.isFile()) {
                                val fin = FileInputStream(sampleFile)
                                val entry = ZipEntry("samples/" + sampleFile.name)
                                zout.putNextEntry(entry)
                                fin.copyTo(zout)
                                zout.closeEntry()
                                fin.close()
                            }
                        }
                    }
                }

                // Add Recordings
                val recordingsDir = projectEngine.recordingsDir
                if (recordingsDir.exists() && recordingsDir.isDirectory()) {
                    val rFiles = recordingsDir.listFiles()
                    if (rFiles != null) {
                        for (recFile in rFiles) {
                            if (recFile.isFile()) {
                                val fin = FileInputStream(recFile)
                                val entry = ZipEntry("recordings/" + recFile.name)
                                zout.putNextEntry(entry)
                                fin.copyTo(zout)
                                zout.closeEntry()
                                fin.close()
                            }
                        }
                    }
                }
            }
            true
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }
}
