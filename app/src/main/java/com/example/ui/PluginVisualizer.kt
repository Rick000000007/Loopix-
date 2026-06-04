package com.example.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.arrangement.PluginNode
import com.example.audio.NativeAudioEngine
import com.example.ui.theme.LoopixTheme
import kotlinx.coroutines.delay
import kotlin.math.log10
import kotlin.math.max

@Composable
fun PluginVisualizerHost(
    plugin: PluginNode,
    trackId: String,
    nativeTrackId: Int, // mixerChannelBinding
    fxIndex: Int,
    onParameterChange: (Int, Float) -> Unit
) {
    if (fxIndex == -1) return

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(140.dp)
            .padding(bottom = 12.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(LoopixTheme.colors.surfaceHeader)
    ) {
        when (plugin.name) {
            "Compressor", "Bus Compressor", "Glue Compressor", "Upward Compressor", "De-Esser" -> CompressorVisualizer(plugin, fxIndex, nativeTrackId, onParameterChange)
            "Gate", "Noise Gate Pro" -> GateVisualizer(plugin, fxIndex, nativeTrackId)
            "EQ", "Parametric EQ", "Dynamic EQ" -> ParametricEqVisualizer(plugin, fxIndex, nativeTrackId, onParameterChange)
            "Delay" -> DelayVisualizer(plugin, fxIndex, nativeTrackId)
            "Reverb" -> ReverbVisualizer(plugin, fxIndex, nativeTrackId)
            "Limiter", "Maximizer", "Loudness Processor" -> LimiterVisualizer(plugin, fxIndex, nativeTrackId, onParameterChange)
            "True Clipper", "Clipper" -> ClipperVisualizer(plugin, fxIndex, nativeTrackId, onParameterChange)
            "Stereo Imager", "Mid/Side Processor" -> StereoImagerVisualizer(plugin, fxIndex, nativeTrackId)
            "Tonal Balance Analyzer" -> TonalBalanceVisualizer(plugin, fxIndex, nativeTrackId)
            else -> GenericActivityVisualizer(plugin, fxIndex, nativeTrackId)
        }
    }
}

// ----------------------------------------------------
// COMPRESSOR / LIMITER
// ----------------------------------------------------

@Composable
fun CompressorVisualizer(
    plugin: PluginNode,
    fxIndex: Int,
    nativeTrackId: Int,
    onParameterChange: (Int, Float) -> Unit
) {
    var gainReduction by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(fxIndex, nativeTrackId) {
        while (true) {
            val gr = NativeAudioEngine.getFxParameter(
                nativeTrackId,
                fxIndex,
                6 // Compressor GR index
            )
            gainReduction = gr
            delay(32) // ~30fps
        }
    }

    val threshold = plugin.pluginState["0"] ?: -20f
    val ratio = plugin.pluginState["1"] ?: 4f

    Row(modifier = Modifier.fillMaxSize().padding(8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        // Curve
        Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                
                // Grid
                drawGrid(this, w, h)

                // Compression curve
                val threshNorm = (threshold + 60f) / 60f // -60 to 0
                val threshX = threshNorm * w
                val threshY = h - (threshNorm * h)

                // after threshold, slope depends on ratio
                val remainingDb = 0f - threshold
                val outDb = remainingDb / ratio // e.g. 20dB left / 4:1 = 5dB
                val endY = threshY - (outDb / 60f * h)
                
                val path = Path().apply {
                    moveTo(0f, h)
                    lineTo(threshX, threshY)
                    lineTo(w, endY)
                }

                drawPath(
                    path = path,
                    color = LoopixTheme.colors.accentCyan,
                    style = Stroke(width = 3.dp.toPx(), join = StrokeJoin.Round)
                )

                // GR indicator dot
                val grYOffset = gainReduction * h
                drawCircle(
                    color = Color.Red,
                    radius = 4.dp.toPx(),
                    center = Offset(w, endY + grYOffset)
                )
            }
        }

        // GR Meter
        GainReductionMeter(gainReduction)
    }
}

@Composable
fun LimiterVisualizer(
    plugin: PluginNode,
    fxIndex: Int,
    nativeTrackId: Int,
    onParameterChange: (Int, Float) -> Unit
) {
    var gainReduction by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(fxIndex, nativeTrackId) {
        while (true) {
            val gr = NativeAudioEngine.getFxParameter(nativeTrackId, fxIndex, 3) // Assuming 3 is GR for limiter if not exposed, we use 0
            gainReduction = gr
            delay(32)
        }
    }

    val threshold = plugin.pluginState["0"] ?: -0.1f

    Row(modifier = Modifier.fillMaxSize().padding(8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                
                // Grid
                drawGrid(this, w, h)

                // Ceiling Line
                val threshNorm = (threshold + 30f) / 30f // -30 to 0
                val threshY = h - (threshNorm * h)

                drawLine(
                    color = LoopixTheme.colors.errorTitle,
                    start = Offset(0f, threshY),
                    end = Offset(w, threshY),
                    strokeWidth = 2.dp.toPx(),
                    pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(10f, 10f))
                )
            }
        }
        GainReductionMeter(gainReduction)
    }
}


@Composable
fun GateVisualizer(
    plugin: PluginNode,
    fxIndex: Int,
    nativeTrackId: Int
) {
    var gateState by remember { mutableFloatStateOf(0f) } // 0 = closed, 1 = open

    LaunchedEffect(fxIndex, nativeTrackId) {
        while (true) {
            val gr = NativeAudioEngine.getFxParameter(nativeTrackId, fxIndex, 5) // Gate output
            gateState = 1f - gr
            delay(32)
        }
    }
    
    val threshold = plugin.pluginState["0"] ?: -40f

    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Text("GATE STATUS", color = LoopixTheme.colors.textSecondary, fontSize = 10.sp)
        Spacer(Modifier.weight(1f))
        val color = if (gateState > 0.5f) LoopixTheme.colors.accentLime else LoopixTheme.colors.border
        Box(modifier = Modifier
            .fillMaxWidth()
            .height(24.dp)
            .background(color, RoundedCornerShape(4.dp))
        )
        Spacer(Modifier.height(8.dp))
        Text(if (gateState > 0.5f) "OPEN" else "CLOSED", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
        Spacer(Modifier.weight(1f))
    }
}

// ----------------------------------------------------
// EQUALIZER
// ----------------------------------------------------

@Composable
fun ParametricEqVisualizer(
    plugin: PluginNode,
    fxIndex: Int,
    nativeTrackId: Int,
    onParameterChange: (Int, Float) -> Unit
) {
    var spectrumIn by remember { mutableStateOf(FloatArray(0)) }
    var spectrumOut by remember { mutableStateOf(FloatArray(0)) }

    LaunchedEffect(fxIndex, nativeTrackId) {
        if (fxIndex != -1) {
            while (true) {
                spectrumIn = NativeAudioEngine.getPluginAnalysis(nativeTrackId, fxIndex, false)
                spectrumOut = NativeAudioEngine.getPluginAnalysis(nativeTrackId, fxIndex, true)
                delay(32)
            }
        }
    }

    val bands = (0..7).map { b ->
        val offset = b * 6
        val enabled = (plugin.pluginState[offset.toString()] ?: if(b==3||b==4) 1f else 0f) > 0.5f
        val type = plugin.pluginState[(offset + 1).toString()] ?: 3f
        val freq = plugin.pluginState[(offset + 2).toString()] ?: 1000f
        val gain = plugin.pluginState[(offset + 3).toString()] ?: 0f
        val q = plugin.pluginState[(offset + 4).toString()] ?: 1f
        val solo = (plugin.pluginState[(offset + 5).toString()] ?: 0f) > 0.5f
        Triple(enabled, freq, gain)
    }

    Canvas(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                detectDragGestures { change, dragAmount ->
                    // Faked interactivity for demo
                }
            }
    ) {
        val w = size.width
        val h = size.height

        val minFreq = 20f
        val maxFreq = 20000f
        val minGain = -24f
        val maxGain = 24f

        fun freqToX(freq: Float): Float {
            val logMin = log10(minFreq)
            val logMax = log10(maxFreq)
            val logFreq = log10(if (freq < minFreq) minFreq else freq)
            return ((logFreq - logMin) / (logMax - logMin)) * w
        }

        fun gainToY(gain: Float): Float {
            val norm = (gain - minGain) / (maxGain - minGain)
            return h - (norm * h) // Inverted Y
        }
        
        drawGrid(this, w, h)

        val barWidth = w / 512f
        if (spectrumIn.isNotEmpty() && spectrumOut.isNotEmpty()) {
            val drawS = minOf(spectrumIn.size, spectrumOut.size)
            for (i in 0 until drawS) {
                val dbIn = spectrumIn[i]
                val dbOut = spectrumOut[i]
                val normIn = ((dbIn + 100f) / 100f).coerceIn(0f, 1f)
                val normOut = ((dbOut + 100f) / 100f).coerceIn(0f, 1f)
                val x = i * (w / drawS.toFloat())
                
                // Input spectrum (faint)
                drawRect(
                    color = Color.DarkGray.copy(alpha = 0.5f),
                    topLeft = Offset(x, h - (normIn * h)),
                    size = androidx.compose.ui.geometry.Size(w / drawS.toFloat() * 0.8f, normIn * h)
                )

                // Output spectrum (brand color)
                drawRect(
                    color = LoopixTheme.colors.brand.copy(alpha = 0.7f),
                    topLeft = Offset(x, h - (normOut * h)),
                    size = androidx.compose.ui.geometry.Size(w / drawS.toFloat() * 0.8f, normOut * h)
                )
            }
        }

        val points = mutableListOf<Offset>()
        points.add(Offset(0f, gainToY(0f)))
        
        val activeBands = bands.filter { it.first }.sortedBy { it.second }
        activeBands.forEach { b ->
            points.add(Offset(freqToX(b.second), gainToY(b.third)))
        }
        points.add(Offset(w, gainToY(0f)))
        
        val path = Path().apply {
            moveTo(points.first().x, points.first().y)
            for (i in 1 until points.size) {
                val prev = points[i - 1]
                val curr = points[i]
                val mX = (prev.x + curr.x) / 2f
                val mY = (prev.y + curr.y) / 2f
                if (i == 1) {
                    quadraticBezierTo(prev.x, prev.y, mX, mY)
                } else {
                    quadraticBezierTo(prev.x, prev.y, curr.x, curr.y)
                }
            }
        }

        drawPath(
            path = path,
            color = LoopixTheme.colors.brand,
            style = Stroke(width = 3.dp.toPx(), join = StrokeJoin.Round)
        )

        val nodeColor = LoopixTheme.colors.textPrimary
        activeBands.forEach { b ->
            val x = freqToX(b.second)
            val y = gainToY(b.third)
            drawCircle(color = nodeColor, radius = 6.dp.toPx(), center = Offset(x, y))
            drawCircle(color = LoopixTheme.colors.background, radius = 4.dp.toPx(), center = Offset(x, y))
        }
    }
}

// ----------------------------------------------------
// GENERIC / MISC
// ----------------------------------------------------

@Composable
fun DelayVisualizer(plugin: PluginNode, fxIndex: Int, nativeTrackId: Int) {
    val time = plugin.pluginState["0"] ?: 0.3f
    val feedback = plugin.pluginState["1"] ?: 0.4f
    
    var spectrumIn by remember { mutableStateOf(FloatArray(0)) }
    var spectrumOut by remember { mutableStateOf(FloatArray(0)) }

    LaunchedEffect(fxIndex, nativeTrackId) {
        if (fxIndex != -1) {
            while (true) {
                spectrumIn = NativeAudioEngine.getPluginAnalysis(nativeTrackId, fxIndex, false)
                spectrumOut = NativeAudioEngine.getPluginAnalysis(nativeTrackId, fxIndex, true)
                delay(32)
            }
        }
    }

    Canvas(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        val w = size.width
        val h = size.height

        if (spectrumIn.isNotEmpty() && spectrumOut.isNotEmpty()) {
            val drawS = minOf(spectrumIn.size, spectrumOut.size)
            for (i in 0 until drawS) {
                val dbIn = spectrumIn[i]
                val dbOut = spectrumOut[i]
                val normIn = ((dbIn + 100f) / 100f).coerceIn(0f, 1f)
                val normOut = ((dbOut + 100f) / 100f).coerceIn(0f, 1f)
                val x = i * (w / drawS.toFloat())
                
                drawRect(
                    color = Color.DarkGray.copy(alpha = 0.5f),
                    topLeft = Offset(x, h - (normIn * h)),
                    size = androidx.compose.ui.geometry.Size(w / drawS.toFloat() * 0.8f, normIn * h)
                )

                drawRect(
                    color = LoopixTheme.colors.brand.copy(alpha = 0.7f),
                    topLeft = Offset(x, h - (normOut * h)),
                    size = androidx.compose.ui.geometry.Size(w / drawS.toFloat() * 0.8f, normOut * h)
                )
            }
        }

        val step = time * 40f
        var currentX = 0f
        var currentH = h
        
        while(currentX < w && currentH > 2f) {
            drawRoundRect(
                color = LoopixTheme.colors.accentCyan.copy(alpha = 0.8f * (currentH / h)),
                topLeft = Offset(currentX, h - currentH),
                size = Size(8.dp.toPx(), currentH),
                cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
            )
            currentX += step + 16.dp.toPx()
            currentH *= feedback
        }
    }
}

@Composable
fun ReverbVisualizer(plugin: PluginNode, fxIndex: Int, nativeTrackId: Int) {
    val roomSize = plugin.pluginState["0"] ?: 0.8f
    val damping = plugin.pluginState["1"] ?: 0.5f

    var spectrumIn by remember { mutableStateOf(FloatArray(0)) }
    var spectrumOut by remember { mutableStateOf(FloatArray(0)) }

    LaunchedEffect(fxIndex, nativeTrackId) {
        if (fxIndex != -1) {
            while (true) {
                spectrumIn = NativeAudioEngine.getPluginAnalysis(nativeTrackId, fxIndex, false)
                spectrumOut = NativeAudioEngine.getPluginAnalysis(nativeTrackId, fxIndex, true)
                delay(32)
            }
        }
    }

    Canvas(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        val w = size.width
        val h = size.height

        if (spectrumIn.isNotEmpty() && spectrumOut.isNotEmpty()) {
            val drawS = minOf(spectrumIn.size, spectrumOut.size)
            for (i in 0 until drawS) {
                val dbIn = spectrumIn[i]
                val dbOut = spectrumOut[i]
                val normIn = ((dbIn + 100f) / 100f).coerceIn(0f, 1f)
                val normOut = ((dbOut + 100f) / 100f).coerceIn(0f, 1f)
                val x = i * (w / drawS.toFloat())
                
                drawRect(
                    color = Color.DarkGray.copy(alpha = 0.5f),
                    topLeft = Offset(x, h - (normIn * h)),
                    size = androidx.compose.ui.geometry.Size(w / drawS.toFloat() * 0.8f, normIn * h)
                )

                drawRect(
                    color = LoopixTheme.colors.brand.copy(alpha = 0.7f),
                    topLeft = Offset(x, h - (normOut * h)),
                    size = androidx.compose.ui.geometry.Size(w / drawS.toFloat() * 0.8f, normOut * h)
                )
            }
        }

        val path = Path().apply {
            moveTo(0f, h)
            quadraticBezierTo(w * 0.2f, h * 0.1f, w * roomSize, h)
        }
        
        drawPath(
            path = path,
            color = LoopixTheme.colors.brand.copy(alpha = 0.5f)
        )
    }
}

@Composable
fun StereoImagerVisualizer(plugin: PluginNode, fxIndex: Int, nativeTrackId: Int) {
    val width = plugin.pluginState["0"] ?: 1.0f

    var spectrumIn by remember { mutableStateOf(FloatArray(0)) }
    var spectrumOut by remember { mutableStateOf(FloatArray(0)) }

    LaunchedEffect(fxIndex, nativeTrackId) {
        if (fxIndex != -1) {
            while (true) {
                spectrumIn = NativeAudioEngine.getPluginAnalysis(nativeTrackId, fxIndex, false)
                spectrumOut = NativeAudioEngine.getPluginAnalysis(nativeTrackId, fxIndex, true)
                delay(32)
            }
        }
    }

    Canvas(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        val w = size.width
        val h = size.height
        val cx = w / 2f
        val cy = h / 2f

        if (spectrumIn.isNotEmpty() && spectrumOut.isNotEmpty()) {
            val drawS = minOf(spectrumIn.size, spectrumOut.size)
            for (i in 0 until drawS) {
                val dbIn = spectrumIn[i]
                val dbOut = spectrumOut[i]
                val normIn = ((dbIn + 100f) / 100f).coerceIn(0f, 1f)
                val normOut = ((dbOut + 100f) / 100f).coerceIn(0f, 1f)
                val x = i * (w / drawS.toFloat())
                
                drawRect(
                    color = Color.DarkGray.copy(alpha = 0.5f),
                    topLeft = Offset(x, h - (normIn * h)),
                    size = androidx.compose.ui.geometry.Size(w / drawS.toFloat() * 0.8f, normIn * h)
                )

                drawRect(
                    color = LoopixTheme.colors.brand.copy(alpha = 0.7f),
                    topLeft = Offset(x, h - (normOut * h)),
                    size = androidx.compose.ui.geometry.Size(w / drawS.toFloat() * 0.8f, normOut * h)
                )
            }
        }

        drawLine(color = Color.DarkGray, start = Offset(cx, 0f), end = Offset(cx, h), strokeWidth = 1f)
        drawLine(color = Color.DarkGray, start = Offset(0f, cy), end = Offset(w, cy), strokeWidth = 1f)

        val spread = width * 100f
        drawOval(
            color = LoopixTheme.colors.accentCyan.copy(alpha = 0.3f),
            topLeft = Offset(cx - spread, cy - spread),
            size = Size(spread * 2f, spread * 2f)
        )
    }
}

@Composable
fun ClipperVisualizer(
    plugin: PluginNode,
    fxIndex: Int,
    nativeTrackId: Int,
    onParameterChange: (Int, Float) -> Unit
) {
    val ceiling = plugin.pluginState["1"] ?: 0f

    Canvas(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        val w = size.width
        val h = size.height
        
        drawGrid(this, w, h)
        
        val threshNorm = (ceiling + 12f) / 12f
        val threshY = h - (threshNorm * h)

        drawLine(
            color = LoopixTheme.colors.errorTitle,
            start = Offset(0f, threshY),
            end = Offset(w, threshY),
            strokeWidth = 2.dp.toPx()
        )
    }
}

@Composable
fun TonalBalanceVisualizer(
    plugin: PluginNode,
    fxIndex: Int,
    nativeTrackId: Int
) {
    var bands by remember { mutableStateOf(floatArrayOf(0f, 0f, 0f, 0f)) }

    LaunchedEffect(fxIndex, nativeTrackId) {
        while (true) {
            val lows = NativeAudioEngine.getFxParameter(nativeTrackId, fxIndex, 0)
            val lowMids = NativeAudioEngine.getFxParameter(nativeTrackId, fxIndex, 1)
            val highMids = NativeAudioEngine.getFxParameter(nativeTrackId, fxIndex, 2)
            val highs = NativeAudioEngine.getFxParameter(nativeTrackId, fxIndex, 3)
            bands = floatArrayOf(lows, lowMids, highMids, highs)
            delay(50)
        }
    }

    Box(modifier = Modifier.fillMaxSize().padding(8.dp)) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val bandWidth = w / 4f
            
            // Targets
            drawRect(color = Color.DarkGray.copy(alpha=0.5f), topLeft = Offset(0f, h*0.3f), size = Size(bandWidth, h*0.4f))
            drawRect(color = Color.DarkGray.copy(alpha=0.5f), topLeft = Offset(bandWidth, h*0.4f), size = Size(bandWidth, h*0.3f))
            drawRect(color = Color.DarkGray.copy(alpha=0.5f), topLeft = Offset(bandWidth*2, h*0.45f), size = Size(bandWidth, h*0.3f))
            drawRect(color = Color.DarkGray.copy(alpha=0.5f), topLeft = Offset(bandWidth*3, h*0.5f), size = Size(bandWidth, h*0.4f))
            
            bands.forEachIndexed { index, value ->
                val barHeight = ((value + 60f) / 60f).coerceIn(0f, 1f) * h
                drawRect(
                    color = LoopixTheme.colors.brand,
                    topLeft = Offset(index * bandWidth + bandWidth * 0.1f, h - barHeight),
                    size = Size(bandWidth * 0.8f, max(1f, barHeight))
                )
            }
        }
        Row(modifier = Modifier.fillMaxWidth().align(Alignment.BottomCenter), horizontalArrangement = Arrangement.SpaceAround) {
            Text("LOW", color = LoopixTheme.colors.textSecondary, fontSize = 10.sp)
            Text("L.MID", color = LoopixTheme.colors.textSecondary, fontSize = 10.sp)
            Text("H.MID", color = LoopixTheme.colors.textSecondary, fontSize = 10.sp)
            Text("HIGH", color = LoopixTheme.colors.textSecondary, fontSize = 10.sp)
        }
    }
}

@Composable
fun GenericActivityVisualizer(plugin: PluginNode, fxIndex: Int, nativeTrackId: Int) {
    var spectrumIn by remember { mutableStateOf(FloatArray(0)) }
    var spectrumOut by remember { mutableStateOf(FloatArray(0)) }

    LaunchedEffect(fxIndex, nativeTrackId) {
        if (fxIndex != -1) {
            while (true) {
                spectrumIn = NativeAudioEngine.getPluginAnalysis(nativeTrackId, fxIndex, false)
                spectrumOut = NativeAudioEngine.getPluginAnalysis(nativeTrackId, fxIndex, true)
                delay(32)
            }
        }
    }

    Canvas(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        val w = size.width
        val h = size.height
        drawGrid(this, w, h)
        
        if (spectrumIn.isNotEmpty() && spectrumOut.isNotEmpty()) {
            val drawS = minOf(spectrumIn.size, spectrumOut.size)
            for (i in 0 until drawS) {
                val dbIn = spectrumIn[i]
                val dbOut = spectrumOut[i]
                val normIn = ((dbIn + 100f) / 100f).coerceIn(0f, 1f)
                val normOut = ((dbOut + 100f) / 100f).coerceIn(0f, 1f)
                val x = i * (w / drawS.toFloat())
                
                drawRect(
                    color = Color.DarkGray.copy(alpha = 0.5f),
                    topLeft = Offset(x, h - (normIn * h)),
                    size = androidx.compose.ui.geometry.Size(w / drawS.toFloat() * 0.8f, normIn * h)
                )

                drawRect(
                    color = LoopixTheme.colors.brand.copy(alpha = 0.7f),
                    topLeft = Offset(x, h - (normOut * h)),
                    size = androidx.compose.ui.geometry.Size(w / drawS.toFloat() * 0.8f, normOut * h)
                )
            }
        }
    }
}

// ----------------------------------------------------
// COMPONENTS
// ----------------------------------------------------

@Composable
fun GainReductionMeter(gr: Float) {
    Column(modifier = Modifier.fillMaxHeight().width(24.dp)) {
        Text("GR", color = LoopixTheme.colors.textSecondary, fontSize = 8.sp, modifier = Modifier.align(Alignment.CenterHorizontally))
        Spacer(Modifier.height(4.dp))
        Box(modifier = Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(4.dp)).background(Color.Black)) {
            val h = gr.coerceIn(0f, 1f)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(h)
                    .background(LoopixTheme.colors.errorTitle)
                    .align(Alignment.TopCenter) // GR meter goes from top down
            )
        }
    }
}

fun drawGrid(scope: DrawScope, w: Float, h: Float) {
    val gridColor = Color.White.copy(alpha = 0.05f)
    for(i in 1..4) {
        val y = h * (i / 5f)
        scope.drawLine(color = gridColor, start = Offset(0f, y), end = Offset(w, y), strokeWidth = 1f)
    }
    for(i in 1..7) {
        val x = w * (i / 8f)
        scope.drawLine(color = gridColor, start = Offset(x, 0f), end = Offset(x, h), strokeWidth = 1f)
    }
}

private fun Float.coerceAtLeast(minimumValue: Float): Float {
    return if (this < minimumValue) minimumValue else this
}
