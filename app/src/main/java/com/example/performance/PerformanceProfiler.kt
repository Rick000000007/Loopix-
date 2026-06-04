package com.example.performance

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import com.example.audio.NativeAudioEngine

object PerformanceProfiler {
    private val _dspLoad = MutableStateFlow(0f)
    val dspLoad: StateFlow<Float> = _dspLoad.asStateFlow()

    private val _frameTimingCost = MutableStateFlow(0f)
    val frameTimingCost: StateFlow<Float> = _frameTimingCost.asStateFlow()

    private val _pluginCpuUsage = MutableStateFlow(0f)
    val pluginCpuUsage: StateFlow<Float> = _pluginCpuUsage.asStateFlow()
    
    private val _memoryUsage = MutableStateFlow(0f)
    val memoryUsage: StateFlow<Float> = _memoryUsage.asStateFlow()

    fun updateMetrics() {
        val currentCpu = NativeAudioEngine.getCpuLoad()
        _dspLoad.value = currentCpu
        // Simulated other metrics built around CPU load and general app state
        _pluginCpuUsage.value = currentCpu * 0.8f 
        val runtime = Runtime.getRuntime()
        val usedMemInMB = (runtime.totalMemory() - runtime.freeMemory()) / 1048576f
        _memoryUsage.value = usedMemInMB
    }
}
