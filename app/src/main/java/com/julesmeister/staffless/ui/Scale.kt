package com.julesmeister.staffless.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.draw.clip
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.text.font.FontWeight
import com.julesmeister.staffless.ui.glass.glassSheen

/**
 * How big the whole app draws. Smaller fits more bars on screen. A phone draws larger than a
 * tablet at the same setting: its screen is small and held close, and it shows one bar a line anyway.
 */
enum class UiSize(val label: String, val factor: Float, val phoneFactor: Float) {
    Small("Small", 0.6f, 0.8f),
    Medium("Medium", 0.72f, 0.9f),
    Large("Large", 0.88f, 1f),
}

/** Phones: the shorter side of the screen is under 600 dp. */
fun isPhone(smallestWidthDp: Int): Boolean = smallestWidthDp < 600

class UiSizeState(val size: UiSize, val set: (UiSize) -> Unit)

val LocalUiSize = staticCompositionLocalOf { UiSizeState(UiSize.Medium) {} }

/** "Aa" button that opens the Small / Medium / Large choice. */
@Composable
fun SizeButton() {
    val state = LocalUiSize.current
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton({ open = true }) {
            Text("Aa", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
        }
        AppMenu(open, { open = false }) {
            UiSize.entries.forEach { s ->
                AppMenuItem(s.label, selected = s == state.size, onClick = { open = false; state.set(s) })
            }
        }
    }
}

/**
 * The app's dropdown: white in light theme so dark text reads clearly on the warm page,
 * rounded like the cards, with a soft shadow instead of an outline.
 */
@Composable
fun AppMenu(expanded: Boolean, onDismiss: () -> Unit, content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    val dark = androidx.compose.foundation.isSystemInDarkTheme()
    val base = if (dark) MaterialTheme.colorScheme.surfaceContainerHighest else androidx.compose.ui.graphics.Color.White
    val shape = androidx.compose.foundation.shape.RoundedCornerShape(18.dp)
    // Frosted glass: white (so text keeps full contrast), a bright top sheen, a faint tint toward the bottom.
    // Menus open in their own window, so there is nothing to blur behind them; the sheen carries the look.
    val frost = androidx.compose.ui.graphics.Brush.verticalGradient(
        listOf(base, androidx.compose.ui.graphics.lerp(base, MaterialTheme.colorScheme.surfaceContainer, if (dark) 0.3f else 0.55f)),
    )
    DropdownMenu(
        expanded, onDismiss,
        shape = shape,
        containerColor = base,
        shadowElevation = 12.dp,
        tonalElevation = 0.dp,
        modifier = androidx.compose.ui.Modifier.background(frost)
            .glassSheen(shape)
            .padding(horizontal = 6.dp).widthIn(min = 168.dp),
        content = content,
    )
}

/** A menu row: rounded highlight for the current choice, red text for destructive actions. */
@Composable
fun AppMenuItem(
    text: String,
    onClick: () -> Unit,
    selected: Boolean = false,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    destructive: Boolean = false,
) {
    val cs = MaterialTheme.colorScheme
    val color = if (destructive) cs.error else cs.onSurface
    androidx.compose.foundation.layout.Row(
        androidx.compose.ui.Modifier.fillMaxWidth()
            .padding(vertical = 2.dp)
            .clip(androidx.compose.foundation.shape.RoundedCornerShape(10.dp))
            .background(if (selected) cs.secondaryContainer else androidx.compose.ui.graphics.Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
    ) {
        if (icon != null) Icon(icon, null, androidx.compose.ui.Modifier.padding(end = 12.dp).size(20.dp), tint = color)
        Text(
            text, androidx.compose.ui.Modifier.weight(1f),
            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal),
            color = if (selected) cs.onSecondaryContainer else color,
        )
        if (selected) Icon(Icons.Default.Check, "Selected", androidx.compose.ui.Modifier.padding(start = 12.dp).size(20.dp), tint = cs.onSecondaryContainer)
    }
}

/** White surfaces for menus and dialogs in light theme, so dark text reads clearly on the warm page. */
@Composable
fun dialogColor(): androidx.compose.ui.graphics.Color =
    if (androidx.compose.foundation.isSystemInDarkTheme()) MaterialTheme.colorScheme.surfaceContainerHighest
    else androidx.compose.ui.graphics.Color.White
