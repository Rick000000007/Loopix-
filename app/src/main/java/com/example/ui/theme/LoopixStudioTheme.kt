package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

object LoopixStudioTheme {
    object colors {
        val background get() = LoopixTheme.colors.background
        val surface get() = LoopixTheme.colors.surface
        val surfaceHeader get() = LoopixTheme.colors.surfaceHeader
        val panelBackground get() = LoopixTheme.colors.panelBackground
        val border get() = LoopixTheme.colors.border
        val borderLight get() = LoopixTheme.colors.borderLight
        val textPrimary get() = LoopixTheme.colors.textPrimary
        val textSecondary get() = LoopixTheme.colors.textSecondary
        val textMuted get() = LoopixTheme.colors.textMuted
        
        val brand get() = LoopixTheme.colors.brand
        val active get() = LoopixTheme.colors.active
        val warning get() = LoopixTheme.colors.warning
        val error get() = LoopixTheme.colors.errorTitle
        
        val controlBg get() = LoopixTheme.colors.surfaceHeader
        val controlBorder get() = LoopixTheme.colors.border
    }
    
    object typography {
        val displayHeader: TextStyle get() = TextStyle(
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.Light,
            fontSize = 20.sp,
            letterSpacing = 0.5.sp,
            color = colors.textPrimary
        )

        val sectionHeader: TextStyle get() = TextStyle(
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.Bold,
            fontSize = 11.sp,
            letterSpacing = 1.sp,
            color = colors.textPrimary
        )
        
        val parameterLabel: TextStyle get() = TextStyle(
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.SemiBold,
            fontSize = 9.sp,
            letterSpacing = 0.5.sp,
            color = colors.textSecondary
        )
        
        val valueLabel: TextStyle get() = TextStyle(
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Medium,
            fontSize = 10.sp,
            color = colors.textPrimary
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
    }
    
    object dimensions {
        val panelCornerRadius = 6.dp
        val controlCornerRadius = 3.dp
        val thinOutline = 1.dp
        val gridGap = 8.dp
        val panelPadding = 12.dp
        val knobSize = 44.dp
        val sliderHeight = 6.dp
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

@Composable
fun LoopixStudioTheme(
    activeTrackColor: Color = LoopixStudioTheme.colors.brand,
    content: @Composable () -> Unit
) {
    val harmonizedAccent = TrackAccentManager.harmonizeTrackColor(activeTrackColor)
    
    val isDark = LoopixTheme.isDarkTheme
    val m3ColorScheme = if (isDark) {
        androidx.compose.material3.darkColorScheme(
            primary = harmonizedAccent,
            onPrimary = Color.Black,
            secondary = LoopixStudioTheme.colors.textSecondary,
            background = LoopixStudioTheme.colors.background,
            surface = LoopixStudioTheme.colors.surface,
            onBackground = LoopixStudioTheme.colors.textPrimary,
            onSurface = LoopixStudioTheme.colors.textPrimary,
            outline = LoopixStudioTheme.colors.border
        )
    } else {
        lightColorScheme(
            primary = harmonizedAccent,
            onPrimary = Color.White,
            secondary = LoopixStudioTheme.colors.textSecondary,
            background = LoopixStudioTheme.colors.background,
            surface = LoopixStudioTheme.colors.surface,
            onBackground = LoopixStudioTheme.colors.textPrimary,
            onSurface = LoopixStudioTheme.colors.textPrimary,
            outline = LoopixStudioTheme.colors.border
        )
    }

    CompositionLocalProvider(
        LocalTrackAccentColor provides harmonizedAccent
    ) {
        MaterialTheme(
            colorScheme = m3ColorScheme,
            typography = Typography,
            content = content
        )
    }
}
