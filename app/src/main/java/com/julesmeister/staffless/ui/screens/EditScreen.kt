package com.julesmeister.staffless.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.julesmeister.staffless.chart.Chart
import com.julesmeister.staffless.chart.ChartParser
import com.julesmeister.staffless.chart.ChartText
import com.julesmeister.staffless.data.Samples
import com.julesmeister.staffless.data.Sheet
import com.julesmeister.staffless.ui.chart.BarView
import com.julesmeister.staffless.ui.chart.MelodyBanner
import kotlinx.coroutines.launch
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import com.julesmeister.staffless.ui.glass.liquidGlass
import dev.chrisbanes.haze.hazeSource

private val FieldShape = RoundedCornerShape(14.dp)

/**
 * Paste or edit a chart. On wide screens the live preview sits beside the text, so mistakes
 * from the other AI show up while you fix them. Flat Material 3: filled fields with no
 * outline or underline, tonal buttons, and the status in a soft card.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditScreen(existing: Sheet?, prefill: String?, onBack: () -> Unit, onSave: (title: String, source: String) -> Unit) {
    var title by rememberSaveable { mutableStateOf(existing?.title ?: prefill?.let(ChartText::title)?.let(::capitalWords) ?: "") }
    var source by rememberSaveable { mutableStateOf(existing?.source ?: prefill ?: "") }
    val clipboard = LocalClipboard.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val chart = remember(source) { ChartParser.parse(source) }
    val canSave = chart.bars.isNotEmpty()
    // One short line under the buttons saying what Paste or Copy just did.
    // What a button just did, as a snackbar. A clear can be undone from it.
    val snack = remember { androidx.compose.material3.SnackbarHostState() }
    val say: (String, (() -> Unit)?) -> Unit = { msg, undo ->
        snack.currentSnackbarData?.dismiss()
        scope.launch {
            val r = snack.showSnackbar(
                msg, actionLabel = if (undo != null) "Undo" else null, withDismissAction = undo == null && msg.length > 60,
                duration = if (undo != null || msg.length > 60) androidx.compose.material3.SnackbarDuration.Long else androidx.compose.material3.SnackbarDuration.Short,
            )
            if (r == androidx.compose.material3.SnackbarResult.ActionPerformed) undo?.invoke()
        }
    }
    val paste: () -> Unit = {
        scope.launch {
            val text = clipboard.getClipEntry()?.clipData?.takeIf { it.itemCount > 0 }
                ?.getItemAt(0)?.coerceToText(context)?.toString()
            say(when {
                text.isNullOrBlank() -> "The clipboard is empty. Copy the AI's answer first."
                ChartText.isPrompt(text) -> "That's the prompt, not the chart. Copy the AI's answer, then paste."
                else -> {
                    val clean = ChartText.clean(text)
                    // The rest of a cut-off answer goes on the end instead of replacing what's there.
                    val joined = ChartText.continueWith(source, clean)
                    val added = joined?.let { ChartParser.parse(clean).bars.size }
                    source = joined ?: clean
                    ChartText.title(clean)?.let { if (title.isBlank()) title = capitalWords(it) }
                    val parsed = ChartParser.parse(source).bars
                    val bars = parsed.size
                    when {
                        bars == 0 -> "Pasted, but no bars found. Is it the whole chart?"
                        added != null && ChartText.looksCutOff(text) -> "Added $added bars, $bars in all. This part looks cut off too, after bar ${parsed.last().label}."
                        added != null -> "Added $added bars to the end, $bars in all."
                        ChartText.looksCutOff(text) -> "Pasted $bars bar${if (bars == 1) "" else "s"}, but the answer looks cut off after bar ${parsed.last().label}. " +
                            "Ask the AI to continue from there, then paste the rest at the end."
                        else -> "Pasted $bars bar${if (bars == 1) "" else "s"}."
                    }
                }
            }, null)
        }
    }
    // The small copy / paste / clear buttons on each field.
    val copyText: (String, String) -> Unit = { what, text ->
        scope.launch {
            clipboard.setClipEntry(androidx.compose.ui.platform.ClipEntry(android.content.ClipData.newPlainText("Staffless $what", text)))
            say("Copied the $what.", null)
        }
    }
    val pasteTitle: () -> Unit = {
        scope.launch {
            val text = clipboard.getClipEntry()?.clipData?.takeIf { it.itemCount > 0 }
                ?.getItemAt(0)?.coerceToText(context)?.toString()?.lines()?.firstOrNull { it.isNotBlank() }?.trim()
            if (text.isNullOrEmpty()) say("The clipboard is empty.", null) else { title = capitalWords(text); say("Pasted the title.", null) }
        }
    }
    val copyFlow: () -> Unit = {
        scope.launch {
            clipboard.setClipEntry(
                androidx.compose.ui.platform.ClipEntry(android.content.ClipData.newPlainText("Staffless melody", com.julesmeister.staffless.chart.Flow.request(source, chart))),
            )
            val n = com.julesmeister.staffless.chart.Flow.spots(chart).size
            say("Copied, with ${if (n == 0) "no dull spots found" else "$n spot${if (n == 1) "" else "s"} to liven up"}. Paste it into the same AI chat.", null)
        }
    }
    val copyFix: () -> Unit = {
        scope.launch {
            clipboard.setClipEntry(
                androidx.compose.ui.platform.ClipEntry(android.content.ClipData.newPlainText("Staffless fix-up", ChartText.fixRequest(source, chart))),
            )
            say("Copied. Paste it into the same AI chat, then paste its answer here.", null)
        }
    }

    // The form scrolls under its floating Save button, so the glass has something to frost.
    val haze = dev.chrisbanes.haze.rememberHazeState()
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        // White, lifted above the floating Save button.
        snackbarHost = {
            androidx.compose.material3.SnackbarHost(snack, Modifier.padding(bottom = 72.dp)) { d ->
                androidx.compose.material3.Snackbar(
                    d, shape = RoundedCornerShape(14.dp),
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    actionColor = MaterialTheme.colorScheme.primary,
                    dismissActionContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        topBar = {
            TopAppBar(
                title = { Text(if (existing == null) "Import chart" else "Edit chart", style = MaterialTheme.typography.titleLarge) },
                navigationIcon = { IconButton(onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
                actions = {
                    GlassSave("Save", canSave, haze, Modifier.padding(end = 12.dp).height(40.dp)) { onSave(title, source) }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { inner ->
        BoxWithConstraints(Modifier.padding(inner).imePadding().fillMaxSize()) {
            val wide = maxWidth >= 840.dp
            val form: @Composable (Modifier) -> Unit = { m ->
              Box(m) {
                Column(
                    Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).hazeSource(haze)
                        .verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        "Paste the text chart the other AI made from your sheet photo.",
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    SoftField(
                        title, { title = capitalWords(it) }, "Title", Modifier.fillMaxWidth(), singleLine = true,
                        keyboard = androidx.compose.foundation.text.KeyboardOptions(capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.Words),
                    ) {
                        FieldActions(
                            "title", title.isNotEmpty(),
                            onCopy = { copyText("title", title) }, onPaste = pasteTitle,
                            onClear = { val was = title; title = ""; say("Cleared the title.") { title = was } },
                        )
                    }
                    SoftField(
                        source, { source = it }, "Chart text",
                        Modifier.fillMaxWidth().heightIn(min = if (wide) 420.dp else 260.dp),
                        textStyle = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 13.sp, lineHeight = 18.sp),
                    ) {
                        FieldActions(
                            "chart text", source.isNotEmpty(),
                            onCopy = { copyText("chart text", source) }, onPaste = paste, onClear = { val was = source; source = ""; say("Cleared the chart text.") { source = was } },
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Tonal(if (source.isBlank()) "Paste" else "Paste over", paste)
                        Tonal("Example") { title = title.ifBlank { "Example chart" }; source = Samples.exampleSource; say("Loaded the example chart.", null) }
                    }
                    Status(source, chart)
                    if (source.isNotBlank() && (chart.warnings.isNotEmpty() || chart.melodyIssues.isNotEmpty() || chart.bars.isEmpty())) {
                        Tonal("Copy a fix-up request for the AI", copyFix)
                    }
                    if (chart.bars.isNotEmpty()) Tonal("Copy a request to make the melody flow", copyFlow)
                    MelodyBanner(chart.melodyIssues, Modifier.fillMaxWidth())
                    if (!wide && chart.bars.isNotEmpty()) {
                        Text("Preview", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                        chart.bars.take(4).forEach { BarView(it, chart.beats) }
                    }
                    // Room to scroll the last lines out from under the floating button.
                    Spacer(Modifier.height(72.dp))
                }
                GlassSave(
                    "Save and view", canSave, haze,
                    Modifier.align(Alignment.BottomCenter).padding(horizontal = 20.dp, vertical = 12.dp).fillMaxWidth().height(52.dp),
                ) { onSave(title, source) }
              }
            }
            if (wide) {
                Row(Modifier.fillMaxSize()) {
                    form(Modifier.weight(1f).widthIn(max = 640.dp).fillMaxHeight())
                    LazyColumn(
                        Modifier.weight(1f).fillMaxHeight().padding(end = 20.dp, top = 8.dp, bottom = 16.dp)
                            .background(MaterialTheme.colorScheme.surfaceContainerLow, RoundedCornerShape(20.dp))
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        item { Text("Live preview", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary) }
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

/** Every word starts with a capital, whatever the keyboard does: "swan lake" -> "Swan Lake". */
internal fun capitalWords(s: String): String {
    val b = StringBuilder(s)
    for (i in b.indices) if (b[i].isLowerCase() && (i == 0 || b[i - 1].isWhitespace())) b.setCharAt(i, b[i].titlecaseChar())
    return b.toString()
}

/** A filled text field with no outline and no underline: a soft rounded surface. */
@Composable
private fun SoftField(
    value: String,
    onChange: (String) -> Unit,
    label: String,
    modifier: Modifier,
    singleLine: Boolean = false,
    textStyle: TextStyle = MaterialTheme.typography.bodyLarge,
    keyboard: androidx.compose.foundation.text.KeyboardOptions = androidx.compose.foundation.text.KeyboardOptions.Default,
    actions: (@Composable () -> Unit)? = null,
) {
    val fill = MaterialTheme.colorScheme.surfaceContainer
    // One line: the buttons sit at the right end. Many lines: in the top-right corner, beside the label.
    if (!singleLine && actions != null) {
        Box(Modifier.fillMaxWidth()) {
            SoftField(value, onChange, label, modifier, singleLine, textStyle, keyboard, null)
            Box(Modifier.align(Alignment.TopEnd).padding(top = 4.dp, end = 4.dp)) { actions() }
        }
        return
    }
    TextField(
        value, onChange, modifier,
        label = { Text(label) },
        trailingIcon = actions,
        singleLine = singleLine,
        keyboardOptions = keyboard,
        textStyle = textStyle,
        shape = FieldShape,
        colors = TextFieldDefaults.colors(
            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            unfocusedContainerColor = fill,
            disabledContainerColor = fill,
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
            disabledIndicatorColor = Color.Transparent,
            errorIndicatorColor = Color.Transparent,
        ),
    )
}

/**
 * Save as frosted glass with a soft tint of the theme colour: the one coloured thing on the screen,
 * as a primary action should be. Faded until there's a chart to save.
 */
@Composable
private fun GlassSave(text: String, enabled: Boolean, haze: dev.chrisbanes.haze.HazeState, modifier: Modifier, onClick: () -> Unit) {
    val pill = RoundedCornerShape(50)
    val cs = MaterialTheme.colorScheme
    val ink = androidx.compose.ui.graphics.lerp(cs.primary, Color.Black, 0.25f)
    Box(
        modifier
            .graphicsLayer { alpha = if (enabled) 1f else 0.5f }
            .shadow(if (enabled) 6.dp else 0.dp, pill, ambientColor = Color.Black.copy(alpha = 0.18f), spotColor = Color.Black.copy(alpha = 0.18f))
            .liquidGlass(haze, pill, carriesText = true, floating = true, sheen = false)
            .clip(pill)
            .background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(cs.primary.copy(alpha = 0.16f), cs.primary.copy(alpha = 0.26f))))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 18.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, style = MaterialTheme.typography.titleSmall, color = ink) }
}

/** Copy, paste and clear, as small icon buttons. Copy and clear only show when there's something there. */
@Composable
private fun FieldActions(what: String, hasText: Boolean, onCopy: () -> Unit, onPaste: () -> Unit, onClear: () -> Unit) {
    val tint = MaterialTheme.colorScheme.onSurfaceVariant
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (hasText) SmallIcon(com.julesmeister.staffless.ui.FieldIcons.Copy, "Copy the $what", tint, onCopy)
        SmallIcon(com.julesmeister.staffless.ui.FieldIcons.Paste, "Paste into the $what", tint, onPaste)
        if (hasText) SmallIcon(Icons.Default.Clear, "Clear the $what", tint, onClear)
    }
}

@Composable
private fun SmallIcon(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, tint: Color, onClick: () -> Unit) {
    IconButton(onClick, Modifier.size(40.dp)) { Icon(icon, label, Modifier.size(19.dp), tint = tint) }
}

@Composable
private fun Tonal(text: String, onClick: () -> Unit) {
    FilledTonalButton(
        onClick,
        shape = RoundedCornerShape(12.dp),
        colors = ButtonDefaults.filledTonalButtonColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) { Text(text) }
}

@Composable
private fun Status(source: String, chart: Chart) {
    val bars = chart.bars.size
    val n = chart.warnings.size
    val (status, dot) = when {
        source.isBlank() -> "Waiting for a chart." to MaterialTheme.colorScheme.outline
        bars == 0 -> "No bars found yet. Each bar line starts with its number, or P for a pickup." to MaterialTheme.colorScheme.error
        n == 0 -> "Found $bars bar${if (bars == 1) "" else "s"} in ${chart.beats} beats. Every bar adds up." to Color(0xFF3E9B6E)
        else -> "Found $bars bar${if (bars == 1) "" else "s"} in ${chart.beats} beats, with $n thing${if (n == 1) "" else "s"} to check." to Color(0xFFD08A2E)
    }
    Column(
        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainerLow, FieldShape).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(10.dp).background(dot, CircleShape))
            Spacer(Modifier.size(10.dp))
            Text(status, style = MaterialTheme.typography.bodyMedium)
        }
        chart.warnings.take(6).forEach {
            Text(it, Modifier.padding(start = 20.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
