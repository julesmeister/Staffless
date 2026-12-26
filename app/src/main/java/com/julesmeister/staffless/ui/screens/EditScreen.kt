package com.julesmeister.staffless.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.julesmeister.staffless.chart.Chart
import com.julesmeister.staffless.chart.ChartParser
import com.julesmeister.staffless.data.Samples
import com.julesmeister.staffless.data.Sheet
import com.julesmeister.staffless.ui.chart.BarView
import com.julesmeister.staffless.ui.chart.MelodyBanner
import kotlinx.coroutines.launch

/**
 * Paste or edit a chart. On wide screens the live preview sits beside the text, so mistakes
 * from the other AI show up while you fix them.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditScreen(existing: Sheet?, prefill: String?, onBack: () -> Unit, onSave: (title: String, source: String) -> Unit) {
    var title by rememberSaveable { mutableStateOf(existing?.title ?: "") }
    var source by rememberSaveable { mutableStateOf(existing?.source ?: prefill ?: "") }
    val clipboard = LocalClipboard.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val chart = remember(source) { ChartParser.parse(source) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text(if (existing == null) "Import chart" else "Edit chart", style = MaterialTheme.typography.titleLarge) },
                navigationIcon = { IconButton(onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { inner ->
        BoxWithConstraints(Modifier.padding(inner).imePadding().fillMaxSize()) {
            val wide = maxWidth >= 840.dp
            val form: @Composable (Modifier) -> Unit = { m ->
                Column(m.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Text(
                        "Paste the text chart the other AI made from your sheet photo.",
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedTextField(title, { title = it }, Modifier.fillMaxWidth(), label = { Text("Title") }, singleLine = true)
                    OutlinedTextField(
                        source, { source = it },
                        Modifier.fillMaxWidth().heightIn(min = if (wide) 420.dp else 260.dp),
                        label = { Text("Chart text") },
                        textStyle = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 13.sp, lineHeight = 18.sp),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton({
                            scope.launch {
                                clipboard.getClipEntry()?.clipData?.takeIf { it.itemCount > 0 }
                                    ?.getItemAt(0)?.coerceToText(context)?.toString()?.let { source = it }
                            }
                        }) { Text("Paste") }
                        OutlinedButton({ title = title.ifBlank { "Example chart" }; source = Samples.exampleSource }) { Text("Example") }
                        if (source.isNotEmpty()) OutlinedButton({ source = "" }) { Text("Clear") }
                    }
                    Status(source, chart)
                    MelodyBanner(chart.melodyIssues, Modifier.fillMaxWidth())
                    if (!wide && chart.bars.isNotEmpty()) {
                        Text("Preview", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                        chart.bars.take(4).forEach { BarView(it, chart.beats) }
                    }
                    Button({ onSave(title, source) }, Modifier.fillMaxWidth().padding(bottom = 24.dp), enabled = chart.bars.isNotEmpty()) {
                        Text("Save and view")
                    }
                }
            }
            if (wide) {
                Row(Modifier.fillMaxSize()) {
                    form(Modifier.weight(1f).widthIn(max = 640.dp).fillMaxHeight())
                    LazyColumn(
                        Modifier.weight(1f).fillMaxHeight().padding(end = 20.dp, top = 8.dp)
                            .background(MaterialTheme.colorScheme.surfaceContainerLow, MaterialTheme.shapes.large)
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        item { Text("Live preview", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary) }
                        if (chart.bars.isEmpty()) item {
                            Text("Bars appear here as you paste.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        items(chart.bars) { BarView(it, chart.beats) }
                    }
                }
            } else {
                form(Modifier.fillMaxSize().align(Alignment.TopCenter).widthIn(max = 720.dp))
            }
        }
    }
}

@Composable
private fun Status(source: String, chart: Chart) {
    val bars = chart.bars.size
    val n = chart.warnings.size
    val status = when {
        source.isBlank() -> "Waiting for a chart."
        bars == 0 -> "No bars found yet. Each bar line starts with its number, or P for a pickup."
        else -> "Found $bars bar${if (bars == 1) "" else "s"} in ${chart.beats} beats" +
            if (n == 0) ". Every bar adds up." else ", with $n thing${if (n == 1) "" else "s"} to check."
    }
    Text(status, style = MaterialTheme.typography.bodyMedium)
    chart.warnings.take(6).forEach {
        Text("• $it", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
