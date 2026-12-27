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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.clip
import dev.chrisbanes.haze.blur.hazeBlur
import androidx.compose.ui.graphics.drawOutline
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
 * The light on a glass control, drawn over its fill and under its content: a soft specular bloom at the
 * upper left and a faint glow where light leaves the bottom. With [tint], the body is that colour, like
 * tinted glass on a primary action (colour on the background, never on the glyph alone).
 * This is what makes a control read as glass where real blur and refraction aren't available.
 */
fun Modifier.glassSheen(shape: androidx.compose.ui.graphics.Shape, tint: Color? = null): Modifier = drawBehind {
    val o = shape.createOutline(size, layoutDirection, this)
    if (tint != null) {
        drawOutline(o, Brush.verticalGradient(listOf(androidx.compose.ui.graphics.lerp(tint, Color.White, 0.30f), tint, androidx.compose.ui.graphics.lerp(tint, Color.Black, 0.12f))))
    }
    val r = minOf(size.width, size.height)
    // Specular bloom, upper left.
    drawOutline(
        o,
        Brush.radialGradient(
            listOf(Color.White.copy(alpha = if (tint != null) 0.55f else 0.85f), Color.White.copy(alpha = 0f)),
            center = androidx.compose.ui.geometry.Offset(r * 0.38f, r * 0.22f), radius = r * 0.62f,
        ),
    )
    // Light passing through and out of the bottom edge.
    drawOutline(
        o,
        Brush.radialGradient(
            listOf(Color.White.copy(alpha = if (tint != null) 0.30f else 0.5f), Color.White.copy(alpha = 0f)),
            center = androidx.compose.ui.geometry.Offset(size.width * 0.62f, size.height * 1.08f), radius = r * 0.55f,
        ),
    )
    // A darker lower body gives it thickness.
    drawOutline(o, Brush.verticalGradient(0.55f to Color.Black.copy(alpha = 0f), 1f to Color.Black.copy(alpha = if (tint != null) 0.10f else 0.05f)))
}

/**
 * A frosted card for lists sitting on glass (the library panel): bright at the top, softer below, lifted by
 * a soft shadow, no outline. Opaque on purpose: a see-through fill would show its own shadow underneath.
 * [selected] makes it warm orange glass: an orange gradient with a soft light across the top.
 */
@Composable
fun Modifier.glassCard(shape: androidx.compose.ui.graphics.Shape, selected: Boolean = false): Modifier {
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    val under = cs.surfaceContainerLow
    val (top, bottom) = when {
        selected && dark -> androidx.compose.ui.graphics.lerp(under, Color(0xFFF59A4E), 0.45f) to androidx.compose.ui.graphics.lerp(under, Color(0xFFD9611F), 0.35f)
        selected -> Color(0xFFFFDDB3) to Color(0xFFF7AE6A)
        dark -> androidx.compose.ui.graphics.lerp(under, Color.White, 0.10f) to androidx.compose.ui.graphics.lerp(under, Color.White, 0.04f)
        else -> androidx.compose.ui.graphics.lerp(under, Color.White, 0.92f) to androidx.compose.ui.graphics.lerp(under, Color.White, 0.55f)
    }
    return this
        .shadow(if (dark) 2.dp else 5.dp, shape, ambientColor = Color.Black.copy(alpha = 0.10f), spotColor = Color.Black.copy(alpha = 0.16f))
        .background(Brush.verticalGradient(listOf(top, bottom)), shape)
        .then(
            if (!selected) Modifier else Modifier.drawBehind {
                // A soft band of light over the top half reads as glass without a shiny bubble.
                drawOutline(
                    shape.createOutline(size, layoutDirection, this),
                    Brush.verticalGradient(0f to Color.White.copy(alpha = if (dark) 0.10f else 0.45f), 0.5f to Color.White.copy(alpha = 0f)),
                )
            },
        )
}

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
    sheen: Boolean = true,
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
    // Refraction needs Android 13+. Haze-glass's own fallback reads as an outlined box, so Android 12
    // gets plain blur instead, and Android 11 and older a solid surface: same shape and lift, no rim.
    if (Build.VERSION.SDK_INT in 31..32) {
        // Android 12: no refraction, but real frosted blur. The backdrop is blurred and tinted with the
        // page colour (heavier where words sit on it), then lit by the same sheen as the other glass.
        val blur = remember(page, carriesText, dark) {
            dev.chrisbanes.haze.blur.HazeBlurStyle {
                blurRadius(28.dp)
                backgroundColor(page)
                noiseFactor(0.06f)
                colorEffects(listOf(dev.chrisbanes.haze.blur.HazeColorEffect.tint(page.copy(alpha = if (carriesText) 0.72f else 0.35f))))
            }
        }
        return this
            .then(lift)
            .clip(shape)
            .hazeBlur(input = HazeInput.Sources(backdrop), style = blur)
            .then(if (sheen) Modifier.glassSheen(shape) else Modifier)
    }
    if (Build.VERSION.SDK_INT < 31) {
        val cs = MaterialTheme.colorScheme
        // Fully opaque: without blur, any see-through lets the content behind ghost through the text.
        // A light-from-above gradient stands in for the glass's sheen.
        val fill = if (dark) Brush.verticalGradient(listOf(cs.surfaceContainerHighest, cs.surfaceContainerHigh))
            else Brush.verticalGradient(listOf(cs.surfaceContainerLowest, cs.surfaceContainerLow))
        return this.then(lift).background(fill, shape)
    }
    return this
        .then(lift)
        .hazeGlass(input = HazeInput.Sources(backdrop), style = style, performanceMode = HazePerformanceMode.Quality)
        .border(1.dp, rim, shape)
}
