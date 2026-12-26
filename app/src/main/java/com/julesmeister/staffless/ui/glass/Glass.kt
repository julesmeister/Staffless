package com.julesmeister.staffless.ui.glass

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.ExperimentalHazeApi
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.HazePerformanceMode
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.glass.GlassStyle
import dev.chrisbanes.haze.glass.SurfaceProfile
import dev.chrisbanes.haze.glass.hazeGlass

/**
 * Liquid Glass for the app's chrome only (toolbars, the beat ruler, the import button), never for the
 * chart itself: glass floats above content, content stays opaque. Recipe from the apple-liquid-glass
 * skill (Haze 2.0.1). Haze falls back to a plain veil where refraction isn't available (< Android 13).
 *
 * [carriesText] keeps a heavier tint so words stay readable over the colourful note capsules.
 */
@OptIn(ExperimentalHazeApi::class)
@Composable
fun Modifier.liquidGlass(
    backdrop: HazeState,
    shape: RoundedCornerShape = RoundedCornerShape(50),
    carriesText: Boolean = true,
    floating: Boolean = false,
): Modifier {
    val page = MaterialTheme.colorScheme.background
    val dark = page.luminance() < 0.5f
    val style = remember(page, shape, carriesText) {
        GlassStyle {
            backgroundColor(page)
            tint(page.copy(alpha = if (carriesText) (if (dark) 0.55f else 0.45f) else 0.12f))
            whitePoint(if (dark) 0.04f else 0.12f)
            chromaMultiplier(1.3f)
            optics(
                blurRadius = 30.dp,
                refractionStrength = 1f,
                refractionHeightFraction = 0.618f,
                refractionDisplacement = 20.dp,
                refractionFoldStrength = 0.8f,
                depth = 0.9f,
            )
            specularIntensity(if (dark) 0.45f else 0.7f)
            ambientResponse(0.35f)
            edgeSoftness(1.dp)
            shape(shape)
            surfaceProfile(SurfaceProfile.Squircle)
            chromaticAberrationStrength(0.1f)
        }
    }
    // The rim: brightest upper-left, faint on the sides, picking up lower-right. Dimmer in dark mode.
    val rim = remember(dark) {
        val a = if (dark) 0.45f else 0.9f
        Brush.linearGradient(
            0f to Color.White.copy(alpha = a),
            0.45f to Color.White.copy(alpha = a * 0.16f),
            1f to Color.White.copy(alpha = a * 0.55f),
        )
    }
    // Floating controls (the FAB) get a soft drop shadow so they lift off a plain page.
    val lift = if (floating) Modifier.shadow(if (dark) 4.dp else 10.dp, shape, ambientColor = Color.Black.copy(alpha = 0.25f), spotColor = Color.Black.copy(alpha = 0.25f)) else Modifier
    // Refraction needs Android 13+. Below that, Haze's fallback reads as an outlined box, so draw a
    // flat, solid surface instead: same shape and lift, no rim.
    if (Build.VERSION.SDK_INT < 33) {
        val flat = if (dark) MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.surfaceContainerLowest
        return this.then(lift).background(flat.copy(alpha = 0.96f), shape)
    }
    return this
        .then(lift)
        .hazeGlass(input = HazeInput.Sources(backdrop), style = style, performanceMode = HazePerformanceMode.Quality)
        .border(1.dp, rim, shape)
}
