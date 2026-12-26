package com.julesmeister.staffless.ui.chart

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/**
 * Shown when the pasted text doesn't look like one melody line. It's a guess from the text alone:
 * it can't tell whether the notes themselves are the tune.
 */
@Composable
fun MelodyBanner(issues: List<String>, modifier: Modifier = Modifier) {
    if (issues.isEmpty()) return
    Column(
        modifier.background(MaterialTheme.colorScheme.errorContainer, MaterialTheme.shapes.medium).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            "This may not be melody only", fontWeight = FontWeight.Bold,
            style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onErrorContainer,
        )
        Text(
            "Ask the AI again with \"Melody only\", or remove these lines:",
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onErrorContainer,
        )
        issues.take(5).forEach {
            Text("• $it", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onErrorContainer)
        }
    }
}
