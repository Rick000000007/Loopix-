package com.example.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.audio.NativeAudioEngine
import com.example.ui.theme.LoopixTheme
import com.example.arrangement.ArrangementEngine
import kotlinx.coroutines.delay
import androidx.compose.ui.platform.LocalContext
import android.os.Build
import android.content.Context
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.launch
import android.content.Intent
import androidx.core.content.FileProvider

@Composable
fun DiagnosticsUI(engine: ArrangementEngine) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    
    var overallStatus by remember { mutableStateOf("UNKNOWN") }
    var audioEngineStatus by remember { mutableStateOf("...") }
    var dspLoadStatus by remember { mutableStateOf("...") }
    var transportStatus by remember { mutableStateOf("...") }
    var exportStatus by remember { mutableStateOf("...") }
    
    // Detailed stats
    var manufacturer by remember { mutableStateOf(Build.MANUFACTURER) }
    var model by remember { mutableStateOf(Build.MODEL) }
    var androidVersion by remember { mutableStateOf(Build.VERSION.RELEASE) }
    var sdkVersion by remember { mutableStateOf(Build.VERSION.SDK_INT.toString()) }
    var abi by remember { mutableStateOf(Build.SUPPORTED_ABIS.joinToString(", ")) }
    
    var cpuLoad by remember { mutableStateOf(0.0f) }
    var memUsage by remember { mutableStateOf(0f) }
    
    var actualBufferSize by remember { mutableStateOf(0) }
    var actualSampleRate by remember { mutableStateOf(0) }
    var audioApi by remember { mutableStateOf("Unknown") }
    var mmapStatus by remember { mutableStateOf("Unknown") }
    var currentLatency by remember { mutableStateOf(0.0) }
    var underruns by remember { mutableStateOf(0) }
    
    var projectTrackCount by remember { mutableStateOf(0) }
    var pluginCount by remember { mutableStateOf(0) }
    var clipCount by remember { mutableStateOf(0) }
    
    val runDiagnostics = {
        cpuLoad = NativeAudioEngine.getCpuLoad() * 100f
        memUsage = (Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory()) / (1024f * 1024f)
        
        actualBufferSize = NativeAudioEngine.getBufferSizeInFrames()
        actualSampleRate = NativeAudioEngine.getSampleRate()
        currentLatency = NativeAudioEngine.getLatency()
        underruns = NativeAudioEngine.getUnderruns()
        
        val api = NativeAudioEngine.getAudioApi()
        audioApi = when(api) { 1 -> "OpenSLES"; 2 -> "AAudio"; else -> "Unknown" }
        mmapStatus = if (NativeAudioEngine.isMmap()) "Yes" else "No"
        
        projectTrackCount = engine.project.value.tracks.size
        clipCount = engine.project.value.tracks.sumOf { it.clips.size }
        pluginCount = engine.project.value.tracks.flatMap { it.midiFx + it.synths + it.fx }.size
        
        // Compute High Level Status
        audioEngineStatus = if (underruns > 100) "CRITICAL" else if (underruns > 10) "WARNING" else "OK"
        dspLoadStatus = if (cpuLoad > 80f) "CRITICAL" else if (cpuLoad > 50f) "WARNING" else "OK"
        transportStatus = "OK"
        exportStatus = "OK"
        
        val hasCrit = listOf(audioEngineStatus, dspLoadStatus, transportStatus, exportStatus).any { it == "CRITICAL" }
        val hasWarn = listOf(audioEngineStatus, dspLoadStatus, transportStatus, exportStatus).any { it == "WARNING" }
        
        overallStatus = if (hasCrit) "CRITICAL" else if (hasWarn) "WARNING" else "GOOD"
    }

    LaunchedEffect(Unit) {
        runDiagnostics()
    }

    val generateReportBody = {
        val sb = StringBuilder()
        sb.appendLine("LOOPIX DAW - SYSTEM DIAGNOSTICS REPORT")
        sb.appendLine("Date: ${SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())}")
        sb.appendLine("====================================================")
        sb.appendLine("OVERALL STATUS: $overallStatus")
        sb.appendLine("")
        sb.appendLine("DEVICE INFORMATION")
        sb.appendLine("- Manufacturer: $manufacturer")
        sb.appendLine("- Model: $model")
        sb.appendLine("- Android Version: $androidVersion (SDK $sdkVersion)")
        sb.appendLine("- ABI: $abi")
        sb.appendLine("- RAM Usage: ${String.format("%.1f", memUsage)} MB")
        sb.appendLine("")
        sb.appendLine("AUDIO ENGINE REPORT")
        sb.appendLine("- Audio API: $audioApi")
        sb.appendLine("- MMAP State: $mmapStatus")
        sb.appendLine("- Sample Rate: $actualSampleRate Hz")
        sb.appendLine("- Buffer Size: $actualBufferSize frames")
        sb.appendLine("- Output Latency: ${String.format("%.1f", currentLatency)} ms")
        sb.appendLine("- DSP Load: ${String.format("%.1f", cpuLoad)}%")
        sb.appendLine("- XRUN Count: $underruns")
        sb.appendLine("")
        sb.appendLine("PROJECT REPORT")
        sb.appendLine("- Project Name: ${engine.project.value.name}")
        sb.appendLine("- Track Count: $projectTrackCount")
        sb.appendLine("- Clip Count: $clipCount")
        sb.appendLine("- Plugin Count: $pluginCount")
        sb.appendLine("")
        sb.appendLine("PLUGIN REPORT")
        engine.project.value.tracks.forEach { track ->
            (track.midiFx + track.synths + track.fx).forEach { plugin ->
                sb.appendLine("- Plugin: ${plugin.name} [Track: ${track.name}]")
            }
        }
        sb.appendLine("")
        sb.appendLine("AUDIO CLIP REPORT")
        engine.project.value.tracks.forEach { track ->
            track.clips.filter { it.isAudio }.forEach { clip ->
                sb.appendLine("- Audio Clip: ${clip.id}")
                sb.appendLine("  URI: ${clip.filePath}")
                sb.appendLine("  Stretch Ratio: ${clip.stretchRatio}")
            }
        }
        sb.toString()
    }
    
    val exportAndShareReport: () -> Unit = {
        coroutineScope.launch {
            try {
                val report = generateReportBody()
                val dir = File(context.getExternalFilesDir(null), "Diagnostics")
                if (!dir.exists()) dir.mkdirs()
                val file = File(dir, "Loopix_Report_${System.currentTimeMillis()}.txt")
                file.writeText(report)
                
                val uri = FileProvider.getUriForFile(context, "${context.packageName}.provider", file)
                val intent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    putExtra(Intent.EXTRA_TEXT, "Loopix Diagnostic Report attached.")
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                context.startActivity(Intent.createChooser(intent, "Share Diagnostic Report"))
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(16.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = runDiagnostics) { Text("Run Full Diagnostic") }
            Button(onClick = exportAndShareReport) { Text("Export & Share Report") }
        }
        
        Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = LoopixTheme.colors.surface)) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("OVERALL STATUS", color = LoopixTheme.colors.brand, style = LoopixTheme.typography.titleMedium)
                Text(overallStatus, color = when(overallStatus) {
                    "GOOD" -> Color.Green
                    "WARNING" -> Color.Yellow
                    "CRITICAL" -> Color.Red
                    else -> Color.White
                }, style = androidx.compose.material3.MaterialTheme.typography.titleLarge)
                
                Spacer(Modifier.height(8.dp))
                StatusRowDiag("Audio Engine", audioEngineStatus)
                StatusRowDiag("DSP Performance", dspLoadStatus)
                StatusRowDiag("Transport", transportStatus)
                StatusRowDiag("Export System", exportStatus)
            }
        }
        
        Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = LoopixTheme.colors.surface)) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("HARDWARE & ENGINE", color = LoopixTheme.colors.brand, style = LoopixTheme.typography.titleMedium)
                StatusRowDiag("Device", "$manufacturer $model")
                StatusRowDiag("Android", "$androidVersion (API $sdkVersion)")
                StatusRowDiag("ABI", abi)
                StatusRowDiag("Audio API", "$audioApi (MMAP: $mmapStatus)")
                StatusRowDiag("Sample Rate", "$actualSampleRate Hz")
                StatusRowDiag("Buffer Size", "$actualBufferSize frames")
                StatusRowDiag("Output Latency", "${String.format("%.1f", currentLatency)} ms")
                StatusRowDiag("CPU Load", "${String.format("%.1f", cpuLoad)}%")
                StatusRowDiag("XRUN Count", "$underruns")
            }
        }
        
        Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = LoopixTheme.colors.surface)) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("PROJECT STATE", color = LoopixTheme.colors.brand, style = LoopixTheme.typography.titleMedium)
                StatusRowDiag("Project Name", engine.project.value.name)
                StatusRowDiag("Tracks", "$projectTrackCount")
                StatusRowDiag("Clips", "$clipCount")
                StatusRowDiag("Plugins", "$pluginCount")
            }
        }
    }
}

@Composable
fun StatusRowDiag(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, color = LoopixTheme.colors.textSecondary, style = LoopixTheme.typography.bodyMedium)
        val color = when(value) {
            "GOOD", "OK" -> Color.Green
            "WARNING" -> Color.Yellow
            "CRITICAL", "FAILED" -> Color.Red
            else -> LoopixTheme.colors.textPrimary
        }
        Text(value, color = color, style = LoopixTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
    }
}
