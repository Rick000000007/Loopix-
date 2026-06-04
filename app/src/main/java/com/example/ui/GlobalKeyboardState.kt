package com.example.ui

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

object GlobalKeyboardState {
    private val _perfActiveKeys = MutableStateFlow<Set<Int>>(emptySet())
    val perfActiveKeys: StateFlow<Set<Int>> = _perfActiveKeys.asStateFlow()

    fun setPerfKey(pitch: Int, active: Boolean) {
        val current = _perfActiveKeys.value.toMutableSet()
        if (active) current.add(pitch) else current.remove(pitch)
        _perfActiveKeys.value = current
    }
}
