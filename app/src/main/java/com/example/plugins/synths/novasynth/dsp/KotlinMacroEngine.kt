package com.example.plugins.synths.novasynth.dsp

enum class MacroCurveType {
    Linear,
    Exponential,
    Logarithmic,
    SCurve
}

data class MacroRoute(
    val macroIndex: Int,
    val destinationName: String,
    val minVal: Float,
    val maxVal: Float,
    val curve: MacroCurveType,
    var active: Boolean = true
)

class KotlinMacroEngine {
    val macros = FloatArray(8) { 0f }
    val routes = mutableListOf<MacroRoute>()

    fun setMacro(index: Int, value: Float) {
        if (index in 0..7) macros[index] = value
    }

    fun addRoute(route: MacroRoute) {
        routes.add(route)
    }

    fun clearRoutes() {
        routes.clear()
    }

    fun evaluateOffset(destName: String): Float {
        var offset = 0f
        var minValFound = 0f
        var hasRoute = false
        
        for (r in routes) {
            if (r.active && r.destinationName == destName) {
                val mv = macros[r.macroIndex]
                val mapped = when(r.curve) {
                    MacroCurveType.Linear -> mv
                    MacroCurveType.Exponential -> mv * mv
                    MacroCurveType.Logarithmic -> Math.sqrt(mv.toDouble()).toFloat()
                    MacroCurveType.SCurve -> if (mv < 0.5f) 2f * mv * mv else 1f - Math.pow((-2f * mv + 2f).toDouble(), 2.0).toFloat() / 2f
                }
                
                val mappedVal = r.minVal + mapped * (r.maxVal - r.minVal)
                offset += (mappedVal - r.minVal)
                if (!hasRoute) {
                    minValFound = r.minVal
                    hasRoute = true
                }
            }
        }
        // Instead of overriding the base value, just return the offset?
        // Wait, C++ MacroEngine overrides baseValue. C++ evaluate() returns: minValFound + offset.
        // So the offset from baseValue is: (minValFound + offset) - baseValue.
        return if (hasRoute) offset else 0f 
    }
}
