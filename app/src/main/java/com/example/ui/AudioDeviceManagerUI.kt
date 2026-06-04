package com.example.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.audio.AudioDevice
import com.example.audio.AudioDeviceManager
import com.example.audio.NativeAudioEngine
import com.example.ui.theme.LoopixTheme
import kotlinx.coroutines.delay

@Composable
fun AudioDeviceManagerUI(
    deviceManager: AudioDeviceManager,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val inputDevices by deviceManager.inputDevices.collectAsState()
    val outputDevices by deviceManager.outputDevices.collectAsState()
    val selectedInput by deviceManager.selectedInputDevice.collectAsState()
    val selectedOutput by deviceManager.selectedOutputDevice.collectAsState()

    var cpuLoad by remember { mutableStateOf(0f) }
    var latency by remember { mutableStateOf(0.0) }
    var xruns by remember { mutableStateOf(0) }
    var bufferSize by remember { mutableStateOf(0) }
    
    // Auto-refresh diagnostics
    LaunchedEffect(Unit) {
        while(true) {
            cpuLoad = NativeAudioEngine.getCpuLoad()
            latency = NativeAudioEngine.getLatency()
            xruns = NativeAudioEngine.getUnderruns()
            bufferSize = NativeAudioEngine.getBufferSizeInFrames()
            delay(500)
        }
    }

    Surface(
        modifier = modifier.fillMaxSize(),
        color = LoopixTheme.colors.background
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Audio Device Manager", style = MaterialTheme.typography.headlineMedium, color = LoopixTheme.colors.textPrimary)
                IconButton(onClick = onClose) {
                    Text("X", color = LoopixTheme.colors.textSecondary)
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Row(modifier = Modifier.weight(1f)) {
                // Left Column: Device Selection
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Text("OUTPUT DEVICE SELECTION", style = MaterialTheme.typography.titleSmall, color = LoopixTheme.colors.accentCyan)
                    DeviceList(devices = outputDevices, selectedDevice = selectedOutput, onSelect = { deviceManager.selectOutputDevice(it.id) })

                    Spacer(modifier = Modifier.height(16.dp))
                    
                    Text("INPUT DEVICE SELECTION", style = MaterialTheme.typography.titleSmall, color = LoopixTheme.colors.accentOrange)
                    DeviceList(devices = inputDevices, selectedDevice = selectedInput, onSelect = { deviceManager.selectInputDevice(it.id) })
                }

                // Right Column: Settings & Diagnostics
                Column(modifier = Modifier.weight(1f).padding(start = 8.dp)) {
                    // Sample Rate Management
                    CardConfigArea("SAMPLE RATE MANAGEMENT") {
                        val rates = listOf(44100, 48000, 88200, 96000, 192000)
                        var currentRate by remember { mutableStateOf(NativeAudioEngine.getSampleRate()) }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                            rates.forEach { rate ->
                                FilterChip(
                                    selected = currentRate == rate,
                                    onClick = { currentRate = rate; deviceManager.selectSampleRate(rate) },
                                    label = { Text("$rate Hz", color = if (currentRate == rate) Color.Black else Color.White) },
                                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = LoopixTheme.colors.accentCyan)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    // Audio Backend Control
                    CardConfigArea("AUDIO BACKEND CONTROL") {
                        val backends = listOf(0 to "Auto", 1 to "AAudio", 2 to "OpenSLES")
                        var currentApi by remember { mutableStateOf(NativeAudioEngine.getAudioApi()) }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                            backends.forEach { (apiId, name) ->
                                FilterChip(
                                    selected = currentApi == apiId,
                                    onClick = { currentApi = apiId; deviceManager.setAudioApi(apiId) },
                                    label = { Text(name, color = if (currentApi == apiId) Color.Black else Color.White) },
                                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = LoopixTheme.colors.accentPurple)
                                )
                            }
                        }
                    }
                    
                    Spacer(modifier = Modifier.height(16.dp))
                    
                    // Buffer Size Control
                    CardConfigArea("BUFFER SIZE / LATENCY") {
                        val sizes = listOf(1 to "Balanced", 0 to "Low", 2 to "Safe")
                        var currentMode by remember { mutableStateOf(1) } // Default Balanced equivalent
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                            sizes.forEach { (modeIdx, name) ->
                                FilterChip(
                                    selected = currentMode == modeIdx,
                                    onClick = { 
                                        currentMode = modeIdx
                                        NativeAudioEngine.setLatencyMode(modeIdx)
                                        NativeAudioEngine.restart()
                                    },
                                    label = { Text(name, color = if (currentMode == modeIdx) Color.Black else Color.White) },
                                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = LoopixTheme.colors.accentLime)
                                )
                            }
                        }
                        Text("Active Buffer Size: $bufferSize frames", style = MaterialTheme.typography.bodySmall, color = LoopixTheme.colors.textSecondary)
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    // Performance Monitor (Diagnostics)
                    CardConfigArea("HARDWARE DIAGNOSTICS") {
                        Column {
                            DiagnosticRow("XRUN Count (Underruns/Overruns)", "$xruns")
                            DiagnosticRow("Audio Thread Load", "${String.format("%.1f", cpuLoad * 100)}%")
                            DiagnosticRow("Current Latency", "${String.format("%.2f", latency * 1000)} ms")
                            DiagnosticRow("Active Backend", if (NativeAudioEngine.getAudioApi() == 1) "AAudio" else if (NativeAudioEngine.getAudioApi() == 2) "OpenSLES" else "Auto / Unspecified")
                            
                            if (selectedOutput?.type == android.media.AudioDeviceInfo.TYPE_BLUETOOTH_A2DP || 
                                selectedOutput?.type == android.media.AudioDeviceInfo.TYPE_BLUETOOTH_SCO) {
                                Spacer(Modifier.height(8.dp))
                                Text("⚠️ Bluetooth device detected. Expect higher latency.", color = LoopixTheme.colors.accentOrange, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DeviceList(
    devices: List<AudioDevice>,
    selectedDevice: AudioDevice?,
    onSelect: (AudioDevice) -> Unit
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 200.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(LoopixTheme.colors.surface),
        contentPadding = PaddingValues(8.dp)
    ) {
        items(devices) { device ->
            val isSelected = selectedDevice?.id == device.id || (selectedDevice == null && device.id == devices.firstOrNull()?.id)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(4.dp))
                    .background(if (isSelected) LoopixTheme.colors.borderLight else Color.Transparent)
                    .padding(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                RadioButton(
                    selected = isSelected,
                    onClick = { onSelect(device) },
                    colors = RadioButtonDefaults.colors(selectedColor = LoopixTheme.colors.brand)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column {
                    Text(device.name, color = LoopixTheme.colors.textPrimary, style = MaterialTheme.typography.bodyMedium)
                    val channels = device.channelCount.joinToString()
                    val rates = device.sampleRates.take(3).joinToString() + if (device.sampleRates.size > 3) "..." else ""
                    Text(
                        "Channels: [${if(channels.isEmpty()) "Auto" else channels}]  Rates: [${if(rates.isEmpty()) "Auto" else rates}]",
                        color = LoopixTheme.colors.textSecondary,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }
        if (devices.isEmpty()) {
            item {
                Text("No devices found", color = LoopixTheme.colors.textSecondary, modifier = Modifier.padding(8.dp))
            }
        }
    }
}

@Composable
private fun CardConfigArea(title: String, content: @Composable () -> Unit) {
    Column {
        Text(title, style = MaterialTheme.typography.titleSmall, color = LoopixTheme.colors.textSecondary, modifier = Modifier.padding(bottom = 8.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(LoopixTheme.colors.surface)
                .padding(12.dp)
        ) {
            content()
        }
    }
}

@Composable
private fun DiagnosticRow(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, color = LoopixTheme.colors.textSecondary, style = MaterialTheme.typography.bodyMedium)
        Text(value, color = LoopixTheme.colors.textPrimary, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
    }
}
