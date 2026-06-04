package com.example.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.*
import com.example.ui.theme.LoopixTheme
import com.example.arrangement.*
import com.example.audio.NativeAudioEngine
import kotlin.math.*

@Composable
fun RotaryKnob(
    value: Float,
    onValueChange: (Float) -> Unit,
    label: String,
    range: ClosedFloatingPointRange<Float> = 0f..1f,
    modifier: Modifier = Modifier,
    formatter: (Float) -> String = { String.format("%.2f", it) }
) {
    com.example.ui.DawKnob(
        value = value,
        onValueChange = onValueChange,
        valueRange = range,
        label = label,
        valueDisplay = formatter(value),
        knobSize = com.example.ui.KnobSize.Medium,
        modifier = modifier
    )
}

@Composable
fun ParametricEQUI(trackId: Int, plugin: PluginNode) {
    var freq by remember { mutableStateOf(plugin.pluginState["0"] ?: 1000f) }
    var q by remember { mutableStateOf(plugin.pluginState["1"] ?: 0.7f) }
    var gain by remember { mutableStateOf(plugin.pluginState["2"] ?: 0.0f) }

    val setParam = { idx: Int, v: Float -> 
        NativeAudioEngine.setFxParameter(trackId, plugin.nativePluginId, idx, v)
        if (trackId != -1) ArrangementEngine.instance?.setFxPluginParameter(trackId.toString(), plugin.id, idx, v)
    }

    Column(modifier = Modifier.fillMaxWidth().background(LoopixTheme.colors.background).padding(16.dp)) {
        Text("PARAMETRIC EQ", color = LoopixTheme.colors.brand, style = LoopixTheme.typography.labelSmall)
        Spacer(Modifier.height(16.dp))
        
        // Mock Frequency Graph
        Box(modifier = Modifier.fillMaxWidth().height(100.dp).clip(RoundedCornerShape(8.dp)).background(LoopixTheme.colors.surfaceHeader)) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val path = Path()
                path.moveTo(0f, size.height / 2f)
                val peakX = (freq / 20000f) * size.width
                val peakY = size.height / 2f - (gain * 2f)
                val width = (1f / q) * 40f
                
                path.cubicTo(
                    peakX - width, size.height / 2f,
                    peakX, peakY,
                    peakX + width, size.height / 2f
                )
                path.lineTo(size.width, size.height / 2f)
                
                drawPath(path = path, color = LoopixTheme.colors.brand, style = Stroke(width = 2.dp.toPx()))
                drawCircle(color = Color.White, radius = 6.dp.toPx(), center = Offset(peakX, peakY))
            }
        }
        
        Spacer(Modifier.height(16.dp))
        
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceAround) {
            RotaryKnob(value = freq, onValueChange = { freq = it; setParam(0, it) }, label = "Freq", range = 20f..20000f, formatter = { "${it.toInt()} Hz" })
            RotaryKnob(value = gain, onValueChange = { gain = it; setParam(2, it) }, label = "Gain", range = -24f..24f, formatter = { "${String.format("%.1f", it)} dB" })
            RotaryKnob(value = q, onValueChange = { q = it; setParam(1, it) }, label = "Q", range = 0.1f..10f)
        }
    }
}

@Composable
fun CompressorUI(trackId: Int, plugin: PluginNode) {
    var threshold by remember { mutableStateOf(plugin.pluginState["0"] ?: -20f) }
    var ratio by remember { mutableStateOf(plugin.pluginState["1"] ?: 4f) }
    var attack by remember { mutableStateOf(plugin.pluginState["2"] ?: 10f) }
    var release by remember { mutableStateOf(plugin.pluginState["3"] ?: 100f) }
    var makeup by remember { mutableStateOf(plugin.pluginState["4"] ?: 0f) }

    val setParam = { idx: Int, v: Float -> 
        NativeAudioEngine.setFxParameter(trackId, plugin.nativePluginId, idx, v)
        if (trackId != -1) ArrangementEngine.instance?.setFxPluginParameter(trackId.toString(), plugin.id, idx, v)
    }

    Column(modifier = Modifier.fillMaxWidth().background(LoopixTheme.colors.background).padding(16.dp)) {
        Text("COMPRESSION DYNAMICS", color = LoopixTheme.colors.brand, style = LoopixTheme.typography.labelSmall)
        Spacer(Modifier.height(16.dp))
        
        // Transfer Curve
        Box(modifier = Modifier.fillMaxWidth().height(100.dp).clip(RoundedCornerShape(8.dp)).background(LoopixTheme.colors.surfaceHeader)) {
            Canvas(modifier = Modifier.fillMaxSize().padding(16.dp)) {
                val dbRange = 60f
                val threshX = ((threshold + dbRange) / dbRange) * size.width
                val threshY = size.height - threshX
                
                val path = Path()
                path.moveTo(0f, size.height)
                path.lineTo(threshX, threshY)
                val dx = size.width - threshX
                val dy = dx / ratio
                path.lineTo(size.width, threshY - dy)
                
                drawPath(path = path, color = LoopixTheme.colors.brand, style = Stroke(width = 3.dp.toPx()))
                drawCircle(color = LoopixTheme.colors.brand, radius = 4.dp.toPx(), center = Offset(threshX, threshY))
            }
        }
        
        Spacer(Modifier.height(16.dp))
        
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            RotaryKnob(value = threshold, onValueChange = { threshold = it; setParam(0, it) }, label = "Thresh", range = -60f..0f, formatter = { "${it.toInt()} dB" })
            RotaryKnob(value = ratio, onValueChange = { ratio = it; setParam(1, it) }, label = "Ratio", range = 1f..20f, formatter = { "${String.format("%.1f", it)}:1" })
            RotaryKnob(value = makeup, onValueChange = { makeup = it; setParam(4, it) }, label = "Gain", range = -12f..24f, formatter = { "${it.toInt()} dB" })
        }
        Spacer(Modifier.height(16.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            RotaryKnob(value = attack, onValueChange = { attack = it; setParam(2, it) }, label = "Attack", range = 0.1f..100f, formatter = { "${it.toInt()} ms" })
            RotaryKnob(value = release, onValueChange = { release = it; setParam(3, it) }, label = "Release", range = 10f..1000f, formatter = { "${it.toInt()} ms" })
        }
    }
}

@Composable
fun LimiterUI(trackId: Int, plugin: PluginNode) {
    var threshold by remember { mutableStateOf(plugin.pluginState["0"] ?: -6.0f) }
    var ceiling by remember { mutableStateOf(plugin.pluginState["1"] ?: -0.3f) }
    var release by remember { mutableStateOf(plugin.pluginState["2"] ?: 100f) }
    
    val setParam = { idx: Int, v: Float -> 
        NativeAudioEngine.setFxParameter(trackId, plugin.nativePluginId, idx, v)
        if (trackId != -1) ArrangementEngine.instance?.setFxPluginParameter(trackId.toString(), plugin.id, idx, v)
    }
    
    Column(modifier = Modifier.fillMaxWidth().background(LoopixTheme.colors.background).padding(16.dp)) {
        Text("MAXIMIZER", color = LoopixTheme.colors.brand, style = LoopixTheme.typography.labelSmall)
        Spacer(Modifier.height(16.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            RotaryKnob(value = threshold, onValueChange = { threshold = it; setParam(0, it) }, label = "Threshold", range = -30f..0f, formatter = { "${it.toInt()} dB" })
            RotaryKnob(value = ceiling, onValueChange = { ceiling = it; setParam(1, it) }, label = "Ceiling", range = -12f..0f, formatter = { "${String.format("%.1f", it)} dB" })
            RotaryKnob(value = release, onValueChange = { release = it; setParam(2, it) }, label = "Release", range = 10f..1000f, formatter = { "${it.toInt()} ms" })
        }
    }
}

@Composable
fun SaturatorUI(trackId: Int, plugin: PluginNode) {
    var drive by remember { mutableStateOf(plugin.pluginState["0"] ?: 0.5f) }
    
    val setParam = { idx: Int, v: Float -> 
        NativeAudioEngine.setFxParameter(trackId, plugin.nativePluginId, idx, v)
        if (trackId != -1) ArrangementEngine.instance?.setFxPluginParameter(trackId.toString(), plugin.id, idx, v)
    }

    Column(modifier = Modifier.fillMaxWidth().background(LoopixTheme.colors.background).padding(16.dp)) {
        Text("SATURATION / EXCITER", color = LoopixTheme.colors.brand, style = LoopixTheme.typography.labelSmall)
        Spacer(Modifier.height(16.dp))
        
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            RotaryKnob(value = drive, onValueChange = { drive = it; setParam(0, it) }, label = "Drive", range = 0f..1f)
            RotaryKnob(value = 0.5f, onValueChange = { /* Placeholder mix */ }, label = "Warmth", range = 0f..1f)
            RotaryKnob(value = 1.0f, onValueChange = { /* Placeholder makeup */ }, label = "Mix", range = 0f..1f)
        }
    }
}

@Composable
fun StereoImagerUI(trackId: Int, plugin: PluginNode) {
    var width by remember { mutableStateOf(plugin.pluginState["0"] ?: 1.0f) }
    
    val setParam = { idx: Int, v: Float -> 
        NativeAudioEngine.setFxParameter(trackId, plugin.nativePluginId, idx, v)
        if (trackId != -1) ArrangementEngine.instance?.setFxPluginParameter(trackId.toString(), plugin.id, idx, v)
    }

    Column(modifier = Modifier.fillMaxWidth().background(LoopixTheme.colors.background).padding(16.dp)) {
        Text("STEREO IMAGER", color = LoopixTheme.colors.brand, style = LoopixTheme.typography.labelSmall)
        Spacer(Modifier.height(16.dp))
        
        Box(modifier = Modifier.fillMaxWidth().height(100.dp).clip(RoundedCornerShape(8.dp)).background(LoopixTheme.colors.surfaceHeader)) {
            Canvas(modifier = Modifier.fillMaxSize().padding(16.dp)) {
                val center = Offset(size.width/2, size.height)
                val maxRadius = size.height
                val spreadAngle = 45f * width
                val leftAngle = 270f - spreadAngle
                
                drawArc(
                    color = LoopixTheme.colors.accentCyan.copy(alpha = 0.3f),
                    startAngle = leftAngle,
                    sweepAngle = spreadAngle * 2f,
                    useCenter = true,
                    topLeft = Offset(center.x - maxRadius, center.y - maxRadius),
                    size = Size(maxRadius * 2, maxRadius * 2)
                )
                
                drawLine(color = LoopixTheme.colors.border, start = center, end = Offset(center.x, 0f), strokeWidth = 1.dp.toPx())
            }
        }
        
        Spacer(Modifier.height(16.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            RotaryKnob(value = width, onValueChange = { width = it; setParam(0, it) }, label = "Width", range = 0f..3f, formatter = { "${String.format("%.1f", it * 100)}%" })
            RotaryKnob(value = 0.0f, onValueChange = { /* Mid */ }, label = "Mid Gain", range = -12f..12f, formatter = { "${it.toInt()} dB" })
            RotaryKnob(value = 0.0f, onValueChange = { /* Side */ }, label = "Side Gain", range = -12f..12f, formatter = { "${it.toInt()} dB" })
        }
    }
}

@Composable
fun MultibandCompressorUI(trackId: Int, plugin: PluginNode) {
    var lowGain by remember { mutableStateOf(plugin.pluginState["0"] ?: 0f) }
    var midGain by remember { mutableStateOf(plugin.pluginState["1"] ?: 0f) }
    var highGain by remember { mutableStateOf(plugin.pluginState["2"] ?: 0f) }

    val setParam = { idx: Int, v: Float -> 
        NativeAudioEngine.setFxParameter(trackId, plugin.nativePluginId, idx, v)
        if (trackId != -1) ArrangementEngine.instance?.setFxPluginParameter(trackId.toString(), plugin.id, idx, v)
    }

    Column(modifier = Modifier.fillMaxWidth().background(LoopixTheme.colors.background).padding(16.dp)) {
        Text("MULTIBAND COMPRESSOR", color = LoopixTheme.colors.brand, style = LoopixTheme.typography.labelSmall)
        Spacer(Modifier.height(16.dp))
        
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            RotaryKnob(value = lowGain, onValueChange = { lowGain = it; setParam(0, it) }, label = "Low Gain", range = -24f..24f, formatter = { "${it.toInt()} dB" })
            RotaryKnob(value = midGain, onValueChange = { midGain = it; setParam(1, it) }, label = "Mid Gain", range = -24f..24f, formatter = { "${it.toInt()} dB" })
            RotaryKnob(value = highGain, onValueChange = { highGain = it; setParam(2, it) }, label = "High Gain", range = -24f..24f, formatter = { "${it.toInt()} dB" })
        }
    }
}

@Composable
fun DynamicEQUI(trackId: Int, plugin: PluginNode) {
    var freq by remember { mutableStateOf(plugin.pluginState["0"] ?: 1000f) }
    var dynThr by remember { mutableStateOf(plugin.pluginState["1"] ?: -12f) }
    var dynRange by remember { mutableStateOf(plugin.pluginState["2"] ?: -6f) }

    val setParam = { idx: Int, v: Float -> 
        NativeAudioEngine.setFxParameter(trackId, plugin.nativePluginId, idx, v)
        if (trackId != -1) ArrangementEngine.instance?.setFxPluginParameter(trackId.toString(), plugin.id, idx, v)
    }

    Column(modifier = Modifier.fillMaxWidth().background(LoopixTheme.colors.background).padding(16.dp)) {
        Text("DYNAMIC EQ", color = LoopixTheme.colors.brand, style = LoopixTheme.typography.labelSmall)
        Spacer(Modifier.height(16.dp))
        
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            RotaryKnob(value = freq, onValueChange = { freq = it; setParam(0, it) }, label = "Freq", range = 20f..20000f, formatter = { "${it.toInt()} Hz" })
            RotaryKnob(value = dynThr, onValueChange = { dynThr = it; setParam(1, it) }, label = "Threshold", range = -60f..0f, formatter = { "${it.toInt()} dB" })
            RotaryKnob(value = dynRange, onValueChange = { dynRange = it; setParam(2, it) }, label = "Range", range = -24f..24f, formatter = { "${it.toInt()} dB" })
        }
    }
}


