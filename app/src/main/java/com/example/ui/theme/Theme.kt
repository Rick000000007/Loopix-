package com.example.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

@Composable
fun MyApplicationTheme(
  darkTheme: Boolean = false,
  dynamicColor: Boolean = false,
  activeTrackColor: Color = LoopixStudioTheme.colors.brand,
  content: @Composable () -> Unit,
) {
  LoopixStudioTheme(activeTrackColor = activeTrackColor, content = content)
}
