package com.example.plugins.synths.novasynth

import java.io.Serializable

data class PluginParameter(
    val name: String,
    val minVal: Float,
    val maxVal: Float,
    @Volatile var value: Float,
    val isInt: Boolean = false,
    @Volatile var modulationOffset: Float = 0.0f
) : java.io.Serializable {
    val defaultVal: Float = value

    fun getNormalized(): Float {
        return (value - minVal) / (maxVal - minVal)
    }

    fun setNormalized(norm: Float) {
        val calculated = minVal + norm * (maxVal - minVal)
        value = if (isInt) {
            calculated.toInt().toFloat()
        } else {
            calculated
        }
    }
}
