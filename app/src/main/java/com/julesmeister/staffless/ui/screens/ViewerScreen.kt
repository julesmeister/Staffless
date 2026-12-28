package com.julesmeister.staffless.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.semantics.selected
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Menu
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import kotlin.math.roundToInt
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.withFrameNanos
import com.julesmeister.staffless.audio.Pitch
import com.julesmeister.staffless.audio.Player
import com.julesmeister.staffless.audio.Tone
import com.julesmeister.staffless.audio.timeline
import com.julesmeister.staffless.audio.tones
import com.julesmeister.staffless.ui.AppMenu
import com.julesmeister.staffless.ui.AppMenuItem
import com.julesmeister.staffless.ui.chart.LocalPlayingSpan
import com.julesmeister.staffless.ui.tuner.TunerSheet
import com.julesmeister.staffless.chart.Chart
import com.julesmeister.staffless.chart.ChartParser
import com.julesmeister.staffless.chart.Explanation
import com.julesmeister.staffless.chart.Kind
import com.julesmeister.staffless.chart.PNote
import com.julesmeister.staffless.chart.Span
import com.julesmeister.staffless.data.Sheet
import com.julesmeister.staffless.ui.chart.BarLabelWidth
import com.julesmeister.staffless.ui.chart.BarView
import com.julesmeister.staffless.ui.chart.BowGlyph
import com.julesmeister.staffless.ui.chart.FermataGlyph
import com.julesmeister.staffless.ui.chart.NotePill
import com.julesmeister.staffless.ui.chart.SlurGlyph
import com.julesmeister.staffless.ui.chart.MelodyBanner
import com.julesmeister.staffless.ui.glass.glassCard
import kotlinx.coroutines.launch
import com.julesmeister.staffless.ui.glass.liquidGlass
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.input.nestedscroll.nestedScroll

/** Gap between bars that share a line. */
private val BarGap = 18.dp

/**
 * How many bars fit on one line: 1 on phones, 2 on tablets in portrait, 4 on wide landscape.
 * Always 1, 2 or 4 so the four-bar phrases of the source stay lined up.
 */
fun barsPerLine(usable: Dp): Int = when {
    usable >= 1240.dp -> 4
    // Landscape with the library open: three bars fit comfortably, more on smaller sizes.
    usable >= 900.dp -> 3
    usable >= 560.dp -> 2
    else -> 1
}

@Composable
fun ViewerScreen(
    sheet: Sheet,
    onBack: (() -> Unit)?,
    onEdit: () -> Unit,
    /** Tablet landscape only: shows or hides the library beside the chart. */
    sidebarOpen: Boolean = true,
    onToggleSidebar: (() -> Unit)? = null,
) {
    val chart = remember(sheet.source) { ChartParser.parse(sheet.source) }
    var showBow by rememberSaveable { mutableStateOf(true) }
    var showSlurs by rememberSaveable { mutableStateOf(true) }
    var showWarnings by rememberSaveable { mutableStateOf(false) }
    var explained by remember { mutableStateOf<Explanation?>(null) }
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val prefs = context.getSharedPreferences("staffless", android.content.Context.MODE_PRIVATE)
    // Phones get every bit of height for the chart: the guide starts closed, margins are narrower,
    // and the floating toolbars slide away while you scroll down.
    val phone = com.julesmeister.staffless.ui.isPhone(androidx.compose.ui.platform.LocalConfiguration.current.smallestScreenWidthDp)
    var guideOpen by remember { mutableStateOf(prefs.getBoolean("guideOpen", !phone)) }
    androidx.activity.compose.BackHandler(enabled = explained != null) { explained = null }

    // Playback: the whole chart through a small violin synth, with the sounding note lit up.
    val player = remember { Player() }
    val tapPlayer = remember { Player() }
    val timeline = remember(chart) { timeline(chart) }
    var bpm by remember { mutableIntStateOf(prefs.getInt("bpm", 72)) }
    var playing by remember { mutableStateOf(false) }
    var startBeat by remember { mutableDoubleStateOf(0.0) }
    var beatNow by remember { mutableDoubleStateOf(0.0) }
    var nowSpan by remember { mutableStateOf<Span?>(null) }
    var tempoMenu by remember { mutableStateOf(false) }
    var showTuner by remember { mutableStateOf(false) }
    val play: (Double) -> Unit = { from ->
        startBeat = from
        player.play(timeline.tones(bpm, from)) { playing = false }
        playing = true
    }
    val stop = { player.stop(); playing = false }
    DisposableEffect(chart) { onDispose { player.stop(); tapPlayer.stop(); playing = false } }
    LaunchedEffect(playing) {
        if (!playing) { nowSpan = null; return@LaunchedEffect }
        while (true) {
            withFrameNanos { }
            val s = player.seconds() ?: continue
            beatNow = startBeat + s * bpm / 60.0
            nowSpan = timeline.spanAt(beatNow)
        }
    }
    val listState = rememberLazyListState()
    val haze = rememberHazeState()
    // Fixed chrome height (status bar + 8 + toolbar 56 + 8 + ruler 30), so content never starts under
    // the glass, even right after a rotation.
    // Status bar, then the top bar (56), the beat ruler (30) and the glass chips (40), with 8 dp gaps.
    val chromeH = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + 150.dp
    val bg = MaterialTheme.colorScheme.background
    val bottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    // Side margins of the sheet, set with the slider in the settings menu.
    var margin by remember { mutableIntStateOf(prefs.getInt("sheetMargin", if (phone) 8 else 16)) }
    // Scrolling down hides the toolbars, scrolling up (or reaching the top) brings them back.
    var chromeWanted by remember { mutableStateOf(true) }
    val hideOnScroll = remember {
        object : androidx.compose.ui.input.nestedscroll.NestedScrollConnection {
            override fun onPreScroll(available: androidx.compose.ui.geometry.Offset, source: androidx.compose.ui.input.nestedscroll.NestedScrollSource): androidx.compose.ui.geometry.Offset {
                if (available.y < -6f) chromeWanted = false else if (available.y > 6f) chromeWanted = true
                return androidx.compose.ui.geometry.Offset.Zero
            }
        }
    }
    var settingsOpen by remember { mutableStateOf(false) }

    BoxWithConstraints(Modifier.fillMaxSize().background(bg)) {
        val usable = (maxWidth - (margin * 2).dp).coerceAtLeast(240.dp)
        val perLine = barsPerLine(usable)
        val contentWidth = if (perLine == 1) minOf(usable, 720.dp) else usable
        val lines = remember(chart, perLine) { chart.bars.chunked(perLine) }
        // One finger-number size for the whole chart: the largest every note can take at this width.
        val metrics = com.julesmeister.staffless.ui.chart.rememberGlyphMetrics()
        val density = androidx.compose.ui.platform.LocalDensity.current
        val barWidth = (contentWidth - BarGap * (perLine - 1)) / perLine - BarLabelWidth
        val fingerSp = remember(chart, barWidth, metrics) {
            com.julesmeister.staffless.ui.chart.chartFingerSp(chart.bars, barWidth, metrics, false, density)
        }

        // Follow the music: keep the sounding line in view, with the line before it above.
        val header = 1 + (if (chart.melodyIssues.isNotEmpty()) 1 else 0) + (if (chart.warnings.isNotEmpty()) 1 else 0)
        val barOf = remember(chart) {
            java.util.IdentityHashMap<Span, Int>().apply { chart.bars.forEachIndexed { i, b -> b.spans.forEach { put(it, i) } } }
        }
        val nowLine = nowSpan?.let { barOf[it] }?.let { it / perLine }
        LaunchedEffect(nowLine) {
            val line = nowLine ?: return@LaunchedEffect
            val info = listState.layoutInfo
            val item = info.visibleItemsInfo.firstOrNull { it.index == header + line }
            val low = info.viewportEndOffset - (info.viewportEndOffset - info.viewportStartOffset) / 4
            if (item == null || item.offset + item.size > low) {
                listState.animateScrollToItem(header + maxOf(0, line - 1))
            }
        }

        CompositionLocalProvider(LocalPlayingSpan provides nowSpan) {
        LazyColumn(
            // The chart is the haze source, so it must be opaque.
            Modifier.fillMaxSize().background(bg).hazeSource(haze)
                .then(if (phone) Modifier.nestedScroll(hideOnScroll) else Modifier),
            state = listState,
            // Extra room at the bottom so the explanation card never hides the last bars.
            contentPadding = PaddingValues(top = chromeH + 12.dp, bottom = bottomInset + 220.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            item {
                ChartGuide(
                    chart, wide = contentWidth >= 640.dp, open = guideOpen, onToggle = {},
                    modifier = Modifier.width(contentWidth).padding(bottom = 8.dp),
                )
            }
            if (chart.melodyIssues.isNotEmpty()) item { MelodyBanner(chart.melodyIssues, Modifier.width(contentWidth).padding(bottom = 12.dp)) }
            if (chart.warnings.isNotEmpty()) item {
                Column(
                    Modifier.width(contentWidth).padding(bottom = 12.dp)
                        .background(MaterialTheme.colorScheme.primaryContainer, MaterialTheme.shapes.medium)
                        .clickable { showWarnings = !showWarnings }
                        .padding(14.dp),
                ) {
                    val n = chart.warnings.size
                    Text(
                        (if (showWarnings) "Hide" else "Show") + " $n thing${if (n == 1) "" else "s"} to double-check",
                        style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                    if (showWarnings) chart.warnings.forEach {
                        Text("• $it", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.padding(top = 4.dp))
                    }
                }
            }
            itemsIndexed(lines) { i, line ->
                // Extra air at each four-bar phrase, like the blank line in the source text.
                val gap = if (i > 0 && (i * perLine) % (if (perLine == 3) 12 else 4) == 0) 18.dp else 6.dp
                Column(Modifier.width(contentWidth).padding(top = gap)) {
                    line.flatMap { it.before }.forEach {
                        Text(
                            it, style = MaterialTheme.typography.bodyMedium.copy(fontStyle = FontStyle.Italic),
                            color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(start = BarLabelWidth, bottom = 2.dp),
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(BarGap)) {
                        line.forEach {
                            BarView(
                                it, chart.beats, Modifier.weight(1f), showBow = showBow, showSlurs = showSlurs, fingerSp = fingerSp,
                                onExplain = { e ->
                                    explained = e
                                    // Hear the tapped note (not while the whole chart is playing).
                                    val midi = e.span?.takeIf { s -> s.kind == Kind.NOTE }?.note?.let(Pitch::midi)
                                    if (midi != null && !playing) tapPlayer.play(listOf(Tone(0.0, 0.9, Pitch.hz(midi))))
                                },
                            )
                        }
                        repeat(perLine - line.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
        }

        // Floating glass chrome: toolbar plus a beat ruler that lines up with the bar columns.
        val atTop by remember { androidx.compose.runtime.derivedStateOf { listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset < 60 } }
        val chromeShown = !phone || chromeWanted || atTop || playing
        val chromeY by androidx.compose.animation.core.animateDpAsState(if (chromeShown) 0.dp else -(chromeH + 16.dp), label = "chrome")
        Column(
            Modifier.align(Alignment.TopCenter)
                .offset { androidx.compose.ui.unit.IntOffset(0, chromeY.roundToPx()) }
                .statusBarsPadding().padding(top = 8.dp)
                .width(contentWidth),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                Modifier.fillMaxWidth().height(56.dp).liquidGlass(haze, floating = true, sheen = false).padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                when {
                    onBack != null -> IconButton(onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
                    onToggleSidebar != null -> IconButton(onToggleSidebar) {
                        Icon(Icons.Default.Menu, if (sidebarOpen) "Hide library" else "Show library")
                    }
                    else -> Spacer(Modifier.width(14.dp))
                }
                Text(
                    sheet.title, Modifier.weight(1f).semantics { heading() },
                    style = MaterialTheme.typography.titleLarge, maxLines = 1,
                )
                com.julesmeister.staffless.ui.SizeButton()
                Box {
                    IconButton({ settingsOpen = true }) { Icon(Icons.Default.Settings, "Chart settings") }
                    AppMenu(settingsOpen, { settingsOpen = false }) {
                        Column(Modifier.width(300.dp).padding(horizontal = 14.dp, vertical = 10.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("Sheet margins", Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                                Text(if (margin == 0) "None" else "$margin dp", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            // Steps of 8 dp: each change re-fits the chart once, so a few clean stops beat a smooth drag.
                            androidx.compose.material3.Slider(
                                value = margin.toFloat(),
                                onValueChange = { margin = (it / 8f).roundToInt() * 8 },
                                onValueChangeFinished = { prefs.edit().putInt("sheetMargin", margin).apply() },
                                valueRange = 0f..160f, steps = 19,
                            )
                            Row {
                                Text("Wider sheet", Modifier.weight(1f), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text("More space at the sides", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        // Send the chart back to the AI: as it is, or with what needs fixing.
                        val clipboard = androidx.compose.ui.platform.LocalClipboard.current
                        val copy: (String, String) -> Unit = { label, text ->
                            settingsOpen = false
                            scope.launch {
                                clipboard.setClipEntry(androidx.compose.ui.platform.ClipEntry(android.content.ClipData.newPlainText(label, text)))
                                if (android.os.Build.VERSION.SDK_INT < 33) android.widget.Toast.makeText(context, "$label copied.", android.widget.Toast.LENGTH_SHORT).show()
                            }
                        }
                        androidx.compose.material3.DropdownMenuItem(
                            text = { Text("Copy chart text") },
                            onClick = { copy("Chart text", sheet.source) },
                        )
                        androidx.compose.material3.DropdownMenuItem(
                            text = { Text("Copy a request to make the melody flow") },
                            onClick = { copy("Melody request", com.julesmeister.staffless.chart.Flow.request(sheet.source, chart)) },
                        )
                        if (chart.warnings.isNotEmpty() || chart.melodyIssues.isNotEmpty()) {
                            androidx.compose.material3.DropdownMenuItem(
                                text = { Text("Copy a fix-up request for the AI") },
                                onClick = { copy("Fix-up request", com.julesmeister.staffless.chart.ChartText.fixRequest(sheet.source, chart)) },
                            )
                        }
                    }
                }
                IconButton(onEdit) { Icon(Icons.Default.Edit, "Edit chart text") }
            }
            Row(
                Modifier.fillMaxWidth().height(30.dp).liquidGlass(haze, RoundedCornerShape(15.dp), floating = true, sheen = false),
                horizontalArrangement = Arrangement.spacedBy(BarGap),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                repeat(perLine) {
                    Row(Modifier.weight(1f)) {
                        Spacer(Modifier.width(BarLabelWidth))
                        for (b in 1..chart.beats) {
                            Text(
                                b.toString(), Modifier.weight(1f), textAlign = TextAlign.Center,
                                style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
            // Playback and view toggles: each a small glass pill floating under the ruler, blurring the chart.
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                GlassChip(haze, playing, if (playing) "Stop" else "Play", { if (playing) stop() else play(0.0) }, leading = {
                    if (playing) Box(Modifier.size(18.dp), contentAlignment = Alignment.Center) {
                        Box(Modifier.size(11.dp).background(androidx.compose.material3.LocalContentColor.current, RoundedCornerShape(2.dp)))
                    } else Icon(Icons.Default.PlayArrow, null, Modifier.size(18.dp))
                })
                Box {
                    GlassChip(haze, false, "$bpm bpm", { tempoMenu = true }, trailing = {
                        Icon(Icons.Default.KeyboardArrowDown, "Choose speed", Modifier.size(18.dp))
                    })
                    AppMenu(tempoMenu, { tempoMenu = false }) {
                        listOf(48 to "Very slow", 60 to "Slow", 72 to "Easy", 84 to "Steady", 96 to "Moving", 112 to "Lively").forEach { (b, name) ->
                            AppMenuItem("$b bpm · $name", {
                                tempoMenu = false
                                bpm = b
                                prefs.edit().putInt("bpm", b).apply()
                                // Carry on from the same spot at the new speed.
                                if (playing) { val at = beatNow; player.stop(); play(at) }
                            }, selected = b == bpm)
                        }
                    }
                }
                GlassChip(haze, false, "Tuner", { showTuner = true })
                Spacer(Modifier.width(4.dp))
                GlassChip(haze, guideOpen, "Guide", { guideOpen = !guideOpen; prefs.edit().putBoolean("guideOpen", guideOpen).apply() }, trailing = {
                    Icon(
                        Icons.Default.KeyboardArrowDown, if (guideOpen) "Hide guide" else "Show guide",
                        Modifier.size(18.dp).rotate(if (guideOpen) 180f else 0f),
                    )
                })
                GlassChip(haze, showBow, "Bow marks", { showBow = !showBow })
                GlassChip(haze, showSlurs, "Slurs", { showSlurs = !showSlurs })
            }
        }

        // Explanation card: glass, floating over the chart, so the tapped bar stays in view above it.
        // Notes open the fingerboard plate instead; this card is for rests, pauses and the pickup.
        val noteTapped = explained?.span?.kind == Kind.NOTE
        androidx.compose.animation.AnimatedVisibility(
            visible = explained != null && !noteTapped,
            modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(16.dp),
            enter = androidx.compose.animation.fadeIn() + androidx.compose.animation.slideInVertically { it / 3 },
            exit = androidx.compose.animation.fadeOut() + androidx.compose.animation.slideOutVertically { it / 3 },
        ) {
            val last = remember { mutableStateOf<Explanation?>(null) }
            explained?.let { last.value = it }
            last.value?.let { e -> ExplainCard(e, haze, Modifier.width(minOf(contentWidth, 560.dp))) { explained = null } }
        }
    }
    // A tapped note opens the fingerboard as frosted glass: in the window-wide overlay when there is one
    // (above the floating library), otherwise over the chart here.
    val noteTap = explained?.takeIf { it.span?.kind == Kind.NOTE }
    val overlay = com.julesmeister.staffless.ui.LocalOverlayHost.current
    val fingerboard: (@Composable (dev.chrisbanes.haze.HazeState) -> Unit)? = noteTap?.let { e ->
        { h ->
            com.julesmeister.staffless.ui.violin.FingerboardDialog(
                e, h,
                onHear = {
                    e.span?.note?.let(Pitch::midi)?.let { m -> if (!playing) tapPlayer.play(listOf(Tone(0.0, 1.2, Pitch.hz(m)))) }
                },
                onDismiss = { explained = null },
            )
        }
    }
    if (overlay != null) {
        DisposableEffect(noteTap) {
            overlay.content = fingerboard
            onDispose { if (overlay.content === fingerboard) overlay.content = null }
        }
    } else fingerboard?.invoke(haze)
    if (showTuner) {
        LaunchedEffect(Unit) { stop() }
        TunerSheet { showTuner = false }
    }
}

/**
 * A toggle or action as a small glass pill floating over the chart: it blurs what scrolls under it,
 * with a soft lift. When on, a soft tint of the secondary colour fills the glass.
 */
@Composable
private fun GlassChip(
    haze: dev.chrisbanes.haze.HazeState,
    selected: Boolean,
    label: String,
    onClick: () -> Unit,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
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
                .clickable(onClick = onClick)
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

/** The tapped symbol: its own pill, a title and summary, then short labelled facts. */
@Composable
private fun ExplainCard(e: Explanation, haze: dev.chrisbanes.haze.HazeState, modifier: Modifier, onClose: () -> Unit) {
    Column(modifier.liquidGlass(haze, RoundedCornerShape(28.dp), floating = true, sheen = false).padding(20.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SymbolSample(e.span, Modifier.size(width = 76.dp, height = 48.dp))
            Column(Modifier.weight(1f).padding(start = 16.dp)) {
                Text(e.title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
                Text(e.summary, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            IconButton(onClose) { Icon(Icons.Default.Close, "Close") }
        }
        if (e.facts.isNotEmpty()) {
            Column(Modifier.padding(top = 18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                e.facts.forEach { f ->
                    Row {
                        Text(
                            f.label, Modifier.width(96.dp),
                            style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(f.value, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
        }
    }
}

/** What the chart shows for [span], drawn the same way, for cards and the key. */
@Composable
private fun SymbolSample(span: Span?, modifier: Modifier) {
    val ink = MaterialTheme.colorScheme.onSurface
    when (span?.kind) {
        Kind.NOTE -> NotePill(span, modifier)
        Kind.FERMATA -> Box(modifier.background(MaterialTheme.colorScheme.surfaceContainerHigh, RoundedCornerShape(18.dp)), contentAlignment = Alignment.Center) { FermataGlyph(ink, 22.dp) }
        Kind.REST -> Box(modifier, contentAlignment = Alignment.Center) {
            Box(Modifier.size(width = 16.dp, height = 5.dp).background(MaterialTheme.colorScheme.outline.copy(alpha = 0.55f), RoundedCornerShape(50)))
        }
        else -> Box(modifier.background(MaterialTheme.colorScheme.secondaryContainer, RoundedCornerShape(50)), contentAlignment = Alignment.Center) {
            Text("P", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSecondaryContainer)
        }
    }
}

/**
 * The card above the chart: the AI's finger notes for this piece, and a key that uses the
 * chart's own pills and marks. Side by side on wide screens, stacked on phones.
 */
@Composable
private fun ChartGuide(chart: Chart, wide: Boolean, open: Boolean, onToggle: () -> Unit, modifier: Modifier) {
    val section: @Composable (String, Modifier, @Composable () -> Unit) -> Unit = { title, m, body ->
        Column(m, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
            body()
        }
    }
    val notes: @Composable (Modifier) -> Unit = { m ->
        section("Fingers in this piece", m) {
            FingerMap(chart)
            if (chart.intro.isNotEmpty()) Column(
                Modifier.fillMaxWidth().padding(top = 4.dp).clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.6f)).padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text("From the chart", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                chart.intro.forEach { line ->
                    val n = introNote(line)
                    when {
                        n.note != null -> KeyRow({ NotePill(Span(Kind.NOTE, 1f, n.note), Modifier.size(width = 56.dp, height = 40.dp)) }, n.text)
                        n.label != null -> Row(verticalAlignment = Alignment.Top) {
                            Text(
                                n.label, Modifier.width(92.dp).padding(top = 1.dp),
                                style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2,
                            )
                            Text(n.text, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                        }
                        // A plain sentence reads best as a sentence: no bullet, no empty column.
                        else -> Text(n.text, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
    }
    val key: @Composable (Modifier) -> Unit = { m ->
        section("How to read", m) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf('G', 'D', 'A', 'E').forEach { c ->
                        NotePill(Span(Kind.NOTE, 1f, PNote(c, 1, null)), Modifier.size(width = 56.dp, height = 40.dp))
                    }
                }
                KeyRow({ NotePill(Span(Kind.NOTE, 1f, PNote('A', 0, null)), Modifier.size(width = 56.dp, height = 40.dp)) }, "Light pill: open string, no finger")
                KeyRow({ NotePill(Span(Kind.NOTE, 1f, PNote('A', 2, 'L')), Modifier.size(width = 56.dp, height = 40.dp)) }, "Line under the number: low finger. Over it: high")
                KeyRow({ NotePill(Span(Kind.NOTE, 1f, PNote('A', 2, null)), Modifier.size(width = 56.dp, height = 40.dp)) }, "Orange ♯ tile on the corner: a sharp, like C♯ here")
                KeyRow({ Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { BowGlyph(true, MaterialTheme.colorScheme.onSurface); BowGlyph(false, MaterialTheme.colorScheme.onSurface) } }, "Bow down, bow up")
                KeyRow({ SlurGlyph(MaterialTheme.colorScheme.primary) }, "Bracket: play in one bow")
                Text(
                    "Longer pills last longer. Tap any note or mark for details.",
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
    // The toggle lives in the chip row; this is only the body, shown while the Guide chip is on.
    androidx.compose.animation.AnimatedVisibility(open, modifier) {
    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp).glassCard(RoundedCornerShape(24.dp), false).clip(RoundedCornerShape(24.dp))) {
        run {
            val body = Modifier.padding(20.dp)
            if (wide && chart.intro.isNotEmpty()) {
                Row(body, horizontalArrangement = Arrangement.spacedBy(32.dp)) {
                    notes(Modifier.weight(1f)); key(Modifier.weight(1f))
                }
            } else {
                Column(body, verticalArrangement = Arrangement.spacedBy(24.dp)) {
                    if (chart.intro.isNotEmpty()) notes(Modifier)
                    key(Modifier)
                }
            }
        }
    }
}
}

/**
 * Every finger the piece uses, as a grid: one row per string (open string first), one column per finger,
 * each cell the pill as the chart draws it with the note it makes. Fingers the piece never uses stay empty.
 */
@Composable
private fun FingerMap(chart: Chart) {
    // (string, finger) -> the shift the chart uses most for it.
    val used = remember(chart) {
        chart.bars.flatMap { it.spans }.mapNotNull { it.note }
            .groupBy { it.string to it.finger }
            .mapValues { (_, ns) -> ns.groupingBy { it.shift }.eachCount().maxBy { it.value }.key }
    }
    val strings = listOf('G', 'D', 'A', 'E').filter { s -> used.keys.any { it.first == s } }
    val cellW = 56.dp
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Open", Modifier.width(cellW), textAlign = TextAlign.Center, style = MaterialTheme.typography.labelMedium, color = muted)
            listOf("1st", "2nd", "3rd", "4th").forEach {
                Text(it, Modifier.width(cellW), textAlign = TextAlign.Center, style = MaterialTheme.typography.labelMedium, color = muted)
            }
        }
        strings.forEach { s ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                (0..4).forEach { f ->
                    Column(Modifier.width(cellW), horizontalAlignment = Alignment.CenterHorizontally) {
                        val has = (s to f) in used || f == 0
                        if (has) {
                            val n = PNote(s, f, used[s to f])
                            NotePill(Span(Kind.NOTE, 1f, n), Modifier.size(width = cellW, height = 40.dp))
                            Text(
                                com.julesmeister.staffless.audio.Pitch.spell(n) ?: "",
                                style = MaterialTheme.typography.labelMedium, color = muted, modifier = Modifier.padding(top = 2.dp),
                            )
                        } else {
                            // Not used in this piece: a quiet empty slot keeps the columns lined up.
                            Box(Modifier.size(width = cellW, height = 40.dp).padding(3.dp).background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.5f), RoundedCornerShape(50)))
                            Text("", style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(top = 2.dp))
                        }
                    }
                }
            }
        }
        Text(
            "Letter under each pill: the note it plays. Empty: not used in this piece.",
            style = MaterialTheme.typography.bodySmall, color = muted, modifier = Modifier.padding(top = 2.dp),
        )
    }
}

private data class IntroNote(val label: String?, val note: PNote?, val text: String)

/**
 * Splits one of the AI's finger notes into a left-hand cue and its text:
 * "Fingers: 1 and 2 are low" -> label "Fingers"; "A2 is high in bar 2" -> an A2 pill and "High in bar 2".
 */
private fun introNote(line: String): IntroNote {
    val t = line.trim().removePrefix("-").removePrefix("•").trim()
    Regex("""^([GDAE])([0-4])([LH])?\b[\s:,-]*(?:is |are )?(.*)$""").find(t)?.let { m ->
        val rest = m.groupValues[4].replaceFirstChar { it.uppercase() }
        return IntroNote(null, PNote(m.groupValues[1][0], m.groupValues[2].toInt(), m.groupValues[3].firstOrNull()), rest.ifBlank { t })
    }
    Regex("""^([^:]{1,14}):\s*(.+)$""").find(t)?.let { m ->
        return IntroNote(m.groupValues[1].trim(), null, m.groupValues[2].replaceFirstChar { it.uppercase() })
    }
    return IntroNote(null, null, t)
}

@Composable
private fun KeyRow(sample: @Composable () -> Unit, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(92.dp), contentAlignment = Alignment.CenterStart) { sample() }
        Text(text, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
    }
}
