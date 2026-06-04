package com.example.arrangement

data class LoopRegion(
    var isEnabled: Boolean = false,
    var startPosition: Long = 0,
    var endPosition: Long = 16 // beats multiplied by factor maybe, but let's keep consistent with Long
)
