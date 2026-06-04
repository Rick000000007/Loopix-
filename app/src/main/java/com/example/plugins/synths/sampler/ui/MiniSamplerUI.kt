package com.example.plugins.synths.sampler.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.plugins.synths.sampler.SamplerStateMap

@Composable
fun MiniSamplerUI(
    trackId: Int,
    onDoubleTap: () -> Unit,
    modifier: Modifier = Modifier
) {
    val state = remember(trackId) { SamplerStateMap.getOrCreateSampler(trackId) }
    
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(Color(0xFF2D2D38))
            .clickable { onDoubleTap() }
            .padding(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("SAMPLER", color = Color(0xFFA0A0AB), fontSize = 10.sp, fontWeight = FontWeight.Bold)
            Icon(Icons.Filled.Add, contentDescription = "Expand", tint = Color(0xFFA0A0AB), modifier = Modifier.size(14.dp))
        }
        Spacer(modifier = Modifier.height(8.dp))
        
        Text(
            text = state.samplePath?.split("/")?.last() ?: "No Sample Loaded",
            color = Color.White,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold
        )
        
        Spacer(modifier = Modifier.height(8.dp))
        
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Button(
                onClick = { state.updateDrumChopMode(!state.isDrumChopMode) },
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (state.isDrumChopMode) Color(0xFF6C5CE7) else Color(0xFF404050)
                ),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                modifier = Modifier.height(24.dp)
            ) {
                Text("CHOP", fontSize = 10.sp)
            }
            
            Button(
                onClick = { state.updateTimestretch(!state.isTimestretch, state.stretchRatio) },
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (state.isTimestretch) Color(0xFF6C5CE7) else Color(0xFF404050)
                ),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                modifier = Modifier.height(24.dp)
            ) {
                Text("WARP", fontSize = 10.sp)
            }
            
            Button(
                onClick = { state.updateLoopMode(!state.loopMode) },
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (state.loopMode) Color(0xFF6C5CE7) else Color(0xFF404050)
                ),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                modifier = Modifier.height(24.dp)
            ) {
                Text("LOOP", fontSize = 10.sp)
            }
        }
    }
}
