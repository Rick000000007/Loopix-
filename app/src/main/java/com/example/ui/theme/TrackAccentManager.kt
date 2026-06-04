package com.example.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.ColorUtils

object TrackAccentManager {
    private val DEFAULT_ACCENT = Color(0xFF528D2B) // Premium Synth Green from image

    fun harmonizeTrackColor(color: Color): Color {
        val hsl = FloatArray(3)
        ColorUtils.colorToHSL(color.toArgb(), hsl)
        
        // Neon / high sat softening
        if (hsl[1] > 0.85f) {
            hsl[1] = 0.72f
        } else if (hsl[1] < 0.3f) {
            hsl[1] = 0.55f // provide professional saturation
        }
        
        // Lightness adjustment for high readability against soft warm light gray background
        // We want a modern synth premium color (refined, visible thin lines, clean contrast)
        if (hsl[2] > 0.65f) {
            hsl[2] = 0.42f // darken very light colors
        } else if (hsl[2] < 0.25f) {
            hsl[2] = 0.38f // brighten very dark colors
        } else {
            // Tighten lightness to the 0.35 - 0.50 range for consistency
            hsl[2] = hsl[2].coerceIn(0.35f, 0.48f)
        }
        
        return Color(ColorUtils.HSLToColor(hsl))
    }

    /**
     * Creates a soft, light background tint of the track color (with low opacity or high lightness)
     */
    fun getPanelBackgroundTint(color: Color): Color {
        val hsl = FloatArray(3)
        ColorUtils.colorToHSL(harmonizeTrackColor(color).toArgb(), hsl)
        hsl[2] = 0.97f // very high lightness
        hsl[1] = hsl[1].coerceAtMost(0.15f) // very low saturation
        return Color(ColorUtils.HSLToColor(hsl))
    }

    /**
     * Theme-safe color scaling for parameters.
     */
    fun scaleColorLightness(color: Color, factor: Float): Color {
        val hsl = FloatArray(3)
        ColorUtils.colorToHSL(color.toArgb(), hsl)
        hsl[2] = (hsl[2] * factor).coerceIn(0f, 1f)
        return Color(ColorUtils.HSLToColor(hsl))
    }

    fun getTintedColor(color: Color, alpha: Float): Color {
        return harmonizeTrackColor(color).copy(alpha = alpha)
    }

    fun getDefaultAccent(): Color = DEFAULT_ACCENT
}

val LocalTrackAccentColor: ProvidableCompositionLocal<Color> = compositionLocalOf {
    Color(0xFF528D2B) // Default Premium Green
}
