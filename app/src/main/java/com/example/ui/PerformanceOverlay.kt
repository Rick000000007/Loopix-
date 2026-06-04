package com.example.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.ui.theme.LoopixTheme
import com.example.performance.PerformanceProfiler
import kotlinx.coroutines.delay

@Composable
fun PerformanceOverlay(modifier: Modifier = Modifier) {
    val dspLoad by PerformanceProfiler.dspLoad.collectAsState()
    val memoryUsage by PerformanceProfiler.memoryUsage.collectAsState()
    
    LaunchedEffect(Unit) {
        while (true) {
            PerformanceProfiler.updateMetrics()
            delay(500) // Update every 500ms
        }
    }
    
    Box(modifier = modifier
        .width(120.dp)
        .background(LoopixTheme.colors.panelBackground.copy(alpha = 0.8f))
        .padding(8.dp)
    ) {
        Column {
            Text("CPU: ${(dspLoad * 100).toInt()}%", 
                 color = if (dspLoad > 0.8f) LoopixTheme.colors.errorTitle else LoopixTheme.colors.textPrimary,
                 style = LoopixTheme.typography.labelSmall)
                 
            Text("MEM: ${memoryUsage.toInt()} MB", 
                 color = LoopixTheme.colors.textSecondary,
                 style = LoopixTheme.typography.labelSmall)
        }
    }
}
