package com.example.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.LoopixTheme

interface DragUndoController {
    fun onDragStart()
    fun onDragEnd()
}
val LocalDragUndoController = staticCompositionLocalOf<DragUndoController?> { null }

enum class KnobSize(val size: Dp) {
    Small(36.dp),
    Medium(48.dp),
    Large(64.dp)
}

enum class SliderSize(val width: Dp, val height: Dp) {
    Small(80.dp, 24.dp),
    Medium(120.dp, 32.dp),
    Large(160.dp, 40.dp),
    VerticalSmall(24.dp, 80.dp),
    VerticalMedium(32.dp, 120.dp),
    VerticalLarge(40.dp, 160.dp)
}

fun Modifier.dawKnobInteraction(
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
    onDragStateChange: ((Boolean) -> Unit)? = null
): Modifier = composed {
    val currentOnValueChange by rememberUpdatedState(onValueChange)
    val currentValue by rememberUpdatedState(value)
    
    // Like Mixer Pan Knob reference implementation, but utilizing standard drag direction
    // and maintaining absolute position locked to the finger to prevent slipping.
    this.pointerInput(Unit) {
        var dragStartValue = 0f
        var accumulatedDrag = 0f
        
        detectDragGestures(
            onDragStart = { 
                dragStartValue = currentValue 
                accumulatedDrag = 0f
                onDragStateChange?.invoke(true)
            },
            onDragEnd = { onDragStateChange?.invoke(false) },
            onDragCancel = { onDragStateChange?.invoke(false) },
            onDrag = { change, dragAmount ->
                change.consume()
                // Use consistent acceleration: drag Y is standard for knobs, negative drag is UP
                // We add X to allow diagonal/right drag intuitively just like Pan
                val dragDelta = dragAmount.x - dragAmount.y
                accumulatedDrag += dragDelta
                
                // Sensitivity calculation matching Pan Knob reference: ~200px for full sweep
                val rangeSpan = range.endInclusive - range.start
                val normalizedDelta = accumulatedDrag / 200f
                
                val newVal = (dragStartValue + (normalizedDelta * rangeSpan)).coerceIn(range.start, range.endInclusive)
                currentOnValueChange(newVal)
            }
        )
    }
}

@Composable
fun DawKnob(
    value: Float,
    onValueChange: (Float) -> Unit,
    valueRange: ClosedFloatingPointRange<Float>,
    label: String,
    valueDisplay: String,
    modifier: Modifier = Modifier,
    knobSize: KnobSize = KnobSize.Medium,
    accentColor: Color = LoopixTheme.colors.accentCyan,
    defaultValue: Float = valueRange.start,
    isBipolar: Boolean = false,
    modulationValue: Float = 0f,
    realtimeModOffset: Float = 0f,
    modulationColor: Color = Color(0xFF528D2B),
    onHUDUpdate: ((String) -> Unit)? = null,
    onAutomationRequest: (() -> Unit)? = null,
    onModulationRequest: (() -> Unit)? = null
) {
    val currentOnValueChange by rememberUpdatedState(onValueChange)
    
    var showEditDialog by remember { mutableStateOf(false) }
    var editValueStr by remember { mutableStateOf("") }
    val showMenu = remember { mutableStateOf(false) }
    val undoController = LocalDragUndoController.current
    var isDragging by remember { mutableStateOf(false) }
    var internalValue by remember(value) { mutableStateOf(value) }
    
    var visualPhase by remember { mutableStateOf(0f) }
    if (modulationValue != 0f) {
        LaunchedEffect(Unit) {
            while (true) {
                withFrameMillis { frameTime ->
                    visualPhase = (frameTime % 1500) / 1500f
                }
            }
        }
    }

    if (showEditDialog) {
        AlertDialog(
            onDismissRequest = { showEditDialog = false },
            title = { Text("Edit ${label.uppercase()}", color = LoopixTheme.colors.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold) },
            text = {
                Column {
                    Text("Enter value (${valueRange.start} - ${valueRange.endInclusive})", color = LoopixTheme.colors.textSecondary, fontSize = 11.sp)
                    Spacer(modifier = Modifier.height(4.dp))
                    OutlinedTextField(
                        value = editValueStr,
                        onValueChange = { editValueStr = it },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        editValueStr.toFloatOrNull()?.let { 
                            currentOnValueChange(it.coerceIn(valueRange.start, valueRange.endInclusive))
                        }
                        showEditDialog = false
                    }
                ) { Text("OK", color = accentColor) }
            },
            dismissButton = {
                TextButton(onClick = { showEditDialog = false }) { Text("Cancel", color = LoopixTheme.colors.textSecondary) }
            }
        )
    }

    Column(
        modifier = modifier.widthIn(min = knobSize.size),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label.uppercase(),
                color = LoopixTheme.colors.textSecondary,
                fontSize = if (knobSize == KnobSize.Large) 10.sp else 9.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                letterSpacing = 0.5.sp,
                modifier = Modifier.pointerInput(Unit) {
                    detectTapGestures(onLongPress = { showMenu.value = true })
                }
            )
            DropdownMenu(
                expanded = showMenu.value,
                onDismissRequest = { showMenu.value = false }
            ) {
                DropdownMenuItem(
                    text = { Text("Edit Value") },
                    onClick = {
                        showMenu.value = false
                        editValueStr = String.format(java.util.Locale.US, "%.2f", value)
                        showEditDialog = true
                    }
                )
                if (onAutomationRequest != null) {
                    DropdownMenuItem(
                        text = { Text("Automate $label") },
                        onClick = {
                            showMenu.value = false
                            onAutomationRequest()
                        }
                    )
                }
                if (onModulationRequest != null) {
                    DropdownMenuItem(
                        text = { Text("Modulate $label") },
                        onClick = {
                            showMenu.value = false
                            onModulationRequest()
                        }
                    )
                }
            }
        }

        Box(
            modifier = Modifier
                .padding(vertical = 4.dp)
                .size(knobSize.size)
                .dawKnobInteraction(
                    value = internalValue,
                    range = valueRange,
                    onValueChange = {
                        internalValue = it
                        currentOnValueChange(it)
                        onHUDUpdate?.invoke("$label: $valueDisplay")
                    },
                    onDragStateChange = { dragging ->
                        isDragging = dragging
                        if (dragging) undoController?.onDragStart() else undoController?.onDragEnd()
                    }
                )
                .pointerInput(defaultValue) {
                    detectTapGestures(
                        onDoubleTap = { 
                            internalValue = defaultValue
                            currentOnValueChange(defaultValue) 
                        },
                        onLongPress = {
                            editValueStr = String.format(java.util.Locale.US, "%.2f", internalValue)
                            showEditDialog = true
                        }
                    )
                },
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize().padding(if(knobSize == KnobSize.Small) 2.dp else 4.dp)) {
                val r = this.size.width / 2f
                val strokeW = if (knobSize == KnobSize.Large) 3.dp.toPx() else 2.5.dp.toPx()
                val centerOffset = Offset(r, r)

                // Track
                drawArc(
                    color = LoopixTheme.colors.surfaceHeader,
                    startAngle = 135f,
                    sweepAngle = 270f,
                    useCenter = false,
                    style = Stroke(width = strokeW, cap = StrokeCap.Round)
                )

                val span = valueRange.endInclusive - valueRange.start
                val baseNormVal = if (span == 0f || internalValue.isNaN()) 0f else ((internalValue - valueRange.start) / span).coerceIn(0f, 1f)
                
                val activeModOffset = if (realtimeModOffset != 0f) {
                    realtimeModOffset * 0.25f
                } else if (modulationValue != 0f) {
                    kotlin.math.sin(visualPhase * 2f * Math.PI).toFloat() * modulationValue * 0.25f
                } else {
                    0f
                }
                
                val normVal = (baseNormVal + activeModOffset).coerceIn(0f, 1f)
                
                // Active Track
                if (isBipolar) {
                    val centerAngle = 270f
                    val sweepAngle = (135f + normVal * 270f) - centerAngle
                    drawArc(
                        color = accentColor,
                        startAngle = centerAngle,
                        sweepAngle = sweepAngle,
                        useCenter = false,
                        style = Stroke(width = strokeW, cap = StrokeCap.Round)
                    )
                } else {
                    drawArc(
                        color = accentColor,
                        startAngle = 135f,
                        sweepAngle = normVal * 270f,
                        useCenter = false,
                        style = Stroke(width = strokeW, cap = StrokeCap.Round)
                    )
                }

                // Inner Body
                val innerR = r - strokeW - 2.dp.toPx()
                drawCircle(color = LoopixTheme.colors.panelBackground, radius = innerR)
                drawCircle(color = LoopixTheme.colors.border, radius = innerR, style = Stroke(width = 1.dp.toPx()))

                // Needle
                val angleRad = Math.toRadians((135f + normVal * 270f).toDouble()).toFloat()
                drawLine(
                    color = accentColor.copy(alpha = 0.8f),
                    start = centerOffset,
                    end = Offset(
                        centerOffset.x + kotlin.math.cos(angleRad) * (innerR - 2.dp.toPx()),
                        centerOffset.y + kotlin.math.sin(angleRad) * (innerR - 2.dp.toPx())
                    ),
                    strokeWidth = 2.dp.toPx(),
                    cap = StrokeCap.Round
                )

                // Modulation Dot (if modulation range is applied)
                if (modulationValue != 0f || realtimeModOffset != 0f) {
                    val modAngleRad = Math.toRadians((135f + normVal * 270f).toDouble()).toFloat()
                    val modDotPos = Offset(
                        centerOffset.x + kotlin.math.cos(modAngleRad) * (r + 4.dp.toPx()),
                        centerOffset.y + kotlin.math.sin(modAngleRad) * (r + 4.dp.toPx())
                    )
                    drawCircle(color = modulationColor, radius = 2.dp.toPx(), center = modDotPos)
                }
            }
        }

        Text(
            text = valueDisplay,
            color = accentColor,
            fontSize = if (knobSize == KnobSize.Large) 11.sp else 9.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1
        )
    }
}

@Composable
fun DawSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    valueRange: ClosedFloatingPointRange<Float>,
    label: String,
    valueDisplay: String,
    modifier: Modifier = Modifier,
    sliderSize: SliderSize = SliderSize.VerticalMedium,
    accentColor: Color = LoopixTheme.colors.accentCyan,
    defaultValue: Float = valueRange.start,
    isBipolar: Boolean = false
) {
    val undoController = LocalDragUndoController.current
    val isVertical = sliderSize.name.startsWith("Vertical")
    val trackSize = sliderSize

    Column(
        modifier = modifier.widthIn(min = if (isVertical) trackSize.width else trackSize.width),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (isVertical) {
            Text(label.uppercase(), color = LoopixTheme.colors.textSecondary, fontSize = 9.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(4.dp))
        } else {
            Row(modifier = Modifier.width(trackSize.width).padding(bottom=4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(label.uppercase(), color = LoopixTheme.colors.textSecondary, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                Text(valueDisplay, color = accentColor, fontSize = 9.sp, fontWeight = FontWeight.Medium)
            }
        }

        Box(
            modifier = Modifier
                .size(trackSize.width, trackSize.height)
                .clip(RoundedCornerShape(4.dp))
                .background(LoopixTheme.colors.surfaceHeader)
                .border(1.dp, LoopixTheme.colors.border, RoundedCornerShape(4.dp))
                .pointerInput(valueRange) {
                    var lastOffset = 0f
                    detectDragGestures(
                        onDragStart = { undoController?.onDragStart() },
                        onDragEnd = { undoController?.onDragEnd() },
                        onDragCancel = { undoController?.onDragEnd() },
                        onDrag = { change, dragAmount ->
                            change.consume()
                            val rangeSpan = valueRange.endInclusive - valueRange.start
                            // Standardize precise drag
                            if (isVertical) {
                                val delta = -dragAmount.y / trackSize.height.toPx() * rangeSpan
                                onValueChange((value + delta).coerceIn(valueRange.start, valueRange.endInclusive))
                            } else {
                                val delta = dragAmount.x / trackSize.width.toPx() * rangeSpan
                                onValueChange((value + delta).coerceIn(valueRange.start, valueRange.endInclusive))
                            }
                        }
                    )
                }
                .pointerInput(defaultValue) {
                    detectTapGestures(onDoubleTap = { onValueChange(defaultValue) })
                }
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val span = valueRange.endInclusive - valueRange.start
                val normVal = if (span == 0f || value.isNaN()) 0f else ((value - valueRange.start) / span).coerceIn(0f, 1f)
                val fillOffset = if (isVertical) sliderSize.height.toPx() * (1f - normVal) else sliderSize.width.toPx() * normVal

                if (isBipolar) {
                    val centerPx = (if(isVertical) sliderSize.height.toPx() else sliderSize.width.toPx()) / 2f
                    if (isVertical) {
                        drawRect(
                            color = accentColor.copy(alpha=0.6f),
                            topLeft = Offset(0f, kotlin.math.min(centerPx, fillOffset)),
                            size = Size(sliderSize.width.toPx().coerceAtLeast(0f), kotlin.math.abs(centerPx - fillOffset).coerceAtLeast(0f))
                        )
                    } else {
                        drawRect(
                            color = accentColor.copy(alpha=0.6f),
                            topLeft = Offset(kotlin.math.min(centerPx, fillOffset), 0f),
                            size = Size(kotlin.math.abs(fillOffset - centerPx).coerceAtLeast(0f), sliderSize.height.toPx().coerceAtLeast(0f))
                        )
                    }
                } else {
                    if (isVertical) {
                        drawRect(
                            color = accentColor.copy(alpha=0.6f),
                            topLeft = Offset(0f, fillOffset),
                            size = Size(sliderSize.width.toPx().coerceAtLeast(0f), (sliderSize.height.toPx() - fillOffset).coerceAtLeast(0f))
                        )
                    } else {
                        drawRect(
                            color = accentColor.copy(alpha=0.6f),
                            topLeft = Offset(0f, 0f),
                            size = Size(fillOffset.coerceAtLeast(0f), sliderSize.height.toPx().coerceAtLeast(0f))
                        )
                    }
                }

                // Handle Indicator
                if (isVertical) {
                    drawLine(
                        color = Color.White,
                        start = Offset(0f, fillOffset),
                        end = Offset(sliderSize.width.toPx(), fillOffset),
                        strokeWidth = 2.dp.toPx()
                    )
                } else {
                    drawLine(
                        color = Color.White,
                        start = Offset(fillOffset, 0f),
                        end = Offset(fillOffset, sliderSize.height.toPx()),
                        strokeWidth = 2.dp.toPx()
                    )
                }
            }
        }

        if (isVertical) {
            Spacer(Modifier.height(4.dp))
            Text(valueDisplay, color = accentColor, fontSize = 9.sp, fontWeight = FontWeight.Medium)
        }
    }
}
