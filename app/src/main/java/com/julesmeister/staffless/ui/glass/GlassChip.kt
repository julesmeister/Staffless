package com.julesmeister.staffless.ui.glass

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

/**
 * A toggle or action as a small glass pill floating over the chart: it blurs what scrolls under it,
 * with a soft lift. When on, a soft tint of the secondary colour fills the glass.
 */
@Composable
fun GlassChip(
    haze: dev.chrisbanes.haze.HazeState,
    selected: Boolean,
    label: String,
    onClick: () -> Unit,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    enabled: Boolean = true,
) {
    val pill = RoundedCornerShape(50)
    val cs = MaterialTheme.colorScheme
    val ink = if (selected) cs.onSecondaryContainer else cs.onSurface
    androidx.compose.runtime.CompositionLocalProvider(androidx.compose.material3.LocalContentColor provides ink) {
        Row(
            Modifier.height(36.dp)
                .shadow(3.dp, pill, ambientColor = androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.16f), spotColor = androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.16f))
                .liquidGlass(haze, pill, carriesText = true, sheen = false).clip(pill)
                .then(if (selected) Modifier.background(cs.secondaryContainer.copy(alpha = 0.7f)) else Modifier)
                .semantics { this.selected = selected }
                .graphicsLayer { alpha = if (enabled) 1f else 0.45f }
                .clickable(enabled = enabled, onClick = onClick)
                .padding(start = if (leading != null) 10.dp else 14.dp, end = if (trailing != null) 10.dp else 14.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            leading?.invoke()
            Text(label, style = MaterialTheme.typography.labelLarge, color = ink)
            trailing?.invoke()
        }
    }
}
