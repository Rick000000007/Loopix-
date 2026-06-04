package com.example.utils

import androidx.compose.runtime.staticCompositionLocalOf

val LocalUndoManager = staticCompositionLocalOf<UndoManager?> { null }
