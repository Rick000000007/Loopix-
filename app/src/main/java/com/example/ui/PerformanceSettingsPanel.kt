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
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.audio.NativeAudioEngine
import com.example.ui.theme.LoopixTheme
import kotlinx.coroutines.delay

import androidx.compose.ui.platform.LocalContext
import android.content.Context
import android.content.SharedPreferences

@Composable
fun PerformanceSettingsPanel(engine: com.example.arrangement.ArrangementEngine? = null, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("LoopixPerfSettings", Context.MODE_PRIVATE) }
    var selectedTab by remember { mutableStateOf("Performance") }
    
    // Performance Tab State
    var cpuLoad by remember { mutableStateOf(0.0f) }
    var currentLatency by remember { mutableStateOf(0.0) }
    var underruns by remember { mutableStateOf(0) }
    var spikeCount by remember { mutableStateOf(0) }
    var memoryUsage by remember { mutableStateOf(0.0f) }
    var activeVoices by remember { mutableStateOf(0) }
    var projectTrackCount by remember { mutableStateOf(0) }
    var pluginCount by remember { mutableStateOf(0) }
    var automationCount by remember { mutableStateOf(0) }
    
    // Diagnostic state
    var audioApi by remember { mutableStateOf("Unknown") }
    var mmapStatus by remember { mutableStateOf("No") }
    var actualBufferSize by remember { mutableStateOf(0) }
    var actualSampleRate by remember { mutableStateOf(0) }
    
    // Performance Settings State
    var latencyMode by remember { mutableStateOf(prefs.getString("latencyMode", "Latency Optimization") ?: "Latency Optimization") }
    var bufferSize by remember { mutableStateOf(prefs.getInt("bufferSize", 256)) }
    var sampleRate by remember { mutableStateOf(prefs.getInt("sampleRate", 48000)) }
    var performanceMode by remember { mutableStateOf(prefs.getString("performanceMode", "Performance Mode") ?: "Performance Mode") }
    var polyphonyLimit by remember { mutableStateOf(prefs.getInt("polyphonyLimit", 16)) }

    LaunchedEffect(selectedTab) {
        if (selectedTab == "Performance") {
            while (true) {
                cpuLoad = NativeAudioEngine.getCpuLoad() * 100f
                currentLatency = NativeAudioEngine.getLatency()
                underruns = NativeAudioEngine.getUnderruns()
                spikeCount = NativeAudioEngine.getSpikeCount()
                activeVoices = 0 
                
                val api = NativeAudioEngine.getAudioApi()
                audioApi = when(api) { 0 -> "Unspecified"; 1 -> "OpenSLES"; 2 -> "AAudio"; else -> "Unknown" }
                mmapStatus = if (NativeAudioEngine.isMmap()) "Yes" else "No"
                actualBufferSize = NativeAudioEngine.getBufferSizeInFrames()
                actualSampleRate = NativeAudioEngine.getSampleRate()
                
                memoryUsage = (Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory()) / (1024f * 1024f)
                projectTrackCount = engine?.project?.value?.tracks?.size ?: 0
                pluginCount = engine?.project?.value?.tracks?.flatMap { it.midiFx + it.synths + it.fx }?.size ?: 0
                automationCount = 0
                delay(200)
            }
        }
    }

    val applySettings = {
        prefs.edit()
            .putString("latencyMode", latencyMode)
            .putInt("bufferSize", bufferSize)
            .putInt("sampleRate", sampleRate)
            .putString("performanceMode", performanceMode)
            .putInt("polyphonyLimit", polyphonyLimit)
            .apply()

        NativeAudioEngine.setLatencyMode(if (latencyMode == "Ultra Low Latency") 0 else if (latencyMode == "Latency Optimization") 1 else 2)
        NativeAudioEngine.setBufferSize(bufferSize)
        NativeAudioEngine.setPolyphonyLimit(polyphonyLimit)
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(0.9f)
                .fillMaxHeight(0.9f)
                .background(LoopixTheme.colors.surfaceHeader, RoundedCornerShape(8.dp))
                .border(1.dp, LoopixTheme.colors.border, RoundedCornerShape(8.dp))
        ) {
            Column(
                modifier = Modifier.fillMaxSize().padding(16.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "SETTINGS & SYSTEM",
                            color = LoopixTheme.colors.brand,
                            style = LoopixTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Row(modifier = Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("Performance", "Diagnostics").forEach { tab ->
                                val isSelected = selectedTab == tab
                                Box(
                                    modifier = Modifier
                                        .background(if (isSelected) LoopixTheme.colors.brand else Color.Transparent, RoundedCornerShape(4.dp))
                                        .clickable { selectedTab = tab }
                                        .padding(horizontal = 12.dp, vertical = 6.dp)
                                ) {
                                    Text(tab, color = if (isSelected) Color.White else LoopixTheme.colors.textSecondary, style = LoopixTheme.typography.labelSmall)
                                }
                            }
                        }
                    }
                    Button(onClick = onDismiss, colors = ButtonDefaults.buttonColors(containerColor = LoopixTheme.colors.surface)) {
                        Text("Close", color = LoopixTheme.colors.textPrimary)
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))
                
                if (selectedTab == "Diagnostics") {
                    if (engine != null) {
                        DiagnosticsUI(engine = engine)
                    } else {
                        Text("Engine not available for diagnostics", color = Color.Red, modifier = Modifier.padding(16.dp))
                    }
                } else {
                    Row(modifier = Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    // Left Column (Monitor & Hardware)
                    Column(
                        modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        // Monitor
                        SectionPanel("REALTIME STATUS") {
                            StatusRow("Current Audio API", audioApi)
                            StatusRow("MMAP Status", mmapStatus)
                            StatusRow("XRUN Count", "$underruns")
                            StatusRow("Buffer Size", "$actualBufferSize frames")
                            StatusRow("Sample Rate", "$actualSampleRate Hz")
                            StatusRow("DSP Latency Estimate", "${String.format("%.1f", currentLatency)} ms")
                            StatusRow("CPU Load", "${String.format("%.1f", cpuLoad)}%")
                            StatusRow("DSP Load", "${String.format("%.1f", cpuLoad * 0.8)}%") // Estimated from CPU load
                            StatusRow("Active Voices", "$activeVoices")
                            StatusRow("Polyphony Count", "$polyphonyLimit")
                            StatusRow("Memory Usage", "${String.format("%.1f", memoryUsage)} MB")
                            StatusRow("Project Track Count", "$projectTrackCount")
                            StatusRow("Plugin Count", "$pluginCount")
                            StatusRow("Automation Lane Count", "$automationCount")
                        }

                        // Render / Buffer
                        SectionPanel("BUFFER SIZE & LATENCY") {
                            OptionSelector(
                                label = "Latency Mode",
                                options = listOf("Ultra Low Latency", "Latency Optimization", "Safe Mode"),
                                selected = latencyMode,
                                onSelect = { latencyMode = it; applySettings() }
                            )
                            Spacer(Modifier.height(8.dp))
                            OptionSelector(
                                label = "Buffer Size",
                                options = listOf("128", "192", "256", "384", "512"),
                                selected = bufferSize.toString(),
                                onSelect = { bufferSize = it.toInt(); applySettings() }
                            )
                            Spacer(Modifier.height(8.dp))
                            OptionSelector(
                                label = "Sample Rate",
                                options = listOf("44100", "48000", "96000"),
                                selected = sampleRate.toString(),
                                onSelect = { sampleRate = it.toInt(); applySettings() }
                            )
                            Text(
                                text = "Estimated Latency: ${bufferSize / (sampleRate / 1000.0)} ms",
                                color = LoopixTheme.colors.textSecondary,
                                style = LoopixTheme.typography.labelSmall,
                                modifier = Modifier.padding(top = 4.dp)
                            )
                        }
                    }

                    // Right Column (DSP / App level Configs)
                    Column(
                        modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        SectionPanel("DSP ENGINE") {
                            OptionSelector(
                                label = "Performance Mode",
                                options = listOf("Power Saving Mode", "Performance Mode", "High Performance Mode"),
                                selected = performanceMode,
                                onSelect = { performanceMode = it; applySettings() }
                            )
                            Spacer(Modifier.height(8.dp))
                            OptionSelector(
                                label = "Polyphony Limit",
                                options = listOf("4", "8", "16", "32", "64"),
                                selected = polyphonyLimit.toString(),
                                onSelect = { polyphonyLimit = it.toInt(); applySettings() }
                            )
                        }

                        SectionPanel("UI & VISUAL PERFORMANCE") {
                            OptionSelector(
                                label = "Appearance",
                                options = listOf("Light", "Dark"),
                                selected = if (LoopixTheme.isDarkTheme) "Dark" else "Light",
                                onSelect = { 
                                    val isDark = it == "Dark"
                                    LoopixTheme.updateTheme(isDark)
                                    prefs.edit().putBoolean("isDarkTheme", isDark).apply()
                                }
                            )
                        }
                    }
                }
                }
            }
        }
    }
}

@Composable
private fun SectionPanel(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(LoopixTheme.colors.surface, RoundedCornerShape(6.dp))
            .border(1.dp, LoopixTheme.colors.borderLight, RoundedCornerShape(6.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(title, color = LoopixTheme.colors.textSecondary, style = LoopixTheme.typography.labelSmall)
        content()
    }
}

@Composable
private fun StatusRow(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, color = LoopixTheme.colors.textPrimary, style = LoopixTheme.typography.bodyMedium)
        Text(value, color = LoopixTheme.colors.active, style = LoopixTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun OptionSelector(label: String, options: List<String>, selected: String, onSelect: (String) -> Unit) {
    Column {
        Text(label, color = LoopixTheme.colors.textPrimary, style = LoopixTheme.typography.bodyMedium)
        Spacer(Modifier.height(4.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            options.forEach { opt ->
                val isSelected = opt == selected
                Box(
                    modifier = Modifier
                        .background(if (isSelected) LoopixTheme.colors.brand else LoopixTheme.colors.background, RoundedCornerShape(4.dp))
                        .clickable { onSelect(opt) }
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        opt,
                        color = if (isSelected) Color.White else LoopixTheme.colors.textSecondary,
                        style = LoopixTheme.typography.labelSmall
                    )
                }
            }
        }
    }
}

@Composable
private fun ToggleRow(label: String, description: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().clickable { onCheckedChange(!checked) }.padding(vertical = 4.dp)) {
        Column(modifier = Modifier.weight(1f)) {
            Text(label, color = LoopixTheme.colors.textPrimary, style = LoopixTheme.typography.bodyMedium)
            Text(description, color = LoopixTheme.colors.textSecondary, style = LoopixTheme.typography.labelSmall)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = LoopixTheme.colors.brand
            )
        )
    }
}
