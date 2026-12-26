package com.julesmeister.staffless.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val Light = lightColorScheme(
    primary = Vermilion, onPrimary = Color.White,
    primaryContainer = Color(0xFFFFDBCF), onPrimaryContainer = Color(0xFF3A0B00),
    secondary = Teal, onSecondary = Color.White,
    secondaryContainer = Color(0xFFC7EBE3), onSecondaryContainer = Color(0xFF00201B),
    background = Paper, onBackground = Ink,
    surface = Paper, onSurface = Ink, onSurfaceVariant = InkSoft,
    surfaceContainerLowest = PaperRaised, surfaceContainerLow = PaperRaised,
    surfaceContainer = PaperSunk, surfaceContainerHigh = Color(0xFFEDE4D1), surfaceContainerHighest = Color(0xFFE7DDC8),
    outline = Color(0xFF8A8172), outlineVariant = PaperLine,
    error = Color(0xFFB3261E),
)

private val Dark = darkColorScheme(
    primary = Ember, onPrimary = Color(0xFF3A1100),
    primaryContainer = Color(0xFF6B2A12), onPrimaryContainer = Color(0xFFFFDBCF),
    secondary = Lagoon, onSecondary = Color(0xFF00382F),
    secondaryContainer = Color(0xFF1B5148), onSecondaryContainer = Color(0xFFC7EBE3),
    background = Night, onBackground = Bone,
    surface = Night, onSurface = Bone, onSurfaceVariant = BoneSoft,
    surfaceContainerLowest = NightSunk, surfaceContainerLow = NightRaised,
    surfaceContainer = Color(0xFF241F1B), surfaceContainerHigh = Color(0xFF2D2722), surfaceContainerHighest = Color(0xFF37312B),
    outline = Color(0xFF8F8576), outlineVariant = NightLine,
    error = Color(0xFFFFB4AB),
)

private val StaffShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

@Composable
fun StaffTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (dark) Dark else Light,
        typography = StaffTypography,
        shapes = StaffShapes,
        content = content,
    )
}
