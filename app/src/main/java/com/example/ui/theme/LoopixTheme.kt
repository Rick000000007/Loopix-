package com.example.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf

object LoopixTheme {
    var isDarkTheme by mutableStateOf(true)
        private set

    fun updateTheme(isDark: Boolean) {
        if (isDark) applyDarkTheme() else applyLightTheme()
    }

    private fun applyLightTheme() {
        isDarkTheme = false
        colors.background = Color(0xFFF1F3F0)
        colors.surface = Color(0xFFFFFFFF)
        colors.surfaceHeader = Color(0xFFF7F8F5)
        colors.panelBackground = Color(0xFFFCFDFB)
        colors.border = Color(0xFFDFE1DB)
        colors.borderLight = Color(0xFFECEFEA)
        colors.textPrimary = Color(0xFF20221F)
        colors.textSecondary = Color(0xFF6E716B)
        colors.textMuted = Color(0xFFA1A49E)
        colors.errorTitle = Color(0xFFC62828)
    }

    private fun applyDarkTheme() {
        isDarkTheme = true
        colors.background = Color(0xFF121212)
        colors.surface = Color(0xFF242526)
        colors.surfaceHeader = Color(0xFF1E1E1E)
        colors.panelBackground = Color(0xFF181818)
        colors.border = Color(0xFF3A3A3A)
        colors.borderLight = Color(0xFF2E2E2E)
        colors.textPrimary = Color(0xFF9E9E8E)
        colors.textSecondary = Color(0xFF7A7A6A)
        colors.textMuted = Color(0xFF555545)
        colors.errorTitle = Color(0xFFEF5350)
    }

    object colors {
        var background by mutableStateOf(Color(0xFF121212))
        var surface by mutableStateOf(Color(0xFF242526))
        var surfaceHeader by mutableStateOf(Color(0xFF1E1E1E))
        var panelBackground by mutableStateOf(Color(0xFF181818))
        var border by mutableStateOf(Color(0xFF3A3A3A))
        var borderLight by mutableStateOf(Color(0xFF2E2E2E))
        var textPrimary by mutableStateOf(Color(0xFF9E9E8E))
        var textSecondary by mutableStateOf(Color(0xFF7A7A6A))
        var textMuted by mutableStateOf(Color(0xFF555545))

        // Brand details
        val brand = Color(0xFF528D2B) // Desktop Synth Premium Green
        val accentCyan = Color(0xFF3B82F6) // Re-harmonized more professional levels
        val accentLime = Color(0xFF528D2B)
        val accentOrange = Color(0xFFE27415)
        val accentPurple = Color(0xFF8B5CF6)
        
        var errorTitle by mutableStateOf(Color(0xFFEF5350))
        val active = Color(0xFF528D2B)
        val warning = Color(0xFFC48E00)
        
        val trackColors = listOf(
            Color(0xFF3B82F6), // Professional blue
            Color(0xFF528D2B), // Premium Synth Green
            Color(0xFFE27415), // Elegant Amber
            Color(0xFF8B5CF6), // Royal Purple
            Color(0xFF10B981), // Emerald
            Color(0xFFEC4899), // Rose Pink
            Color(0xFFF59E0B)  // Gold
        )
    }
    
    object typography {
        val topBarTitle: TextStyle get() = TextStyle(
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.Bold,
            fontSize = 15.sp,
            letterSpacing = 1.sp,
            color = colors.textPrimary
        )
        val labelSmall: TextStyle get() = TextStyle(
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.SemiBold,
            fontSize = 10.sp,
            letterSpacing = 0.5.sp,
            color = colors.textSecondary
        )
        val labelMini: TextStyle get() = TextStyle(
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Normal,
            fontSize = 8.sp,
            letterSpacing = 0.5.sp,
            color = colors.textSecondary
        )
        val bodySmall: TextStyle get() = TextStyle(
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.Normal,
            fontSize = 11.sp,
            color = colors.textPrimary
        )
        val bodyMedium: TextStyle get() = TextStyle(
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.Normal,
            fontSize = 13.sp,
            color = colors.textPrimary
        )
        val titleMedium: TextStyle get() = TextStyle(
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.Bold,
            fontSize = 15.sp,
            color = colors.textPrimary
        )
    }
    
    object dimensions {
        val topBarHeight = 44.dp
        val trackHeaderWidth = 140.dp
        val defaultTrackHeight = 56.dp
        val thinBorder = 1.dp
        val border = 1.dp
        val thickBorder = 1.5.dp
        val borderRadius = 6.dp
        val borderRadiusSmall = 3.dp
    }
    
    object spacing {
        val xs = 2.dp
        val sm = 4.dp
        val md = 8.dp
        val lg = 12.dp
        val xl = 16.dp
        val xxl = 24.dp
    }
}
