package com.example.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.arrangement.ArrangementEngine
import com.example.arrangement.PluginNode
import com.example.audio.NativeAudioEngine
import com.example.ui.theme.LoopixTheme
import kotlin.math.max
import kotlin.math.min

enum class ParamControlType {
    KNOB, SLIDER_HORIZONTAL, SLIDER_VERTICAL, TOGGLE, DROPDOWN, XY_PAD
}

data class PluginParameterModel(
    val index: Int,
    val name: String,
    val defaultValue: Float = 0.5f,
    val range: ClosedFloatingPointRange<Float> = 0f..1f,
    val controlType: ParamControlType = ParamControlType.KNOB,
    val options: List<String> = emptyList(), // For dropdown
    val valueLabelDisplay: (Float) -> String = { String.format(java.util.Locale.US, "%.2f", it) },
    val indexY: Int = -1 // secondary index for XY Pad (Y axis)
)

object UniversalPluginRegistry {
    fun getParametersForPlugin(pluginName: String): List<PluginParameterModel> {
        return when (pluginName) {
            "Reverb" -> listOf(
                PluginParameterModel(0, "Room Size", 0.8f, 0f..1f, ParamControlType.KNOB),
                PluginParameterModel(1, "Damping", 0.5f, 0f..1f, ParamControlType.KNOB),
                PluginParameterModel(2, "Mix", 0.3f, 0f..1f, ParamControlType.KNOB),
                PluginParameterModel(3, "Width", 1.0f, 0f..1f, ParamControlType.KNOB)
            )
            "Delay" -> listOf(
                PluginParameterModel(0, "Time", 0.3f, 0f..1f, ParamControlType.KNOB, valueLabelDisplay = { "${(it * 1000).toInt()}ms" }),
                PluginParameterModel(1, "Feedback", 0.4f, 0f..1f, ParamControlType.KNOB),
                PluginParameterModel(2, "Mix", 0.5f, 0f..1f, ParamControlType.KNOB),
                PluginParameterModel(3, "Sync", 1f, 0f..1f, ParamControlType.TOGGLE, valueLabelDisplay = { if (it > 0.5f) "ON" else "OFF" }),
                PluginParameterModel(4, "Mode", 1f, 0f..1f, ParamControlType.TOGGLE, valueLabelDisplay = { if (it > 0.5f) "PingPong" else "Normal" })
            )
            "EQ", "Parametric EQ" -> listOf(
                // Band 1 (Low Shelf) -> index 1*6 = 6
                PluginParameterModel(8, "Low Freq", 150f, 20f..500f, ParamControlType.KNOB, valueLabelDisplay = { "${it.toInt()}Hz" }),
                PluginParameterModel(9, "Low Gain", 0f, -24f..24f, ParamControlType.KNOB, valueLabelDisplay = { "${it.toInt()}dB" }),
                PluginParameterModel(10, "Low Q", 1f, 0.1f..10f, ParamControlType.KNOB, valueLabelDisplay = { String.format(java.util.Locale.US, "%.1f", it) }),
                
                // Band 3 (Low Mid) -> index 3*6 = 18
                PluginParameterModel(20, "L-Mid Freq", 1000f, 200f..2000f, ParamControlType.KNOB, valueLabelDisplay = { "${it.toInt()}Hz" }),
                PluginParameterModel(21, "L-Mid Gain", 0f, -24f..24f, ParamControlType.KNOB, valueLabelDisplay = { "${it.toInt()}dB" }),
                PluginParameterModel(22, "L-Mid Q", 1f, 0.1f..10f, ParamControlType.KNOB, valueLabelDisplay = { String.format(java.util.Locale.US, "%.1f", it) }),
                
                // Band 5 (High Mid) -> index 5*6 = 30
                PluginParameterModel(32, "H-Mid Freq", 6000f, 1000f..10000f, ParamControlType.KNOB, valueLabelDisplay = { "${it.toInt()}Hz" }),
                PluginParameterModel(33, "H-Mid Gain", 0f, -24f..24f, ParamControlType.KNOB, valueLabelDisplay = { "${it.toInt()}dB" }),
                PluginParameterModel(34, "H-Mid Q", 1f, 0.1f..10f, ParamControlType.KNOB, valueLabelDisplay = { String.format(java.util.Locale.US, "%.1f", it) }),
                
                // Band 6 (High Shelf) -> index 6*6 = 36
                PluginParameterModel(38, "High Freq", 10000f, 2000f..20000f, ParamControlType.KNOB, valueLabelDisplay = { "${it.toInt()}Hz" }),
                PluginParameterModel(39, "High Gain", 0f, -24f..24f, ParamControlType.KNOB, valueLabelDisplay = { "${it.toInt()}dB" }),
                PluginParameterModel(40, "High Q", 1f, 0.1f..10f, ParamControlType.KNOB, valueLabelDisplay = { String.format(java.util.Locale.US, "%.1f", it) })
            )
            "Compressor" -> listOf(
                PluginParameterModel(0, "Threshold", -12f, -60f..0f, ParamControlType.SLIDER_HORIZONTAL, valueLabelDisplay = { "${it.toInt()}dB" }),
                PluginParameterModel(1, "Ratio", 4f, 1f..20f, ParamControlType.KNOB, valueLabelDisplay = { "${it.toInt()}:1" }),
                PluginParameterModel(2, "Attack", 0.02f, 0.001f..0.2f, ParamControlType.KNOB, valueLabelDisplay = { "${(it * 1000).toInt()}ms" }),
                PluginParameterModel(3, "Release", 0.1f, 0.01f..1.0f, ParamControlType.KNOB, valueLabelDisplay = { "${(it * 1000).toInt()}ms" }),
                PluginParameterModel(4, "Makeup", 0f, 0f..24f, ParamControlType.KNOB, valueLabelDisplay = { "${it.toInt()}dB" })
            )
            "Distortion" -> listOf(
                PluginParameterModel(0, "Drive", 1.0f, 1f..40f, ParamControlType.KNOB, valueLabelDisplay = { "${it.toInt()}" }),
                PluginParameterModel(1, "Mix", 1.0f, 0f..1f, ParamControlType.KNOB, valueLabelDisplay = { "${(it * 100).toInt()}%" }),
                PluginParameterModel(2, "Mode", 0f, 0f..5f, ParamControlType.KNOB, valueLabelDisplay = { 
                    when(it.toInt()) {
                        0 -> "Tube"
                        1 -> "Tape"
                        2 -> "Soft"
                        3 -> "Hard"
                        4 -> "Fold"
                        else -> "Crush"
                    }
                }),
                PluginParameterModel(3, "Tone", 20000f, 20f..20000f, ParamControlType.KNOB, valueLabelDisplay = { "${it.toInt()}Hz" }),
                PluginParameterModel(4, "Bias", 0.0f, -0.5f..0.5f, ParamControlType.KNOB),
                PluginParameterModel(5, "Bit Depth", 16f, 1f..24f, ParamControlType.KNOB, valueLabelDisplay = { "${it.toInt()}bit" }),
                PluginParameterModel(6, "Downsample", 1f, 1f..40f, ParamControlType.KNOB, valueLabelDisplay = { "${it.toInt()}x" })
            )
            "Dynamic EQ" -> listOf(
                PluginParameterModel(0, "Freq", 1000f, 20f..20000f, ParamControlType.KNOB, valueLabelDisplay = { "${it.toInt()}Hz" }),
                PluginParameterModel(1, "Threshold", -20f, -60f..0f, ParamControlType.KNOB, valueLabelDisplay = { "${it.toInt()}dB" }),
                PluginParameterModel(2, "Ratio", 2f, 1f..10f, ParamControlType.KNOB),
                PluginParameterModel(3, "Attack", 0.01f, 0.001f..0.1f, ParamControlType.KNOB, valueLabelDisplay = { "${(it * 1000).toInt()}ms" }),
                PluginParameterModel(4, "Release", 0.1f, 0.01f..1.0f, ParamControlType.KNOB, valueLabelDisplay = { "${(it * 1000).toInt()}ms" })
            )
            "De-Esser" -> listOf(
                PluginParameterModel(0, "Freq", 7000f, 3000f..12000f, ParamControlType.KNOB, valueLabelDisplay = { "${it.toInt()}Hz" }),
                PluginParameterModel(1, "Threshold", -15f, -60f..0f, ParamControlType.KNOB, valueLabelDisplay = { "${it.toInt()}dB" }),
                PluginParameterModel(2, "Depth", 1f, 0f..1f, ParamControlType.KNOB)
            )
            "Gate" -> listOf(
                PluginParameterModel(0, "Threshold", -40f, -80f..0f, ParamControlType.SLIDER_HORIZONTAL, valueLabelDisplay = { "${it.toInt()}dB" }),
                PluginParameterModel(1, "Attack", 0.005f, 0.001f..0.1f, ParamControlType.KNOB, valueLabelDisplay = { "${(it * 1000).toInt()}ms" }),
                PluginParameterModel(2, "Release", 0.2f, 0.01f..1.0f, ParamControlType.KNOB, valueLabelDisplay = { "${(it * 1000).toInt()}ms" }),
                PluginParameterModel(3, "Hold", 0.05f, 0f..0.5f, ParamControlType.KNOB, valueLabelDisplay = { "${(it * 1000).toInt()}ms" })
            )
            "Utility" -> listOf(
                PluginParameterModel(0, "Gain", 0f, -24f..24f, ParamControlType.KNOB, valueLabelDisplay = { "${it.toInt()}dB" }),
                PluginParameterModel(1, "Pan", 0f, -1f..1f, ParamControlType.SLIDER_HORIZONTAL, valueLabelDisplay = { if (it < 0) "${-(it * 100).toInt()}L" else if (it > 0) "${(it * 100).toInt()}R" else "C" }),
                PluginParameterModel(2, "Phase L", 0f, 0f..1f, ParamControlType.TOGGLE, valueLabelDisplay = { if (it > 0.5f) "Invert" else "Normal" }),
                PluginParameterModel(3, "Phase R", 0f, 0f..1f, ParamControlType.TOGGLE, valueLabelDisplay = { if (it > 0.5f) "Invert" else "Normal" }),
                PluginParameterModel(4, "Width", 1f, 0f..2f, ParamControlType.KNOB, valueLabelDisplay = { "${(it * 100).toInt()}%" }),
                PluginParameterModel(5, "Balance", 0f, -1f..1f, ParamControlType.KNOB),
                PluginParameterModel(6, "Mono", 0f, 0f..1f, ParamControlType.TOGGLE, valueLabelDisplay = { if (it > 0.5f) "Mono" else "Stereo" }),
                PluginParameterModel(7, "Mute L", 0f, 0f..1f, ParamControlType.TOGGLE, valueLabelDisplay = { if (it > 0.5f) "Mute" else "On" }),
                PluginParameterModel(8, "Mute R", 0f, 0f..1f, ParamControlType.TOGGLE, valueLabelDisplay = { if (it > 0.5f) "Mute" else "On" })
            )
            "Exciter" -> listOf(
                PluginParameterModel(0, "Drive", 0.5f, 0f..1f, ParamControlType.KNOB),
                PluginParameterModel(1, "Color", 0.5f, 0f..1f, ParamControlType.KNOB),
                PluginParameterModel(2, "Mix", 0.2f, 0f..1f, ParamControlType.KNOB)
            )
            "DeEsser" -> listOf(
                PluginParameterModel(0, "Freq", 6000f, 4000f..12000f, ParamControlType.KNOB, valueLabelDisplay = { "${it.toInt()}Hz" }),
                PluginParameterModel(1, "Threshold", -20f, -60f..0f, ParamControlType.KNOB, valueLabelDisplay = { "${it.toInt()}dB" }),
                PluginParameterModel(2, "Ratio", 4f, 1f..10f, ParamControlType.KNOB),
                PluginParameterModel(3, "Attack", 0.005f, 0.001f..0.05f, ParamControlType.KNOB, valueLabelDisplay = { "${(it * 1000).toInt()}ms" }),
                PluginParameterModel(4, "Release", 0.05f, 0.01f..0.5f, ParamControlType.KNOB, valueLabelDisplay = { "${(it * 1000).toInt()}ms" }),
                PluginParameterModel(5, "Mode", 0f, 0f..1f, ParamControlType.TOGGLE, valueLabelDisplay = { if (it > 0.5f) "Split" else "Wide" }),
                PluginParameterModel(6, "Bandwidth", 1f, 0.1f..5f, ParamControlType.KNOB)
            )
            "Noise Gate Pro" -> listOf(
                PluginParameterModel(0, "Threshold", -40f, -80f..0f, ParamControlType.SLIDER_HORIZONTAL, valueLabelDisplay = { "${it.toInt()}dB" }),
                PluginParameterModel(1, "Attack", 0.01f, 0.001f..0.1f, ParamControlType.KNOB, valueLabelDisplay = { "${(it * 1000).toInt()}ms" }),
                PluginParameterModel(2, "Hold", 0.05f, 0f..1f, ParamControlType.KNOB, valueLabelDisplay = { "${(it * 1000).toInt()}ms" }),
                PluginParameterModel(3, "Release", 0.1f, 0.01f..2f, ParamControlType.KNOB, valueLabelDisplay = { "${(it * 1000).toInt()}ms" }),
                PluginParameterModel(4, "Range", 80f, 0f..80f, ParamControlType.KNOB, valueLabelDisplay = { "${it.toInt()}dB" }),
                PluginParameterModel(5, "Hysteresis", 3f, 0f..10f, ParamControlType.KNOB, valueLabelDisplay = { "${it.toInt()}dB" })
            )
            "Channel Strip" -> listOf(
                PluginParameterModel(0, "In Gain", 0f, -24f..24f, ParamControlType.KNOB),
                PluginParameterModel(1, "Gate Thr", -80f, -80f..0f, ParamControlType.KNOB),
                PluginParameterModel(2, "Comp Thr", -10f, -60f..0f, ParamControlType.KNOB),
                PluginParameterModel(3, "Comp Rat", 4f, 1f..10f, ParamControlType.KNOB),
                PluginParameterModel(4, "Eq Low", 0f, -15f..15f, ParamControlType.KNOB),
                PluginParameterModel(5, "Eq Mid", 0f, -15f..15f, ParamControlType.KNOB),
                PluginParameterModel(6, "Eq High", 0f, -15f..15f, ParamControlType.KNOB),
                PluginParameterModel(7, "Drive", 0f, 0f..10f, ParamControlType.KNOB),
                PluginParameterModel(8, "Out Gain", 0f, -24f..24f, ParamControlType.KNOB)
            )
            "Parallel Processor" -> listOf(
                PluginParameterModel(0, "Blend", 0.5f, 0f..1f, ParamControlType.KNOB, valueLabelDisplay = { "${(it * 100).toInt()}%" })
            )
            "Frequency Analyzer", "Oscilloscope" -> listOf(
                PluginParameterModel(0, "Refresh Rate", 30f, 10f..60f, ParamControlType.KNOB)
            )
            "Transient Shaper" -> listOf(
                PluginParameterModel(0, "Attack", 0f, -1f..1f, ParamControlType.KNOB, valueLabelDisplay = { String.format(java.util.Locale.US, "%.2f", it) }),
                PluginParameterModel(1, "Sustain", 0f, -1f..1f, ParamControlType.KNOB, valueLabelDisplay = { String.format(java.util.Locale.US, "%.2f", it) }),
                PluginParameterModel(2, "Sens", 0.5f, 0f..1f, ParamControlType.KNOB),
                PluginParameterModel(3, "Output", 0f, -12f..12f, ParamControlType.KNOB, valueLabelDisplay = { "${it.toInt()}dB" }),
                PluginParameterModel(4, "Mix", 1.0f, 0f..1f, ParamControlType.KNOB)
            )
            "Upward Compressor" -> listOf(
                PluginParameterModel(0, "Threshold", -30f, -60f..0f, ParamControlType.KNOB, valueLabelDisplay = { "${it.toInt()}dB" }),
                PluginParameterModel(1, "Ratio", 2f, 1f..10f, ParamControlType.KNOB),
                PluginParameterModel(2, "Attack", 0.01f, 0.001f..0.2f, ParamControlType.KNOB, valueLabelDisplay = { "${(it * 1000).toInt()}ms" }),
                PluginParameterModel(3, "Release", 0.1f, 0.01f..1f, ParamControlType.KNOB, valueLabelDisplay = { "${(it * 1000).toInt()}ms" }),
                PluginParameterModel(4, "Range", 12f, 0f..24f, ParamControlType.KNOB, valueLabelDisplay = { "${it.toInt()}dB" }),
                PluginParameterModel(5, "Mix", 1.0f, 0f..1f, ParamControlType.KNOB)
            )
            "Glue Compressor" -> listOf(
                PluginParameterModel(0, "Threshold", -10f, -40f..0f, ParamControlType.KNOB, valueLabelDisplay = { "${it.toInt()}dB" }),
                PluginParameterModel(1, "Ratio", 4f, 1f..10f, ParamControlType.KNOB),
                PluginParameterModel(2, "Attack", 0.01f, 0.001f..0.03f, ParamControlType.KNOB, valueLabelDisplay = { "${(it * 1000).toInt()}ms" }),
                PluginParameterModel(3, "Release", 0.4f, 0.05f..1.2f, ParamControlType.KNOB, valueLabelDisplay = { "${(it * 1000).toInt()}ms" }),
                PluginParameterModel(4, "Makeup", 0f, 0f..20f, ParamControlType.KNOB, valueLabelDisplay = { "${it.toInt()}dB" }),
                PluginParameterModel(5, "Soft Knee", 1f, 0f..1f, ParamControlType.TOGGLE, valueLabelDisplay = { if (it > 0.5f) "Soft" else "Hard" }),
                PluginParameterModel(6, "Mix", 1f, 0f..1f, ParamControlType.KNOB)
            )
            "Bus Compressor" -> listOf(
                PluginParameterModel(0, "Threshold", -10f, -40f..0f, ParamControlType.KNOB, valueLabelDisplay = { "${it.toInt()}dB" }),
                PluginParameterModel(1, "Ratio", 2f, 1f..10f, ParamControlType.KNOB),
                PluginParameterModel(2, "Attack", 0.03f, 0.001f..0.1f, ParamControlType.KNOB, valueLabelDisplay = { "${(it * 1000).toInt()}ms" }),
                PluginParameterModel(3, "Release", 0.3f, 0.05f..1.2f, ParamControlType.KNOB, valueLabelDisplay = { "${(it * 1000).toInt()}ms" }),
                PluginParameterModel(4, "Makeup", 0f, 0f..20f, ParamControlType.KNOB, valueLabelDisplay = { "${it.toInt()}dB" }),
                PluginParameterModel(5, "Link", 1f, 0f..1f, ParamControlType.TOGGLE, valueLabelDisplay = { if (it > 0.5f) "ON" else "OFF" }),
                PluginParameterModel(6, "Mix", 1f, 0f..1f, ParamControlType.KNOB)
            )
            "Tape Saturation" -> listOf(
                PluginParameterModel(0, "Drive", 0.3f, 0f..1f, ParamControlType.KNOB),
                PluginParameterModel(1, "Tape Speed", 15f, 7.5f..30f, ParamControlType.KNOB, valueLabelDisplay = { "${it.toInt()}ips" }),
                PluginParameterModel(2, "Wow/Flutter", 0.1f, 0f..1f, ParamControlType.KNOB),
                PluginParameterModel(3, "Mix", 1.0f, 0f..1f, ParamControlType.KNOB)
            )
            "Multiband Compressor" -> listOf(
                PluginParameterModel(0, "X-Over 1", 200f, 20f..1000f, ParamControlType.KNOB, valueLabelDisplay = { "${it.toInt()}Hz" }),
                PluginParameterModel(1, "X-Over 2", 1000f, 100f..5000f, ParamControlType.KNOB, valueLabelDisplay = { "${it.toInt()}Hz" }),
                PluginParameterModel(2, "X-Over 3", 5000f, 1000f..15000f, ParamControlType.KNOB, valueLabelDisplay = { "${it.toInt()}Hz" }),
                
                PluginParameterModel(3, "Low Thr", -10f, -60f..0f, ParamControlType.KNOB, valueLabelDisplay = { "${it.toInt()}dB" }),
                PluginParameterModel(7, "Low Gain", 0f, 0f..24f, ParamControlType.KNOB, valueLabelDisplay = { "${it.toInt()}dB" }),

                PluginParameterModel(10, "LM Thr", -12f, -60f..0f, ParamControlType.KNOB, valueLabelDisplay = { "${it.toInt()}dB" }),
                PluginParameterModel(14, "LM Gain", 0f, 0f..24f, ParamControlType.KNOB, valueLabelDisplay = { "${it.toInt()}dB" }),

                PluginParameterModel(17, "HM Thr", -15f, -60f..0f, ParamControlType.KNOB, valueLabelDisplay = { "${it.toInt()}dB" }),
                PluginParameterModel(21, "HM Gain", 0f, 0f..24f, ParamControlType.KNOB, valueLabelDisplay = { "${it.toInt()}dB" }),

                PluginParameterModel(24, "High Thr", -15f, -60f..0f, ParamControlType.KNOB, valueLabelDisplay = { "${it.toInt()}dB" }),
                PluginParameterModel(28, "High Gain", 0f, 0f..24f, ParamControlType.KNOB, valueLabelDisplay = { "${it.toInt()}dB" })
            )
            "Match EQ" -> listOf(
                PluginParameterModel(0, "Amount", 1f, 0f..1f, ParamControlType.KNOB, valueLabelDisplay = { "${(it * 100).toInt()}%" }),
                PluginParameterModel(1, "Smoothing", 0.5f, 0f..1f, ParamControlType.KNOB)
            )
            "Tonal Balance Analyzer" -> listOf(
                PluginParameterModel(0, "Target", 0f, 0f..2f, ParamControlType.KNOB, valueLabelDisplay = { 
                    when(it.toInt()) {
                        0 -> "Pop"
                        1 -> "EDM"
                        else -> "Classical"
                    }
                })
            )
            "Maximizer", "Limiter" -> listOf(
                PluginParameterModel(0, "Threshold", 0f, -30f..0f, ParamControlType.SLIDER_HORIZONTAL, valueLabelDisplay = { "${it.toInt()}dB" }),
                PluginParameterModel(1, "Ceiling", -0.1f, -6f..0f, ParamControlType.KNOB, valueLabelDisplay = { "${String.format(java.util.Locale.US, "%.1f", it)}dB" }),
                PluginParameterModel(2, "Release", 0.1f, 0.01f..1.0f, ParamControlType.KNOB, valueLabelDisplay = { "${(it * 1000).toInt()}ms" })
            )
            "Mid/Side Processor" -> listOf(
                PluginParameterModel(0, "Mid Level", 0f, -24f..24f, ParamControlType.KNOB, valueLabelDisplay = { "${it.toInt()}dB" }),
                PluginParameterModel(1, "Side Level", 0f, -24f..24f, ParamControlType.KNOB, valueLabelDisplay = { "${it.toInt()}dB" }),
                PluginParameterModel(2, "Mid Width", 1f, 0f..2f, ParamControlType.KNOB, valueLabelDisplay = { "${(it * 100).toInt()}%" }),
                PluginParameterModel(3, "Side Width", 1f, 0f..2f, ParamControlType.KNOB, valueLabelDisplay = { "${(it * 100).toInt()}%" }),
                PluginParameterModel(4, "Mid Solo", 0f, 0f..1f, ParamControlType.TOGGLE, valueLabelDisplay = { if (it > 0.5f) "ON" else "OFF" }),
                PluginParameterModel(5, "Side Solo", 0f, 0f..1f, ParamControlType.TOGGLE, valueLabelDisplay = { if (it > 0.5f) "ON" else "OFF" })
            )
            "True Clipper" -> listOf(
                PluginParameterModel(0, "Threshold", 0f, -24f..0f, ParamControlType.KNOB, valueLabelDisplay = { "${it.toInt()}dB" }),
                PluginParameterModel(1, "Ceiling", 0f, -12f..0f, ParamControlType.KNOB, valueLabelDisplay = { "${String.format(java.util.Locale.US, "%.1f", it)}dB" }),
                PluginParameterModel(2, "Softness", 0f, 0f..100f, ParamControlType.KNOB, valueLabelDisplay = { "${it.toInt()}%" }),
                PluginParameterModel(3, "Oversampling", 1f, 1f..8f, ParamControlType.KNOB, valueLabelDisplay = { "${it.toInt()}x" }),
                PluginParameterModel(4, "Mix", 1f, 0f..1f, ParamControlType.KNOB),
                PluginParameterModel(5, "Mode", 0f, 0f..1f, ParamControlType.TOGGLE, valueLabelDisplay = { if (it > 0.5f) "Hard" else "Soft" })
            )
            "Loudness Processor" -> listOf(
                PluginParameterModel(0, "Target LUFS", -14f, -24f..-6f, ParamControlType.KNOB, valueLabelDisplay = { "${it.toInt()}LUFS" }),
                PluginParameterModel(1, "True Peak TP", -1f, -3f..0f, ParamControlType.KNOB, valueLabelDisplay = { "${String.format(java.util.Locale.US, "%.1f", it)}dB" }),
                PluginParameterModel(2, "Dynamic Preserv", 50f, 0f..100f, ParamControlType.KNOB, valueLabelDisplay = { "${it.toInt()}%" }),
                PluginParameterModel(3, "Loudness Match", 0f, 0f..1f, ParamControlType.TOGGLE, valueLabelDisplay = { if (it > 0.5f) "ON" else "OFF" })
            )
            "Stereo Imager" -> listOf(
                PluginParameterModel(0, "Width", 1f, 0f..2f, ParamControlType.KNOB, valueLabelDisplay = { "${(it * 100).toInt()}%" })
            )
            "Saturator" -> listOf(
                PluginParameterModel(0, "Drive", 0.5f, 0f..1f, ParamControlType.KNOB),
                PluginParameterModel(1, "Tone", 0.5f, 0f..1f, ParamControlType.KNOB),
                PluginParameterModel(2, "Mix", 1.0f, 0f..1f, ParamControlType.KNOB)
            )
            else -> listOf( // Fallback
                PluginParameterModel(0, "Param 1", 0.5f, 0f..1f, ParamControlType.KNOB),
                PluginParameterModel(1, "Param 2", 0.5f, 0f..1f, ParamControlType.KNOB)
            )
        }
    }
}

@Composable
fun PluginEditorHost(
    plugin: PluginNode,
    trackId: String,
    nativeTrackId: Int,
    fxIndex: Int,
    onParameterChange: (Int, Float) -> Unit
) {
    val parameters = remember(plugin.name) { UniversalPluginRegistry.getParametersForPlugin(plugin.name) }
    
    val undoManager = com.example.utils.LocalUndoManager.current
    var pendingFxState by remember { mutableStateOf<Map<String, Float>?>(null) }
    
    val undoController = remember(undoManager, plugin, trackId, nativeTrackId, fxIndex) {
        object : DragUndoController {
            override fun onDragStart() {
                if (pendingFxState == null) {
                    pendingFxState = plugin.pluginState.toMap()
                }
            }
            override fun onDragEnd() {
                val oldState = pendingFxState
                if (oldState != null) {
                    val newState = plugin.pluginState.toMap()
                    undoManager?.execute(com.example.utils.ActionCommand(
                        redoAction = { 
                            val engine = ArrangementEngine.instance
                            newState.forEach { (k, v) -> 
                                val paramIndex = k.toIntOrNull()
                                if (paramIndex != null) {
                                    engine?.setFxPluginParameter(trackId, plugin.id, paramIndex, v)
                                    if (nativeTrackId != -1 && fxIndex != -1) {
                                        com.example.audio.NativeAudioEngine.setFxParameter(nativeTrackId, fxIndex, paramIndex, v)
                                    }
                                }
                            }
                        },
                        undoAction = { 
                            val engine = ArrangementEngine.instance
                            oldState.forEach { (k, v) -> 
                                val paramIndex = k.toIntOrNull()
                                if (paramIndex != null) {
                                    engine?.setFxPluginParameter(trackId, plugin.id, paramIndex, v)
                                    if (nativeTrackId != -1 && fxIndex != -1) {
                                        com.example.audio.NativeAudioEngine.setFxParameter(nativeTrackId, fxIndex, paramIndex, v)
                                    }
                                }
                            }
                        }
                    ))
                    pendingFxState = null
                }
            }
        }
    }

    androidx.compose.runtime.CompositionLocalProvider(LocalDragUndoController provides undoController) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(LoopixTheme.colors.background)
                .padding(12.dp)
        ) {
            // VISUALIZER
            PluginVisualizerHost(
                plugin = plugin,
                trackId = trackId,
                nativeTrackId = nativeTrackId,
                fxIndex = fxIndex,
                onParameterChange = onParameterChange
            )
            
            Text("PARAMETERS", color = LoopixTheme.colors.brand, style = LoopixTheme.typography.labelMini)
            Spacer(Modifier.height(8.dp))
            
            val rows = parameters.chunked(4)
            rows.forEach { rowParams ->
                Row(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp), 
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    rowParams.forEach { paramDesc ->
                        var value by remember(plugin.pluginState[paramDesc.index.toString()]) { 
                            mutableStateOf(plugin.pluginState[paramDesc.index.toString()] ?: paramDesc.defaultValue) 
                        }
                        
                        Box(modifier = Modifier.weight(1f)) {
                            PluginParameterRenderer(
                                paramDesc = paramDesc,
                                value = value,
                                pluginId = plugin.id,
                                trackId = trackId,
                                fxIndex = fxIndex,
                                onValueChange = { newValue ->
                                    value = newValue
                                    onParameterChange(paramDesc.index, newValue)
                                }
                            )
                        }
                    }
                    
                    for (i in 0 until (4 - rowParams.size)) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
fun PluginParameterRenderer(
    paramDesc: PluginParameterModel,
    value: Float,
    pluginId: String = "",
    trackId: String = "",
    fxIndex: Int = -1,
    onValueChange: (Float) -> Unit
) {
    var showMenu by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        val automateAction = {
            val engine = ArrangementEngine.instance
            if (engine != null && trackId.isNotEmpty()) {
                val targetTrack = engine.project.value.tracks.find { it.id == trackId }
                if (targetTrack?.showAutomation == false) {
                    engine.toggleTrackAutomation(trackId)
                }
                val pb = engine.playheadPosition.value
                val target = com.example.arrangement.AutomationTarget(
                    trackId = trackId,
                    targetType = com.example.arrangement.TargetType.FX_PARAM,
                    pluginId = pluginId,
                    paramIndex = paramDesc.index,
                    fxIndex = fxIndex
                )
                val newClip = com.example.arrangement.AutomationClip(
                    target = target,
                    startBeat = pb,
                    endBeat = pb + 4.0,
                    points = listOf(
                        com.example.arrangement.AutomationPoint(0.0, value),
                        com.example.arrangement.AutomationPoint(2.0, value)
                    )
                )
                engine.automationEngine.addClip(newClip)
            }
        }
        
        when (paramDesc.controlType) {
            ParamControlType.KNOB -> {
                DawKnob(
                    value = value,
                    onValueChange = onValueChange,
                    valueRange = paramDesc.range,
                    label = paramDesc.name,
                    valueDisplay = paramDesc.valueLabelDisplay(value),
                    knobSize = KnobSize.Medium,
                    onAutomationRequest = automateAction
                )
            }
            ParamControlType.SLIDER_HORIZONTAL -> {
                DawSlider(
                    value = value,
                    onValueChange = onValueChange,
                    valueRange = paramDesc.range,
                    label = paramDesc.name,
                    valueDisplay = paramDesc.valueLabelDisplay(value),
                    sliderSize = SliderSize.Medium
                )
            }
            ParamControlType.TOGGLE -> {
                Switch(
                    checked = value > 0.5f,
                    onCheckedChange = { onValueChange(if (it) 1f else 0f) },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = LoopixTheme.colors.brand,
                        checkedTrackColor = LoopixTheme.colors.brand.copy(alpha = 0.5f)
                    )
                )
                Spacer(Modifier.height(4.dp))
                Text(paramDesc.name.uppercase(), color = LoopixTheme.colors.textSecondary, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                Text(paramDesc.valueLabelDisplay(value), color = LoopixTheme.colors.textPrimary, fontSize = 9.sp, fontWeight = FontWeight.Medium)
            }
            else -> {
                DawSlider(
                    value = value,
                    onValueChange = onValueChange,
                    valueRange = paramDesc.range,
                    label = paramDesc.name,
                    valueDisplay = paramDesc.valueLabelDisplay(value),
                    sliderSize = SliderSize.Medium
                )
            }
        }
    }
}

@Composable
fun KnobControl(
    value: Float,
    onValueChange: (Float) -> Unit,
    range: ClosedFloatingPointRange<Float>,
    modifier: Modifier = Modifier
) {
    val normalizedValue = (value - range.start) / (range.endInclusive - range.start)
    
    Box(
        modifier = modifier
            .size(48.dp)
            .clip(CircleShape)
            .background(LoopixTheme.colors.surfaceHeader)
            .border(1.dp, LoopixTheme.colors.border, CircleShape)
            .dawKnobInteraction(
                value = value,
                range = range,
                onValueChange = onValueChange
            ),
        contentAlignment = Alignment.Center
    ) {
        val angle = 225f + (normalizedValue * 270f)
        androidx.compose.foundation.Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2, size.height / 2)
            val radius = size.width / 2 * 0.8f
            val rad = Math.toRadians(angle.toDouble())
            val lineLength = radius * 0.8f
            val endX = center.x + (lineLength * Math.cos(rad)).toFloat()
            val endY = center.y + (lineLength * Math.sin(rad)).toFloat()
            
            drawCircle(
                color = LoopixTheme.colors.accentCyan.copy(alpha = 0.2f),
                radius = radius
            )
            drawLine(
                color = LoopixTheme.colors.accentCyan,
                start = center,
                end = Offset(endX, endY),
                strokeWidth = 4f
            )
        }
    }
}
