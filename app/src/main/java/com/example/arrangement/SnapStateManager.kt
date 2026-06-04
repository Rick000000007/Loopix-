package com.example.arrangement

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.round

enum class SnapMode(val label: String) {
    OFF("Off"),
    BAR("Bar"),
    BEAT("Beat"),
    HALF("1/2"),
    QUARTER("1/4"),
    EIGHTH("1/8"),
    SIXTEENTH("1/16"),
    THIRTY_SECOND("1/32"),
    SIXTY_FOURTH("1/64"),
    TRIPLET("Triplet")
}

enum class GridDivision(val label: String) {
    BAR("1 Bar"),
    HALF("1/2"),
    QUARTER("1/4"),
    EIGHTH("1/8"),
    SIXTEENTH("1/16"),
    THIRTY_SECOND("1/32"),
    SIXTY_FOURTH("1/64"),
    TRIPLET("Triplet"),
    DOTTED("Dotted")
}

class SnapStateManager(private val projectFlow: StateFlow<DawProject>? = null) {
    private val _snapEnabled = MutableStateFlow(true)
    val snapEnabled: StateFlow<Boolean> = _snapEnabled.asStateFlow()

    private val _snapMode = MutableStateFlow(SnapMode.BEAT)
    val snapMode: StateFlow<SnapMode> = _snapMode.asStateFlow()

    private val _gridDivision = MutableStateFlow(GridDivision.SIXTEENTH)
    val gridDivision: StateFlow<GridDivision> = _gridDivision.asStateFlow()

    fun setGridDivision(division: GridDivision) {
        _gridDivision.value = division
    }

    fun getGridIntervalBeats(): Double {
        val timeSig = projectFlow?.value?.timeSignature ?: TimeSignature(4, 4)
        val barBeats = timeSig.numerator * (4.0 / timeSig.denominator)

        return when (_gridDivision.value) {
            GridDivision.BAR -> barBeats
            GridDivision.HALF -> 2.0
            GridDivision.QUARTER -> 1.0
            GridDivision.EIGHTH -> 0.5
            GridDivision.SIXTEENTH -> 0.25
            GridDivision.THIRTY_SECOND -> 0.125
            GridDivision.SIXTY_FOURTH -> 0.0625
            GridDivision.TRIPLET -> 1.0 / 3.0
            GridDivision.DOTTED -> 1.5 // Dotted quarter note, generic
        }
    }

    fun toggleSnap() {
        if (_snapMode.value == SnapMode.OFF) {
            _snapMode.value = SnapMode.BEAT
        } else {
            _snapMode.value = SnapMode.OFF
        }
    }

    fun setSnapEnabled(enabled: Boolean) {
        if (enabled && _snapMode.value == SnapMode.OFF) {
            _snapMode.value = SnapMode.BEAT
        } else if (!enabled) {
            _snapMode.value = SnapMode.OFF
        }
    }

    fun setSnapMode(mode: SnapMode) {
        _snapMode.value = mode
    }

    fun getActiveSnapInterval(): Double {
        val mode = _snapMode.value
        if (mode == SnapMode.OFF) return 0.0
        
        val timeSig = projectFlow?.value?.timeSignature ?: TimeSignature(4, 4)
        val barBeats = timeSig.numerator * (4.0 / timeSig.denominator)

        return when (mode) {
            SnapMode.OFF -> 0.0
            SnapMode.BAR -> barBeats
            SnapMode.BEAT -> 1.0
            SnapMode.HALF -> 2.0
            SnapMode.QUARTER -> 1.0
            SnapMode.EIGHTH -> 0.5
            SnapMode.SIXTEENTH -> 0.25
            SnapMode.THIRTY_SECOND -> 0.125
            SnapMode.SIXTY_FOURTH -> 0.0625
            SnapMode.TRIPLET -> 1.0 / 3.0 // 1/8th triplet
        }
    }

    fun snap(beat: Double, zoomX: Float = 0f): Double {
        val interval = getActiveSnapInterval()
        if (interval <= 0.0) return beat
        return (round(beat / interval) * interval).coerceAtLeast(0.0)
    }
}
