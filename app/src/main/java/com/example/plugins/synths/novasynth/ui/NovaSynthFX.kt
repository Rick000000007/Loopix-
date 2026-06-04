package com.example.plugins.synths.novasynth.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.plugins.synths.novasynth.NovaSynth
import com.example.ui.theme.LoopixTheme
import com.example.audio.NativeAudioEngine

@Composable
fun FxCardWrapper(
    title: String,
    isActive: Boolean,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val activeAccent = com.example.ui.theme.LocalTrackAccentColor.current
    Column(
        modifier = modifier
            .background(LoopixTheme.colors.panelBackground, RoundedCornerShape(8.dp))
            .border(1.dp, if (isActive) activeAccent.copy(alpha=0.5f) else LoopixTheme.colors.border, RoundedCornerShape(8.dp))
            .padding(10.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(title, color = if (isActive) activeAccent else LoopixTheme.colors.textMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("↑", color = activeAccent, fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.clickable { onMoveUp() })
                Text("↓", color = activeAccent, fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.clickable { onMoveDown() })
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
        content()
    }
}

// FX Types: 1=Dist, 2=Chorus, 3=Delay, 4=Reverb, 5=Phaser, 6=Flanger, 7=Widener, 8=EQ, 9=Comp, 10=Tape, 11=Bitcrush, 12=Ringmod, 13=FilterFX

@Composable
fun GenericFxKnobRow(
    params: List<Pair<String, String>>, // list of pair(paramKey, Label)
    synth: NovaSynth,
    trackId: Int,
    onHUDUpdate: (String) -> Unit
) {
    val activeAccent = com.example.ui.theme.LocalTrackAccentColor.current
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
        params.forEach { (key, label) ->
            val p = synth.parameters[key]
            if (p != null) {
                var value by remember(trackId, key) { mutableFloatStateOf(p.value) }
                RotaryKnob(
                    value = value,
                    onValueChange = { 
                        value = it
                        synth.setParameterValueNative(key, it)
                    },
                    valueRange = p.minVal..p.maxVal,
                    label = label,
                    valueDisplay = if (p.maxVal > 100f) "${value.toInt()}" else if (p.maxVal == 1f) "${(value * 100).toInt()}%" else String.format("%.1f", value),
                    accentColor = activeAccent,
                    defaultValue = p.value,
                    modifier = Modifier.size(48.dp),
                    onHUDUpdate = onHUDUpdate
                )
            }
        }
    }
}
