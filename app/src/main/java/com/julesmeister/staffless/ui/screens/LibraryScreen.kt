package com.julesmeister.staffless.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.ui.draw.rotate
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.height
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.selected
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.julesmeister.staffless.chart.ChartParser
import com.julesmeister.staffless.chart.Part
import com.julesmeister.staffless.data.Sheet
import com.julesmeister.staffless.ui.chart.BarView
import com.julesmeister.staffless.ui.glass.liquidGlass
import com.julesmeister.staffless.ui.glass.glassCard
import com.julesmeister.staffless.ui.glass.glassSheen
import androidx.compose.ui.draw.shadow
import androidx.compose.material.icons.filled.Check
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.ui.graphics.luminance
import com.julesmeister.staffless.ui.theme.Wordmark
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState

private enum class Sort(val label: String) { Recent("Recent"), Title("A–Z") }

/** A flat, borderless search box: a soft fill, a search glyph, and a clear button once there's text. */
@Composable
private fun SearchField(value: String, onChange: (String) -> Unit) {
    val cs = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().height(44.dp).clip(RoundedCornerShape(12.dp)).background(cs.surfaceContainer).padding(start = 14.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Default.Search, null, Modifier.size(20.dp), tint = cs.onSurfaceVariant)
        Box(Modifier.weight(1f).padding(start = 10.dp), contentAlignment = Alignment.CenterStart) {
            if (value.isEmpty()) Text("Search charts", style = MaterialTheme.typography.bodyLarge, color = cs.onSurfaceVariant)
            androidx.compose.foundation.text.BasicTextField(
                value, onChange, singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = cs.onSurface),
                cursorBrush = androidx.compose.ui.graphics.SolidColor(cs.primary),
                modifier = Modifier.fillMaxWidth().semantics { contentDescription = "Search charts" },
            )
        }
        if (value.isNotEmpty()) IconButton({ onChange("") }, Modifier.size(36.dp)) {
            Icon(Icons.Default.Close, "Clear search", Modifier.size(18.dp), tint = cs.onSurfaceVariant)
        }
    }
}

/**
 * Recent / A–Z as a small glass switch: a see-through frosted track, and the current one on a frosted
 * white pill with a soft lift and the same light sheen as the + button.
 */
@Composable
private fun SortToggle(sort: Sort, onPick: (Sort) -> Unit) {
    val cs = MaterialTheme.colorScheme
    val white = androidx.compose.ui.graphics.Color.White
    val dark = cs.background.luminance() < 0.5f
    val track = RoundedCornerShape(50)
    val pill = RoundedCornerShape(50)
    Row(
        Modifier.clip(track)
            .background(if (dark) white.copy(alpha = 0.08f) else white.copy(alpha = 0.35f))
            .padding(3.dp).selectableGroup(),
    ) {
        Sort.entries.forEach { s ->
            val on = s == sort
            val frost = if (dark) {
                androidx.compose.ui.graphics.Brush.verticalGradient(listOf(white.copy(alpha = 0.22f), white.copy(alpha = 0.12f)))
            } else {
                androidx.compose.ui.graphics.Brush.verticalGradient(listOf(white.copy(alpha = 0.95f), white.copy(alpha = 0.7f)))
            }
            Text(
                s.label,
                style = MaterialTheme.typography.labelLarge,
                color = if (on) cs.onSurface else cs.onSurfaceVariant,
                modifier = Modifier
                    .then(
                        if (on) Modifier
                            .shadow(4.dp, pill, ambientColor = androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.18f), spotColor = androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.18f))
                            .background(frost, pill)
                            .glassSheen(pill)
                        else Modifier,
                    )
                    .clip(pill)
                    .selectable(on, role = Role.Tab) { onPick(s) }
                    .padding(horizontal = 14.dp, vertical = 6.dp),
            )
        }
    }
}

/**
 * The sheet library. On phones and tablets in portrait it fills the screen as a grid; on wide
 * landscape it is the narrow list pane ([pane] = true) beside the open chart, with [selectedId] marked.
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    sheets: List<Sheet>,
    onOpen: (String) -> Unit,
    onImport: () -> Unit,
    onCopyPrompt: (Part) -> Unit,
    onPasteChart: () -> Unit,
    onDelete: (String) -> Unit,
    pane: Boolean = false,
    selectedId: String? = null,
    /** Floating panel only: hides the panel (the chart's own ☰ is underneath it). */
    onClose: (() -> Unit)? = null,
) {
    var toDelete by remember { mutableStateOf<Sheet?>(null) }
    var choosingPart by remember { mutableStateOf(false) }
    val prefs = androidx.compose.ui.platform.LocalContext.current.getSharedPreferences("staffless", android.content.Context.MODE_PRIVATE)
    var query by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }
    var sort by remember { mutableStateOf(runCatching { Sort.valueOf(prefs.getString("librarySort", null) ?: "") }.getOrDefault(Sort.Recent)) }
    val shown = remember(sheets, query, sort) {
        val words = query.trim().lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }
        sheets.filter { s -> words.all { s.title.lowercase().contains(it) } }
            .let { l -> if (sort == Sort.Recent) l.sortedByDescending { it.updatedAt } else l.sortedBy { it.title.lowercase() } }
    }
    val haze = rememberHazeState()
    // In the floating panel the glass is the background, so the list itself is see-through.
    val bg = if (pane) androidx.compose.ui.graphics.Color.Transparent else MaterialTheme.colorScheme.background
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bottom = if (pane) 0.dp else WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    val scroll = if (pane) androidx.compose.material3.TopAppBarDefaults.pinnedScrollBehavior()
        else androidx.compose.material3.TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val barColors = androidx.compose.material3.TopAppBarDefaults.topAppBarColors(
        containerColor = bg, scrolledContainerColor = if (pane) bg else MaterialTheme.colorScheme.surfaceContainer,
    )
    val title: @Composable () -> Unit = {
        Row(verticalAlignment = Alignment.CenterVertically) {
            StringBeads(Modifier.padding(end = 14.dp))
            Text("Staffless", modifier = Modifier.semantics { heading() })
        }
    }
    androidx.compose.material3.Scaffold(
        modifier = Modifier.fillMaxSize().nestedScroll(scroll.nestedScrollConnection),
        containerColor = bg,
        // The floating panel already sits inside the system bars.
        contentWindowInsets = if (pane) WindowInsets(0) else androidx.compose.material3.ScaffoldDefaults.contentWindowInsets,
        topBar = {
            val actions: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit = {
                com.julesmeister.staffless.ui.tuner.TunerButton()
                com.julesmeister.staffless.ui.SizeButton()
            }
            if (pane) androidx.compose.material3.TopAppBar(
                title, actions = actions, colors = barColors, scrollBehavior = scroll,
                windowInsets = WindowInsets(0),
                navigationIcon = {
                    if (onClose != null) IconButton(onClose) { Icon(Icons.Default.Menu, "Hide library") }
                },
            )
            else androidx.compose.material3.LargeTopAppBar(title, actions = actions, colors = barColors, scrollBehavior = scroll)
        },
    ) { inner ->
    Box(Modifier.fillMaxSize()) {
        LazyVerticalGrid(
            columns = if (pane) GridCells.Fixed(1) else GridCells.Adaptive(300.dp),
            modifier = Modifier.fillMaxSize().background(bg).hazeSource(haze),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = inner.calculateTopPadding() + 4.dp, bottom = bottom + 104.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (sheets.size >= 2) {
                item(span = { GridItemSpan(maxLineSpan) }) { SearchField(query, { query = it }) }
            }
            item(span = { GridItemSpan(maxLineSpan) }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        when {
                            sheets.isEmpty() -> "No charts yet"
                            query.isNotBlank() -> "${shown.size} of ${sheets.size}"
                            sheets.size == 1 -> "1 chart"
                            else -> "${sheets.size} charts"
                        },
                        style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f).padding(start = 4.dp),
                    )
                    if (sheets.size >= 2) SortToggle(sort) { sort = it; prefs.edit().putString("librarySort", it.name).apply() }
                }
            }
            if (query.isNotBlank() && shown.isEmpty()) item(span = { GridItemSpan(maxLineSpan) }) {
                Text(
                    "No charts match \u201c${query.trim()}\u201d",
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 4.dp, top = 8.dp),
                )
            }
            items(shown, key = { it.id }) { sheet ->
                SheetCard(sheet, selected = sheet.id == selectedId, onOpen = { onOpen(sheet.id) }, onDelete = { toDelete = sheet })
            }
            // While the library is small, show how a chart gets in.
            if (sheets.size <= 3 && !pane) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    HowItWorks(onCopy = { choosingPart = true }, onPaste = onPasteChart, modifier = Modifier.padding(top = 12.dp))
                }
            }
        }

        GlassFabMenu(
            haze = haze,
            onCopyPrompt = { choosingPart = true },
            onPasteChart = onPasteChart,
            onWrite = { onImport() },
            modifier = Modifier.align(Alignment.BottomEnd)
                .navigationBarsPadding().padding(20.dp),
        )
    }
    }

    if (choosingPart) PartDialog(onDismiss = { choosingPart = false }, onCopy = { choosingPart = false; onCopyPrompt(it) })

    toDelete?.let { s ->
        AlertDialog(
            onDismissRequest = { toDelete = null },
        containerColor = com.julesmeister.staffless.ui.dialogColor(),
        tonalElevation = 0.dp,
        shape = RoundedCornerShape(24.dp),
            title = { Text("Delete \"${s.title}\"?") },
            text = { Text("The chart text will be removed from this device.") },
            confirmButton = { TextButton({ onDelete(s.id); toDelete = null }) { Text("Delete") } },
            dismissButton = { TextButton({ toDelete = null }) { Text("Keep it") } },
        )
    }
}

@Composable
private fun SheetCard(sheet: Sheet, selected: Boolean, onOpen: () -> Unit, onDelete: () -> Unit) {
    val chart = remember(sheet.source) { ChartParser.parse(sheet.source) }
    var menu by remember { mutableStateOf(false) }
    val cs = MaterialTheme.colorScheme
    // Slight corners only; frosted glass, with the open chart tinted.
    val shape = RoundedCornerShape(8.dp)
    Box(
        Modifier.fillMaxWidth()
            .glassCard(shape, selected)
            .clip(shape)
            .clickable(role = Role.Button, onClick = onOpen)
            .semantics { this.selected = selected },
    ) {
        val bars = chart.bars.count { !it.pickup }
        val now = System.currentTimeMillis()
        val edited = if (now - sheet.updatedAt < 60_000) "just now"
            else android.text.format.DateUtils.getRelativeTimeSpanString(sheet.updatedAt, now, android.text.format.DateUtils.MINUTE_IN_MILLIS)
        val issues = chart.warnings.size + chart.melodyIssues.size
        // Brown text on the open chart's orange card, the usual greys elsewhere.
        val ink = if (selected) com.julesmeister.staffless.ui.glass.WarmInk else cs.onSurface
        val muted = if (selected) com.julesmeister.staffless.ui.glass.WarmInk.copy(alpha = 0.85f) else cs.onSurfaceVariant
        Column(
            Modifier.fillMaxWidth()
                .padding(start = 16.dp, end = 4.dp, top = 6.dp, bottom = 14.dp),
        ) {
            // Title row: name on the left, the menu lined up with it.
            Row(verticalAlignment = Alignment.CenterVertically) {
              Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    sheet.title, Modifier.weight(1f, fill = false).padding(top = 6.dp), color = ink,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold),
                    maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                )
                // Things to double-check: just the count, white on a clear red, in a small rounded box after the title.
                if (issues > 0) {
                    val label = "$issues thing${if (issues == 1) "" else "s"} to check"
                    Box(
                        Modifier.padding(start = 8.dp, top = 6.dp).heightIn(min = 20.dp).widthIn(min = 20.dp)
                            .background(Brush.verticalGradient(listOf(androidx.compose.ui.graphics.Color(0xFFE5484D), androidx.compose.ui.graphics.Color(0xFFC92A33))), RoundedCornerShape(6.dp))
                            .padding(horizontal = 6.dp)
                            .semantics(mergeDescendants = true) { contentDescription = label },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            "$issues", style = MaterialTheme.typography.labelMedium,
                            fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, color = androidx.compose.ui.graphics.Color.White,
                        )
                    }
                }
              }
                Box {
                    IconButton({ menu = true }) { Icon(Icons.Default.MoreVert, "More for ${sheet.title}", tint = muted) }
                    com.julesmeister.staffless.ui.AppMenu(menu, { menu = false }) {
                        com.julesmeister.staffless.ui.AppMenuItem("Delete", { menu = false; onDelete() }, icon = Icons.Default.Delete, destructive = true)
                    }
                }
            }
            // Details as small chips, each in a soft string colour: bars, time signature, then when it was edited.
            Row(Modifier.padding(top = 4.dp, end = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                InfoChip("$bars bar${if (bars == 1) "" else "s"}", com.julesmeister.staffless.ui.chart.stringColor('E'), selected)
                InfoChip("${chart.beats}/4", com.julesmeister.staffless.ui.chart.stringColor('A'), selected)
                Spacer(Modifier.weight(1f))
                InfoChip(edited.toString(), com.julesmeister.staffless.ui.chart.stringColor('D'), selected)
            }
            // The whole tune at a glance: one stripe per note, coloured by string, as long as it lasts.
            MelodyRibbon(chart, Modifier.padding(top = 12.dp, end = 12.dp))
        }
    }
}


/**
 * The FAB: a glass button that opens into the three ways a chart gets in.
 * 1. Copy the prompt for the AI that reads the sheet photo. 2. Paste that AI's answer. 3. Type it by hand.
 */
@Composable
private fun GlassFabMenu(
    haze: dev.chrisbanes.haze.HazeState,
    onCopyPrompt: () -> Unit,
    onPasteChart: () -> Unit,
    onWrite: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var open by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    val turn by androidx.compose.animation.core.animateFloatAsState(if (open) 45f else 0f, label = "fab-turn")
    Column(modifier, horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        androidx.compose.animation.AnimatedVisibility(
            visible = open,
            enter = androidx.compose.animation.fadeIn() + androidx.compose.animation.expandVertically(expandFrom = Alignment.Bottom),
            exit = androidx.compose.animation.fadeOut() + androidx.compose.animation.shrinkVertically(shrinkTowards = Alignment.Bottom),
        ) {
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                FabAction(haze, "Copy AI prompt", "Step 1: give it to the AI with your sheet photo") { open = false; onCopyPrompt() }
                FabAction(haze, "Paste chart", "Step 2: paste the AI's answer here") { open = false; onPasteChart() }
                FabAction(haze, "Write by hand", null) { open = false; onWrite() }
            }
        }
        // Clear frosted glass with the accent on the glyph: a tinted ball read as plastic, not glass.
        val fab = androidx.compose.foundation.shape.CircleShape
        Box(
            Modifier.size(60.dp)
                .liquidGlass(haze, androidx.compose.foundation.shape.RoundedCornerShape(50), carriesText = false, floating = true)
                .clip(fab)
                .clickable(role = Role.Button, onClickLabel = if (open) "Close menu" else "Add a chart") { open = !open },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Default.Add, if (open) "Close menu" else "Add a chart",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(28.dp).rotate(turn),
            )
        }
    }
}

@Composable
private fun FabAction(haze: dev.chrisbanes.haze.HazeState, title: String, hint: String?, onClick: () -> Unit) {
    Column(
        Modifier.liquidGlass(haze, androidx.compose.foundation.shape.RoundedCornerShape(22.dp), floating = true)
            .clip(androidx.compose.foundation.shape.RoundedCornerShape(22.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.End,
    ) {
        Text(title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
        if (hint != null) Text(hint, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/**
 * Asks what to capture before copying the prompt. Melody is preselected: it's what this app is for.
 * With the in-window overlay (tablet), it's a frosted panel with glass option cards; otherwise a plain dialog.
 */
@Composable
private fun PartDialog(onDismiss: () -> Unit, onCopy: (Part) -> Unit) {
    var part by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(Part.Melody) }
    val overlay = com.julesmeister.staffless.ui.LocalOverlayHost.current
    if (overlay != null) {
        val dismiss = androidx.compose.runtime.rememberUpdatedState(onDismiss)
        val copy = androidx.compose.runtime.rememberUpdatedState(onCopy)
        androidx.compose.runtime.DisposableEffect(overlay) {
            overlay.content = { h -> GlassPartPanel(h, { dismiss.value() }, { copy.value(it) }) }
            onDispose { overlay.content = null }
        }
        return
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("What should the AI capture?") },
        containerColor = com.julesmeister.staffless.ui.dialogColor(),
        tonalElevation = 0.dp,
        shape = RoundedCornerShape(24.dp),
        text = {
            Column(Modifier.selectableGroup()) {
                Part.entries.forEach { p ->
                    Row(
                        Modifier.fillMaxWidth()
                            .padding(vertical = 2.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (p == part) MaterialTheme.colorScheme.secondaryContainer else androidx.compose.ui.graphics.Color.Transparent)
                            .selectable(selected = p == part, role = Role.RadioButton) { part = p }
                            .padding(horizontal = 8.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        androidx.compose.material3.RadioButton(selected = p == part, onClick = null)
                        Column(Modifier.padding(start = 12.dp)) {
                            Text(p.label, style = MaterialTheme.typography.titleMedium)
                            Text(p.hint, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton({ onCopy(part) }) { Text("Copy prompt") } },
        dismissButton = { TextButton(onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun GlassPartPanel(
    haze: dev.chrisbanes.haze.HazeState,
    onDismiss: () -> Unit,
    onCopy: (Part) -> Unit,
) {
    val shown = androidx.compose.runtime.remember { androidx.compose.animation.core.Animatable(0f) }
    androidx.compose.runtime.LaunchedEffect(Unit) { shown.animateTo(1f, androidx.compose.animation.core.tween(180)) }
    androidx.activity.compose.BackHandler(onBack = onDismiss)
    val cs = MaterialTheme.colorScheme
    Box(Modifier.fillMaxSize().graphicsLayer { alpha = shown.value }) {
        Box(
            Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.22f))
                .clickable(interactionSource = null, indication = null, onClick = onDismiss),
        )
        val shape = RoundedCornerShape(28.dp)
        Column(
            Modifier.align(Alignment.Center).statusBarsPadding().navigationBarsPadding().padding(24.dp)
                .widthIn(max = 680.dp)
                .graphicsLayer { val k = 0.96f + 0.04f * shown.value; scaleX = k; scaleY = k }
                .liquidGlass(haze, shape, floating = true, sheen = false).clip(shape)
                .clickable(interactionSource = null, indication = null) {}
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "What should the AI capture?", style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.weight(1f).semantics { heading() },
                )
                IconButton(onDismiss) { Icon(Icons.Default.Close, "Close", tint = cs.onSurfaceVariant) }
            }
            Text(
                "Tap one to copy its prompt, then give it to the AI with your sheet photo.",
                style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant, modifier = Modifier.padding(bottom = 6.dp),
            )
            // Three cards side by side; each one copies its prompt. Melody, the usual pick, is warm orange.
            Row(Modifier.fillMaxWidth().height(androidx.compose.foundation.layout.IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Part.entries.forEach { p ->
                    val usual = p == Part.Melody
                    val card = RoundedCornerShape(18.dp)
                    Box(
                        Modifier.weight(1f).fillMaxHeight()
                            .shadow(if (usual) 6.dp else 3.dp, card, ambientColor = androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.16f), spotColor = androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.16f))
                            .liquidGlass(haze, card, carriesText = true, floating = true, sheen = false).clip(card)
                            .background(
                                if (usual) Brush.linearGradient(com.julesmeister.staffless.ui.glass.WarmGlass.map { it.copy(alpha = 0.7f) })
                                else androidx.compose.ui.graphics.SolidColor(androidx.compose.ui.graphics.Color.White.copy(alpha = if (cs.surface.luminance() > 0.5f) 0.45f else 0.06f)),
                            )
                            .clickable(role = Role.Button, onClickLabel = "Copy the prompt") { onCopy(p) }
                            .padding(16.dp),
                    ) {
                        Column(Modifier.padding(end = 22.dp)) {
                            // Dark brown ink on the orange card, for contrast.
                            Text(p.label, style = MaterialTheme.typography.titleMedium, color = if (usual) com.julesmeister.staffless.ui.glass.WarmInk else cs.onSurface)
                            Text(p.hint, Modifier.padding(top = 6.dp), style = MaterialTheme.typography.bodyMedium, color = if (usual) com.julesmeister.staffless.ui.glass.WarmInk.copy(alpha = 0.85f) else cs.onSurfaceVariant)
                        }
                        Icon(
                            com.julesmeister.staffless.ui.FieldIcons.Copy, null,
                            Modifier.align(Alignment.TopEnd).size(18.dp), tint = if (usual) com.julesmeister.staffless.ui.glass.WarmInk else cs.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

/**
 * A small rounded chip for a card detail: a light tint of [tone] with darker text in the same colour,
 * so neighbouring chips differ. On the open chart's orange card it's a light chip with brown text.
 */
@Composable
private fun InfoChip(text: String, tone: androidx.compose.ui.graphics.Color, onWarm: Boolean) {
    val bg = if (onWarm) androidx.compose.ui.graphics.Color.White.copy(alpha = 0.55f) else tone.copy(alpha = 0.13f)
    val ink = if (onWarm) com.julesmeister.staffless.ui.glass.WarmInk else androidx.compose.ui.graphics.lerp(tone, androidx.compose.ui.graphics.Color.Black, 0.5f)
    Text(
        text,
        Modifier.background(bg, RoundedCornerShape(6.dp)).padding(horizontal = 8.dp, vertical = 3.dp),
        style = MaterialTheme.typography.labelMedium, color = ink, maxLines = 1,
    )
}

/** Four beads in the string colours, low to high: the app's mark. */
@Composable
private fun StringBeads(modifier: Modifier = Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        "GDAE".forEach { c ->
            Box(Modifier.size(12.dp).background(com.julesmeister.staffless.ui.chart.stringColor(c), androidx.compose.foundation.shape.CircleShape))
        }
    }
}

@Composable
private fun MelodyRibbon(chart: com.julesmeister.staffless.chart.Chart, modifier: Modifier = Modifier) {
    // Leading silence (the empty start of a pickup) would just indent the ribbon, so drop it.
    val spans = remember(chart) { chart.bars.flatMap { it.spans }.dropWhile { it.kind == com.julesmeister.staffless.chart.Kind.GAP } }
    val rest = MaterialTheme.colorScheme.outlineVariant
    androidx.compose.foundation.Canvas(
        modifier.fillMaxWidth().height(6.dp)
            .clip(androidx.compose.foundation.shape.RoundedCornerShape(50))
            .semantics { contentDescription = "Melody overview" },
    ) {
        val total = spans.sumOf { it.len.toDouble() }.toFloat().coerceAtLeast(0.01f)
        val gap = 1.5.dp.toPx()
        var x = 0f
        spans.forEach { s ->
            val w = size.width * s.len / total
            val c = when {
                s.kind == com.julesmeister.staffless.chart.Kind.NOTE && s.note != null -> com.julesmeister.staffless.ui.chart.stringColor(s.note.string)
                s.kind == com.julesmeister.staffless.chart.Kind.GAP || s.kind == com.julesmeister.staffless.chart.Kind.MISSING -> androidx.compose.ui.graphics.Color.Transparent
                else -> rest
            }
            // A held note carried across a barline reads as one stripe.
            val g = if (s.contToNext) 0f else gap
            if (w - g > 0f) drawRect(c, androidx.compose.ui.geometry.Offset(x, 0f), androidx.compose.ui.geometry.Size(w - g, size.height))
            x += w
        }
    }
}

/** The three-step path from a sheet photo to a chart, with the two steps that happen in this app as buttons. */
@Composable
private fun HowItWorks(onCopy: () -> Unit, onPaste: () -> Unit, modifier: Modifier = Modifier) {
    val cs = MaterialTheme.colorScheme
    Column(
        modifier.fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(cs.secondaryContainer.copy(alpha = 0.55f), cs.surfaceContainerLow)))
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        Text("Add a chart", style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
        Step(1, "Copy the prompt", "It tells the AI how to write a Staffless chart.", "Copy prompt", onCopy)
        Step(2, "Give it to the AI with a photo of the sheet", "Any chat AI that reads images will do.", null, null)
        Step(3, "Paste its answer here", "Staffless checks it and lays it out.", "Paste chart", onPaste)
    }
}

@Composable
private fun Step(n: Int, title: String, hint: String, action: String?, onClick: (() -> Unit)?) {
    val cs = MaterialTheme.colorScheme
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(36.dp).background(cs.secondary, androidx.compose.foundation.shape.CircleShape), contentAlignment = Alignment.Center) {
            Text("$n", style = MaterialTheme.typography.titleMedium, color = cs.onSecondary)
        }
        Column(Modifier.weight(1f).padding(horizontal = 16.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(hint, style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant)
        }
        if (action != null && onClick != null) {
            androidx.compose.material3.FilledTonalButton(onClick) { Text(action) }
        }
    }
}
