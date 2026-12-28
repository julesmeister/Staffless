package com.julesmeister.staffless.ui.recorder

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.SharedPreferences
import android.content.Intent
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.material3.FilledTonalButton
import android.net.Uri
import android.provider.Settings
import kotlinx.coroutines.flow.first
import androidx.compose.runtime.snapshotFlow
import com.julesmeister.staffless.audio.Stradi
import com.julesmeister.staffless.audio.HeardSound
import com.julesmeister.staffless.audio.NoteEdits
import androidx.compose.foundation.border
import androidx.compose.ui.unit.IntOffset
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.material3.Slider
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import com.julesmeister.staffless.audio.NoteEvents
import kotlinx.coroutines.delay
import kotlin.math.roundToInt
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.julesmeister.staffless.audio.CLIP_RATE
import com.julesmeister.staffless.audio.ClipEdit
import com.julesmeister.staffless.audio.ClipPlayer
import com.julesmeister.staffless.audio.HeardNote
import com.julesmeister.staffless.audio.Live
import com.julesmeister.staffless.audio.BasicPitch
import com.julesmeister.staffless.audio.NoteSynth
import com.julesmeister.staffless.audio.NoteTrack
import com.julesmeister.staffless.ui.closeOnTap
import com.julesmeister.staffless.audio.Pitch
import com.julesmeister.staffless.audio.RecordingSession
import com.julesmeister.staffless.audio.Source
import com.julesmeister.staffless.audio.Wav
import com.julesmeister.staffless.chart.Bar
import com.julesmeister.staffless.chart.Kind
import com.julesmeister.staffless.chart.RecItem
import com.julesmeister.staffless.chart.RecSheet
import com.julesmeister.staffless.chart.RecordingSheet
import com.julesmeister.staffless.chart.Span
import com.julesmeister.staffless.ui.AppMenu
import com.julesmeister.staffless.ui.AppMenuItem
import com.julesmeister.staffless.ui.chart.BarLabelWidth
import com.julesmeister.staffless.ui.chart.LocalPlayingSpan
import com.julesmeister.staffless.ui.chart.NotePill
import com.julesmeister.staffless.ui.chart.chartFingerSp
import com.julesmeister.staffless.ui.chart.minNoteWidth
import com.julesmeister.staffless.ui.chart.noteRowH
import com.julesmeister.staffless.ui.chart.rememberGlyphMetrics
import com.julesmeister.staffless.ui.chart.spanWidths
import com.julesmeister.staffless.ui.glass.GlassChip
import com.julesmeister.staffless.ui.glass.WarmInk
import com.julesmeister.staffless.ui.glass.glassCard
import com.julesmeister.staffless.ui.glass.glassSheen
import com.julesmeister.staffless.ui.glass.liquidGlass
import com.julesmeister.staffless.ui.screens.barsPerLine
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

private val RecordRed = Color(0xFFD5533B)
private val BarGap = 18.dp

/**
 * Record the violin, the tablet's own sound, or both; then see the take as a chart (its notes as
 * pills in bars) and clean it up: remove a wrong note, a cough or a knock, cut a false start,
 * filter rumble and hiss, and learn-and-reduce a steady background noise.
 *
 * Laid out like the chart screen: the sheet underneath, glass chrome floating over it, and the list
 * of recordings as a floating glass panel (on a phone, its own screen).
 */
@Composable
fun RecorderScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs = remember { context.getSharedPreferences("staffless", Context.MODE_PRIVATE) }
    var source by remember { mutableStateOf(runCatching { Source.valueOf(prefs.getString("recordSource", null) ?: "") }.getOrDefault(Source.MIC)) }
    val live by RecordingSession.live.collectAsState()
    val saved by RecordingSession.saved.collectAsState()
    val problem by RecordingSession.problem.collectAsState()

    val files = remember { mutableStateListOf<File>() }
    fun refresh() {
        files.clear()
        files.addAll(RecordingSession.dir(context).listFiles { f -> f.extension == "wav" }.orEmpty().sortedByDescending { it.lastModified() })
    }
    LaunchedEffect(Unit) { refresh() }

    var editor by remember { mutableStateOf<EditorState?>(null) }
    var loading by remember { mutableStateOf(false) }
    var confirmLeave by remember { mutableStateOf<(() -> Unit)?>(null) }
    var sidebarOpen by rememberSaveable { mutableStateOf(true) }
    val open: (File) -> Unit = { f ->
        val go = {
            loading = true
            scope.launch {
                val s = withContext(Dispatchers.IO) { runCatching { Wav.read(f) }.getOrNull() }
                val handSet = withContext(Dispatchers.IO) { NoteEdits.read(f) }
                loading = false
                editor = if (s != null) EditorState(f, s, handSet) else null
                if (s == null) Toast.makeText(context, "Couldn't read that recording.", Toast.LENGTH_LONG).show()
            }
            Unit
        }
        if (editor?.dirty == true && editor?.file != f) confirmLeave = go else go()
    }

    // A take just finished: show it in the list and open it, unless unsaved edits are open.
    LaunchedEffect(saved) {
        val f = saved ?: return@LaunchedEffect
        RecordingSession.saved.value = null
        refresh()
        if (editor?.dirty != true) open(f)
    }
    LaunchedEffect(problem) {
        val p = problem ?: return@LaunchedEffect
        Toast.makeText(context, p, Toast.LENGTH_LONG).show()
        RecordingSession.problem.value = null
    }

    val projectionManager = remember { context.getSystemService(MediaProjectionManager::class.java) }
    val askProjection = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        val data = r.data
        if (r.resultCode == Activity.RESULT_OK && data != null) RecordingSession.start(context, source, r.resultCode to data)
    }
    // Device sound plays while you're in another app, so a floating bubble shows it's recording. Android asks
    // once for "display over other apps"; without it, the notification has the same buttons.
    var canFloat by remember { mutableStateOf(Settings.canDrawOverlays(context)) }
    val askOverlay = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        canFloat = Settings.canDrawOverlays(context)
        askProjection.launch(projectionManager.createScreenCaptureIntent())
    }
    val overlaySettings = { Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}")) }
    val begin = {
        canFloat = Settings.canDrawOverlays(context)
        if (source == Source.MIC) RecordingSession.start(context, source)
        else if (!canFloat && !prefs.getBoolean("askedOverlay", false)) {
            prefs.edit().putBoolean("askedOverlay", true).apply()
            runCatching { askOverlay.launch(overlaySettings()) }.onFailure { askProjection.launch(projectionManager.createScreenCaptureIntent()) }
        } else askProjection.launch(projectionManager.createScreenCaptureIntent())
        Unit
    }
    val allowOverlay = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        canFloat = Settings.canDrawOverlays(context)
    }
    var micRefused by remember { mutableStateOf(false) }
    val askPerms = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { res ->
        if (res[Manifest.permission.RECORD_AUDIO] == true) begin() else micRefused = true
    }
    val record = {
        val perms = buildList {
            add(Manifest.permission.RECORD_AUDIO)
            // For the notification with its Stop button. Recording works without it.
            if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
        }.filter { ContextCompat.checkSelfPermission(context, it) != PackageManager.PERMISSION_GRANTED }
        if (perms.isEmpty()) begin() else askPerms.launch(perms.toTypedArray())
    }

    val haze = rememberHazeState()
    val bg = MaterialTheme.colorScheme.background
    BoxWithConstraints(Modifier.fillMaxSize().background(bg)) {
        val wide = maxWidth >= 840.dp
        val ed = editor
        val leaveEditor = {
            val go = { editor = null }
            if (ed?.dirty == true) confirmLeave = go else go()
        }
        val exit = { if (ed?.dirty == true) confirmLeave = onBack else onBack() }
        BackHandler(enabled = !wide && ed != null) { leaveEditor() }
        BackHandler(enabled = wide && ed != null && sidebarOpen) { sidebarOpen = false }
        BackHandler(enabled = wide && ed?.dirty == true && !sidebarOpen) { confirmLeave = onBack }

        val list: @Composable (Modifier) -> Unit = { m ->
            Column(m) {
                RecordPanel(
                    source, live,
                    onSource = { source = it; prefs.edit().putString("recordSource", it.name).apply() },
                    onRecord = record, onStop = { RecordingSession.stop(context) },
                    onPause = { RecordingSession.pause(context, it) },
                    micRefused = micRefused,
                    floatMissing = !canFloat,
                    onAllowFloat = { runCatching { allowOverlay.launch(overlaySettings()) } },
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
                Text(
                    if (files.isEmpty()) "No recordings yet" else if (files.size == 1) "1 recording" else "${files.size} recordings",
                    style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 20.dp, top = 12.dp, bottom = 4.dp),
                )
                LazyColumn(
                    Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(files, key = { it.path }) { f ->
                        RecordingRow(
                            f, selected = ed?.file == f,
                            onOpen = { open(f); if (!wide) sidebarOpen = false },
                            onRename = { name ->
                                val to = File(f.parentFile, safeName(name) + ".wav")
                                if (!to.exists() && f.renameTo(to)) {
                                    NoteEdits.fileFor(f).renameTo(NoteEdits.fileFor(to))
                                    if (ed?.file == f) editor = ed.copyTo(to)
                                    refresh()
                                } else Toast.makeText(context, "A recording with that name already exists.", Toast.LENGTH_SHORT).show()
                            },
                            onShare = { share(context, f) },
                            onDelete = { if (ed?.file == f) editor = null; f.delete(); NoteEdits.fileFor(f).delete(); refresh() },
                        )
                    }
                }
            }
        }

        if (!wide && ed == null && !loading) {
            // A phone: the list is its own screen, like the library.
            Column(Modifier.fillMaxSize().statusBarsPadding()) {
                Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
                    Text("Recorder", style = MaterialTheme.typography.titleLarge)
                }
                list(Modifier.fillMaxSize().navigationBarsPadding())
            }
        } else {
            val showSide = wide && (sidebarOpen || ed == null)
            val nav: @Composable () -> Unit = {
                if (wide) IconButton({ sidebarOpen = !sidebarOpen }) { Icon(Icons.Default.Menu, if (sidebarOpen) "Hide recordings" else "Show recordings") }
                else IconButton(leaveEditor) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back to recordings") }
            }
            when {
                // The sheet keeps its full width under the floating panel, as a chart does under the library.
                // A tap on it while the panel is open just closes the panel.
                ed != null -> Box(Modifier.fillMaxSize().closeOnTap(showSide) { sidebarOpen = false }) {
                    SheetEditor(ed, haze, nav, onSaved = { refresh() }, leftInset = 0.dp)
                }
                else -> Box(Modifier.fillMaxSize().background(bg).hazeSource(haze), contentAlignment = Alignment.Center) {
                    Text(
                        if (loading) "Opening…" else "Record something, or pick a recording.",
                        style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = if (showSide) 372.dp else 0.dp),
                    )
                }
            }
            // The recordings float over the sheet as a glass panel, like the library beside a chart.
            AnimatedVisibility(
                visible = showSide,
                enter = slideInHorizontally { -it } + fadeIn(),
                exit = slideOutHorizontally { -it } + fadeOut(),
            ) {
                val panel = RoundedCornerShape(24.dp)
                Column(
                    Modifier.statusBarsPadding().navigationBarsPadding()
                        .padding(start = 12.dp, top = 8.dp, bottom = 12.dp)
                        .width(360.dp).fillMaxHeight()
                        .liquidGlass(haze, panel, floating = true)
                        .clip(panel),
                ) {
                    Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        IconButton(exit) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back to charts") }
                        Text("Recorder", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                        if (ed != null) IconButton({ sidebarOpen = false }) { Icon(Icons.Default.Menu, "Hide recordings") }
                    }
                    list(Modifier.fillMaxSize())
                }
            }
        }
    }

    confirmLeave?.let { go ->
        AlertDialog(
            onDismissRequest = { confirmLeave = null },
            title = { Text("Discard your edits?") },
            text = { Text("The changes to this recording haven't been saved.") },
            confirmButton = { TextButton({ confirmLeave = null; editor?.dirty = false; go() }) { Text("Discard") } },
            dismissButton = { TextButton({ confirmLeave = null }) { Text("Keep editing") } },
        )
    }
}

/**
 * One recording open for editing. Every edit makes a new array, so the last few can be undone; notes set by
 * hand ([manual], used instead of the ones found) are undone along with them.
 */
private class EditorState(val file: File, initial: ShortArray, initialNotes: List<HeardNote>? = null) {
    var samples by mutableStateOf(initial)
    /** Notes set by hand, or null while the found notes stand. */
    var manual by mutableStateOf(initialNotes)
    /** The hand-set notes as saved beside the recording. */
    var savedNotes: List<HeardNote>? = initialNotes
    /** Selected range [first, second) of samples, or null. */
    var sel by mutableStateOf<Pair<Int, Int>?>(null)
    var head by mutableIntStateOf(0)
    var dirty by mutableStateOf(false)
    /** The samples as they are on disk: undoing back to them is not an unsaved change. */
    var saved: ShortArray = initial
    var busy by mutableStateOf<String?>(null)
    var progress by mutableFloatStateOf(0f)
    var noise by mutableStateOf<FloatArray?>(null)
    private class Snap(val samples: ShortArray, val manual: List<HeardNote>?)
    private val history = ArrayDeque<Snap>()
    var canUndo by mutableStateOf(false)

    /** The selection, or the whole recording. */
    fun range(): Pair<Int, Int> = sel ?: (0 to samples.size)

    /** An edit to the sound. [notes]: the hand-set notes after it, moved along with the sound. */
    fun apply(new: ShortArray, notes: List<HeardNote>? = manual) {
        push()
        set(new, notes)
    }

    /** An edit to the notes only. */
    fun editNotes(notes: List<HeardNote>?) {
        push()
        set(samples, notes, keepSelection = true)
    }

    fun undo() { history.removeLastOrNull()?.let { set(it.samples, it.manual) } }

    fun markSaved() {
        saved = samples
        savedNotes = manual
        dirty = false
    }

    private fun push() {
        history.addLast(Snap(samples, manual))
        if (history.size > 12) history.removeFirst()
    }

    private fun set(new: ShortArray, notes: List<HeardNote>?, keepSelection: Boolean = false) {
        samples = new
        manual = notes
        dirty = new !== saved || notes != savedNotes
        canUndo = history.isNotEmpty()
        if (!keepSelection) sel = null
        head = head.coerceIn(0, new.size)
    }

    fun copyTo(f: File) = EditorState(f, samples, manual).also {
        it.head = head; it.dirty = dirty; it.noise = noise; it.savedNotes = savedNotes
    }
}

/**
 * The open recording as a chart: bars of note pills with the sound faintly behind them, a glass toolbar
 * and chips on top, and a glass card for whatever is selected.
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun SheetEditor(st: EditorState, haze: HazeState, nav: @Composable () -> Unit, onSaved: () -> Unit, leftInset: Dp) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val player = remember { ClipPlayer() }
    DisposableEffect(st) { onDispose { player.stop() } }
    var playing by remember { mutableStateOf(false) }
    var playPos by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(playing) {
        while (playing) { withFrameMillis { playPos = player.position() } }
        playPos = null
    }
    val stopPlay = { player.stop(); playing = false }
    // What Play sounds: the recording, the melody made from its notes, or both.
    var hearRecording by rememberSaveable { mutableStateOf(true) }
    var hearMelody by rememberSaveable { mutableStateOf(false) }
    var melody by remember(st) { mutableStateOf<ShortArray?>(null) }
    var mixed by remember(st) { mutableStateOf<ShortArray?>(null) }
    val play: (Int, Int) -> Unit = { a, b ->
        val src = when {
            hearRecording && hearMelody -> mixed
            hearMelody -> melody
            hearRecording -> st.samples
            else -> null
        }
        if (src != null) { playing = true; player.play(src, a, b) { playing = false } }
    }
    // Long jobs (noise reduction on a long take) run off the main thread with a progress bar.
    val run: (String, (ShortArray, (Float) -> Unit) -> ShortArray) -> Unit = { label, job ->
        stopPlay()
        st.busy = label; st.progress = 0f
        val input = st.samples
        scope.launch {
            val out = withContext(Dispatchers.Default) { job(input) { p -> st.progress = p } }
            st.apply(out)
            st.busy = null
        }
    }

    // The notes, found again after every edit, laid out in bars.
    var notes by remember(st) { mutableStateOf<List<HeardNote>?>(null) }
    var finding by remember(st) { mutableFloatStateOf(0f) }
    // What the model heard. Running it is slow; drawing notes out of it again for new settings is quick.
    // Basic Pitch always runs first (seconds); the violin model, if picked, follows and takes over when done.
    val prefs = remember { context.getSharedPreferences("staffless", Context.MODE_PRIVATE) }
    var tuning by remember { mutableStateOf(loadTuning(prefs)) }
    var violinPicked by remember { mutableStateOf(prefs.getBoolean("violinModel", false)) }
    fun pickViolin(on: Boolean) { violinPicked = on; prefs.edit().putBoolean("violinModel", on).apply() }
    var quick by remember(st) { mutableStateOf<Pair<ShortArray, HeardSound?>?>(null) }
    var violin by remember(st) { mutableStateOf<Pair<ShortArray, HeardSound>?>(null) }
    var violinProgress by remember(st) { mutableStateOf<Float?>(null) }
    var violinFailed by remember(st) { mutableStateOf(false) }
    LaunchedEffect(st.samples) {
        val input = st.samples
        finding = 0f
        val h = withContext(Dispatchers.Default) { BasicPitch.analyze(context, input, { isActive }) { finding = it } }
        // The tuner's reading is the fallback if the model can't run here.
        if (h == null) notes = withContext(Dispatchers.Default) { NoteTrack.detect(input) { isActive } }
        quick = input to h
    }
    LaunchedEffect(st.samples, violinPicked) {
        val input = st.samples
        violinProgress = null
        if (!violinPicked || violin?.first === input) return@LaunchedEffect
        // Let Basic Pitch finish first, so there are notes to look at while this runs.
        snapshotFlow { quick?.first === input }.first { it }
        violinFailed = false
        violinProgress = 0f
        val h = withContext(Dispatchers.Default) { Stradi.analyze(context, input, { isActive }) { violinProgress = it } }
        violinProgress = null
        if (h != null) violin = input to h else if (isActive) violinFailed = true
    }
    val heard: HeardSound? = violin?.takeIf { violinPicked && it.first === st.samples }?.second
        ?: quick?.takeIf { it.first === st.samples }?.second
    LaunchedEffect(heard, tuning) {
        val h = heard ?: return@LaunchedEffect
        if (notes != null) delay(150) // let a moving slider settle
        notes = withContext(Dispatchers.Default) { h.notes(tuning) }
    }
    var tuneOpen by remember { mutableStateOf(false) }
    val total = st.samples.size
    // Hand-set notes, when there are any, stand in for the ones found.
    val shown = st.manual ?: notes
    val sheet = remember(shown, total) { shown?.let { RecordingSheet.build(it, total) } }
    LaunchedEffect(shown) {
        val heard = shown ?: return@LaunchedEffect
        val rec = st.samples
        val m = withContext(Dispatchers.Default) { NoteSynth.render(heard, rec.size) }
        val both = withContext(Dispatchers.Default) { NoteSynth.mix(rec, m) }
        melody = m; mixed = both
    }
    // Loudest sample in each block of 256, for the faint sound behind the notes.
    val blocks = remember(st.samples) {
        val s = st.samples
        val b = FloatArray((s.size + 255) / 256) { k ->
            var m = 0
            for (i in k * 256 until min(s.size, k * 256 + 256)) m = max(m, abs(s[i].toInt()))
            m / 32768f
        }
        val top = max(0.02f, b.maxOrNull() ?: 0f)
        for (i in b.indices) b[i] = min(1f, b[i] / top)
        b
    }

    val sel = st.sel
    val sounding = playPos
    // Where each bar item is on screen (by bar * 1000 + index), for selecting by dragging across them.
    val bounds = remember(st) { HashMap<Long, Rect>() }
    val itemAt: (Offset) -> RecItem? = itemAt@{ p ->
        val s = sheet ?: return@itemAt null
        var best: RecItem? = null
        var bestD = Float.MAX_VALUE
        for ((key, r) in bounds) {
            val item = s.items.getOrNull((key / 1000).toInt())?.getOrNull((key % 1000).toInt()) ?: continue
            if (item.end <= item.start) continue
            val dx = if (p.x < r.left) r.left - p.x else if (p.x > r.right) p.x - r.right else 0f
            val dy = if (p.y < r.top) r.top - p.y else if (p.y > r.bottom) p.y - r.bottom else 0f
            // Between lines, the nearer line wins, as when selecting text.
            val d = dy * 8 + dx
            if (d < bestD) { bestD = d; best = item }
        }
        best
    }
    // The note to show stretch handles on: one note, selected on its own.
    val single = sel?.let { r -> shown?.firstOrNull { it.start == r.first && it.end == r.second } }
    var anchor by remember(st) { mutableStateOf<Pair<Int, Int>?>(null) }
    var dragAt by remember { mutableStateOf<Offset?>(null) } // in root coordinates
    val haptics = LocalHapticFeedback.current
    val selectTo: (Offset) -> Unit = { p ->
        val a = anchor
        val item = itemAt(p)
        if (a != null && item != null) st.sel = minOf(a.first, item.start) to maxOf(a.second, item.end)
    }
    val startDrag: (Offset) -> Unit = start@{ p ->
        val item = itemAt(p) ?: return@start
        stopPlay()
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        val cur = st.sel
        // Holding a note outside the selection grows it; holding one inside starts afresh there.
        anchor = if (cur != null && (item.end <= cur.first || item.start >= cur.second)) cur else item.start to item.end
        dragAt = p
        selectTo(p)
        st.sel?.let { st.head = it.first }
    }
    val bg = MaterialTheme.colorScheme.background
    val chromeH = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + 120.dp

    Box(Modifier.fillMaxSize()) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            var origin by remember { mutableStateOf(Offset.Zero) }
            val edge = with(LocalDensity.current) { 96.dp.toPx() }
            val topEdge = with(LocalDensity.current) { chromeH.toPx() } + edge / 2
            val viewH = with(LocalDensity.current) { maxHeight.toPx() }
            val usable = (maxWidth - leftInset - 32.dp).coerceAtLeast(240.dp)
            val perLine = barsPerLine(usable).coerceAtMost(3)
            val contentWidth = if (perLine == 1) minOf(usable, 720.dp) else usable
            val metrics = rememberGlyphMetrics()
            val density = LocalDensity.current
            val barWidth = (contentWidth - BarGap * (perLine - 1)) / perLine - BarLabelWidth
            val fingerSp = remember(sheet, barWidth, metrics) { sheet?.let { chartFingerSp(it.bars, barWidth, metrics, false, density) } }
            val lines = remember(sheet, perLine) { sheet?.bars?.indices?.chunked(perLine).orEmpty() }
            val listState = rememberLazyListState()
            // Dragging a selection to the top or bottom edge scrolls the sheet, as with text.
            LaunchedEffect(dragAt != null) {
                while (dragAt != null) {
                    val y = (dragAt ?: break).y - origin.y
                    val delta = when {
                        y < topEdge -> -(topEdge - y) / 4
                        y > viewH - edge -> (y - (viewH - edge)) / 4
                        else -> 0f
                    }
                    if (delta != 0f) {
                        listState.scrollBy(delta)
                        dragAt?.let(selectTo)
                    }
                    withFrameMillis { }
                }
            }
            // Follow the playback, as the chart does.
            val nowLine = sounding?.let { at -> sheet?.let { it.barAt(at) / perLine } }
            LaunchedEffect(nowLine) {
                val line = nowLine ?: return@LaunchedEffect
                val info = listState.layoutInfo
                val item = info.visibleItemsInfo.firstOrNull { it.index == line }
                val low = info.viewportEndOffset - (info.viewportEndOffset - info.viewportStartOffset) / 4
                if (item == null || item.offset + item.size > low) listState.animateScrollToItem(maxOf(0, line - 1))
            }
            // The sounding note glows while playing; otherwise a single selected note does.
            val glow = remember(sheet, sounding, sel) {
                val items = sheet?.items?.flatten().orEmpty()
                if (sounding != null) items.firstOrNull { it.span.kind == Kind.NOTE && sounding in it.start until it.end }?.span
                else sel?.let { s -> items.filter { it.span.kind == Kind.NOTE && it.start >= s.first && it.end <= s.second }.singleOrNull()?.span }
            }
            CompositionLocalProvider(LocalPlayingSpan provides glow) {
                LazyColumn(
                    Modifier.fillMaxSize().background(bg).hazeSource(haze)
                        .onGloballyPositioned { origin = it.positionInRoot() }
                        .holdAndDrag(
                            onStart = { startDrag(it + origin) },
                            onMove = { dragAt = it + origin; selectTo(it + origin) },
                            onEnd = { dragAt = null; anchor = null },
                        ),
                    state = listState,
                    contentPadding = PaddingValues(start = leftInset, top = chromeH + 12.dp, bottom = 260.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    if (sheet == null) item {
                        Text(if (finding > 0f) "Finding the notes… ${(finding * 100).toInt()}%" else "Finding the notes…", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 40.dp))
                    }
                    itemsIndexed(lines) { i, line ->
                        // Extra air every four bars, like a phrase in the chart.
                        val gap = if (i > 0 && (i * perLine) % 4 == 0) 18.dp else 6.dp
                        Row(Modifier.width(contentWidth).padding(top = gap), horizontalArrangement = Arrangement.spacedBy(BarGap)) {
                            line.forEach { b ->
                                RecBar(
                                    sheet!!.bars[b], sheet.items[b], blocks, sel, playPos ?: st.head, fingerSp, Modifier.weight(1f),
                                    onTap = { item ->
                                        if (item.end <= item.start) return@RecBar
                                        stopPlay()
                                        st.sel = if (sel == item.start to item.end) null else item.start to item.end
                                        st.head = item.start
                                        // Hear a tapped note, as on the chart.
                                        if (st.sel != null && item.span.kind == Kind.NOTE) play(item.start, item.end)
                                    },
                                    barIndex = b,
                                    onPlaced = { key, r -> if (r == null) bounds.remove(key) else bounds[key] = r },
                                    stretching = single,
                                    onStretch = { n, left, delta ->
                                        val list = shown ?: return@RecBar
                                        stopPlay()
                                        val out = NoteEdits.stretch(list, n, left, delta, total)
                                        st.editNotes(out)
                                        out.firstOrNull { it.midi == n.midi && (if (left) it.end == n.end else it.start == n.start) }
                                            ?.let { st.sel = it.start to it.end; st.head = it.start }
                                    },
                                )
                            }
                            repeat(perLine - line.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            }
        }

        // Floating glass chrome, as on the chart: the toolbar, then a row of glass chips.
        Column(
            Modifier.align(Alignment.TopStart).statusBarsPadding()
                .padding(start = leftInset + 16.dp, end = 16.dp, top = 8.dp).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                Modifier.fillMaxWidth().height(56.dp).liquidGlass(haze, floating = true, sheen = false).padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                nav()
                Text(st.file.nameWithoutExtension, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                IconButton({ share(context, st.file) }) { Icon(Icons.Default.Share, "Share the saved recording") }
                var more by remember { mutableStateOf(false) }
                Box {
                    IconButton({ more = true }) { Icon(Icons.Default.MoreVert, "More") }
                    AppMenu(more, { more = false }) {
                        AppMenuItem("Save as a copy", {
                            more = false
                            stopPlay()
                            val data = st.samples
                            scope.launch {
                                val copy = withContext(Dispatchers.IO) {
                                    var n = 1
                                    var f: File
                                    do { f = File(st.file.parentFile, "${st.file.nameWithoutExtension} (edit ${n++}).wav") } while (f.exists())
                                    Wav.write(f, data); NoteEdits.write(f, st.manual); f
                                }
                                onSaved()
                                Toast.makeText(context, "Saved as “${copy.nameWithoutExtension}”.", Toast.LENGTH_SHORT).show()
                            }
                        })
                    }
                }
            }
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val idle = st.busy == null
                GlassChip(haze, playing, if (playing) "Stop" else "Play", {
                    if (playing) stopPlay() else play(st.head.takeIf { it < total - CLIP_RATE / 10 } ?: 0, total)
                }, leading = {
                    if (playing) Box(Modifier.size(18.dp), contentAlignment = Alignment.Center) {
                        Box(Modifier.size(11.dp).background(LocalContentColor.current, RoundedCornerShape(2.dp)))
                    } else Icon(Icons.Default.PlayArrow, null, Modifier.size(18.dp))
                }, enabled = hearRecording || (hearMelody && melody != null))
                // Switching what's heard carries on from the same place.
                val switchTo: () -> Unit = {
                    val at = playPos
                    if (playing && at != null) { stopPlay(); play(at, total) }
                }
                GlassChip(haze, hearRecording, "Recording", {
                    hearRecording = !hearRecording
                    if (!hearRecording && !hearMelody) stopPlay() else switchTo()
                })
                GlassChip(haze, hearMelody, if (hearMelody && melody == null) "Melody…" else "Melody", {
                    hearMelody = !hearMelody
                    if (!hearRecording && !hearMelody) stopPlay() else switchTo()
                })
                if (heard != null) GlassChip(haze, tuneOpen, "Note finding", { tuneOpen = !tuneOpen })
                // The violin model at work: tap to stop it and keep Basic Pitch's notes.
                violinProgress?.let { p ->
                    GlassChip(haze, true, "Violin model ${(p * 100).toInt()}% · Stop", { pickViolin(false) },
                        leading = { Icon(Icons.Default.Close, null, Modifier.size(18.dp)) })
                }
                GlassChip(haze, false, "Undo", { stopPlay(); st.undo() }, enabled = st.canUndo && idle)
                GlassChip(haze, st.dirty, "Save", {
                    stopPlay()
                    val data = st.samples
                    val handSet = st.manual
                    scope.launch {
                        withContext(Dispatchers.IO) { Wav.write(st.file, data); NoteEdits.write(st.file, handSet) }
                        if (st.samples === data && st.manual == handSet) st.markSaved() else { st.saved = data; st.savedNotes = handSet }
                        onSaved()
                        Toast.makeText(context, "Saved.", Toast.LENGTH_SHORT).show()
                    }
                }, enabled = st.dirty && idle)
                Spacer(Modifier.width(4.dp))
                // Clean-up for the whole take (or the selection, when there is one).
                GlassChip(haze, false, "Violin range only", {
                    val (a, b) = st.range()
                    run("Filtering out rumble and hiss…") { s, _ -> ClipEdit.bandPass(s, a, b) }
                }, enabled = idle)
                GlassChip(haze, false, "Louder", { val (a, b) = st.range(); st.apply(ClipEdit.normalize(st.samples, a, b)) }, enabled = idle)
                GlassChip(haze, false, "Reduce noise", {
                    val (a, b) = st.range()
                    val prof = st.noise!!
                    run("Reducing the background noise…") { s, p -> ClipEdit.reduceNoise(s, a, b, prof, 0.6f, p) }
                }, enabled = idle && st.noise != null)
            }
            AnimatedVisibility(
                visible = tuneOpen && heard != null,
                modifier = Modifier.align(Alignment.End),
                enter = fadeIn() + slideInVertically { -it / 4 },
                exit = fadeOut() + slideOutVertically { -it / 4 },
            ) {
                TuningCard(
                    haze, tuning, edited = st.manual != null,
                    violin = violinPicked, violinState = when {
                        violinProgress != null -> "Listening… ${((violinProgress ?: 0f) * 100).toInt()}%"
                        violinFailed -> "Couldn't run on this device"
                        violinPicked && violin?.first === st.samples -> "In use"
                        else -> null
                    },
                    onViolin = { if (st.manual != null && it != violinPicked) st.editNotes(null); pickViolin(it) },
                    onChange = { if (st.manual != null) st.editNotes(null); tuning = it; saveTuning(prefs, it) },
                    onClose = { tuneOpen = false },
                )
            }
        }

        // What's selected, and what can be done with it: glass, floating over the sheet.
        val shown = sel ?: st.busy?.let { 0 to 0 }
        AnimatedVisibility(
            visible = shown != null,
            modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(start = leftInset + 16.dp, end = 16.dp, bottom = 16.dp),
            enter = fadeIn() + slideInVertically { it / 3 },
            exit = fadeOut() + slideOutVertically { it / 3 },
        ) {
            val card = RoundedCornerShape(28.dp)
            Column(Modifier.widthIn(max = 640.dp).liquidGlass(haze, card, floating = true, sheen = false).padding(20.dp)) {
                val busy = st.busy
                if (busy != null) {
                    Text(busy, style = MaterialTheme.typography.titleMedium)
                    LinearProgressIndicator(progress = { st.progress }, modifier = Modifier.fillMaxWidth().padding(top = 10.dp))
                    return@Column
                }
                val (a, b) = sel ?: return@Column
                SelectionCard(
                    st, sheet, a, b, haze,
                    onHear = { stopPlay(); play(a, b) },
                    onRemove = { stopPlay(); st.apply(ClipEdit.silence(st.samples, a, b), st.manual?.let { NoteEdits.silence(it, a, b) }) },
                    onCut = { stopPlay(); st.head = a; st.apply(ClipEdit.cut(st.samples, a, b), st.manual?.let { NoteEdits.cut(it, a, b) }) },
                    onKeep = { stopPlay(); st.head = 0; st.apply(ClipEdit.keep(st.samples, a, b), st.manual?.let { NoteEdits.keep(it, a, b) }) },
                    onLearn = {
                        st.noise = ClipEdit.noiseProfile(st.samples, a, b)
                        st.sel = null
                        Toast.makeText(context, "Noise learned. Tap Reduce noise to clean it out.", Toast.LENGTH_LONG).show()
                    },
                    onClose = { st.sel = null },
                )
            }
        }
    }
}

/** The selected note or stretch: what it is, and Hear, Remove, Cut, Keep only this, Learn as noise. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun SelectionCard(
    st: EditorState, sheet: RecSheet?, a: Int, b: Int, haze: HazeState,
    onHear: () -> Unit, onRemove: () -> Unit, onCut: () -> Unit, onKeep: () -> Unit, onLearn: () -> Unit, onClose: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val picked = sheet?.items?.flatten().orEmpty().filter { it.end > it.start && it.start >= a && it.end <= b }
    val heard = picked.mapNotNull { it.heard }.distinct()
    val one = heard.singleOrNull()?.takeIf { picked.all { p -> p.heard == it } }
    Row(verticalAlignment = Alignment.CenterVertically) {
        val pn = one?.let { Pitch.firstPosition(it.midi) }
        if (pn != null) NotePill(Span(Kind.NOTE, 1f, pn), Modifier.size(width = 76.dp, height = 48.dp), compact = false)
        Column(Modifier.weight(1f).padding(start = if (pn != null) 16.dp else 0.dp)) {
            Text(
                when {
                    one != null -> Pitch.name(one.midi) + Pitch.octave(one.midi)
                    heard.isEmpty() -> "A quiet stretch"
                    heard.size == 1 -> "1 note and the space around it"
                    else -> "${heard.size} notes"
                },
                style = MaterialTheme.typography.titleLarge,
            )
            Text(
                "${clock(a / CLIP_RATE.toDouble())} – ${clock(b / CLIP_RATE.toDouble())}  ·  hold and drag to select more",
                style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant,
            )
        }
        IconButton(onClose) { Icon(Icons.Default.Close, "Close") }
    }
    androidx.compose.foundation.layout.FlowRow(
        Modifier.padding(top = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        GlassChip(haze, false, "Hear", onHear, leading = { Icon(Icons.Default.PlayArrow, null, Modifier.size(18.dp)) })
        GlassChip(haze, false, if (heard.isEmpty()) "Silence it" else "Remove", onRemove, leading = { Icon(Icons.Default.Delete, null, Modifier.size(18.dp)) })
        GlassChip(haze, false, "Cut", onCut)
        GlassChip(haze, false, "Keep only this", onKeep)
        if (heard.isEmpty() && b - a >= CLIP_RATE / 4) GlassChip(haze, st.noise != null, "Learn as noise", onLearn)
    }
    Text(
        if (heard.isEmpty()) "Silence a cough, a knock or a hum here. Or learn it as noise, then Reduce noise cleans it out everywhere."
        else "Remove silences it and keeps the timing. Cut takes it out and closes the gap. Undo brings it back.",
        style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant, modifier = Modifier.padding(top = 10.dp),
    )
}

/**
 * One bar of the recording, drawn like a chart bar: its number, then pills as long as the notes sound,
 * on faint beat lines, with the recorded sound faintly behind. Tap to select, long-press to select up to.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun RecBar(
    bar: Bar, items: List<RecItem>, blocks: FloatArray, sel: Pair<Int, Int>?, head: Int, fingerSp: Float?,
    modifier: Modifier, onTap: (RecItem) -> Unit, barIndex: Int, onPlaced: (Long, Rect?) -> Unit,
    stretching: HeardNote?, onStretch: (HeardNote, Boolean, Int) -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val rowH = noteRowH(false)
    val metrics = rememberGlyphMetrics()
    val density = LocalDensity.current
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
        Box(Modifier.width(BarLabelWidth).height(rowH), contentAlignment = Alignment.CenterStart) {
            Text(bar.label, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = cs.onSurfaceVariant)
        }
        BoxWithConstraints(Modifier.weight(1f)) {
            val minW = remember(metrics) { minNoteWidth(metrics, false, density) }
            // A bar is BAR_SAMPLES across its width; how far a handle moves, in samples.
            val samplesPerPx = RecordingSheet.BAR_SAMPLES / with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
            val widths = remember(bar.spans, maxWidth, minW) { spanWidths(bar.spans, maxWidth, minW) }
            val grid = cs.outlineVariant
            val wave = cs.onSurfaceVariant.copy(alpha = 0.16f)
            val band = cs.primary.copy(alpha = 0.16f)
            Row(
                Modifier.fillMaxWidth().height(rowH).drawBehind {
                    for (i in 1 until RecordingSheet.BEATS) {
                        val x = size.width * i / RecordingSheet.BEATS
                        drawLine(grid, Offset(x, 4.dp.toPx()), Offset(x, size.height - 4.dp.toPx()), 1.dp.toPx())
                    }
                },
            ) {
                items.forEachIndexed { i, it ->
                    val key = barIndex * 1000L + i
                    DisposableEffect(key) { onDispose { onPlaced(key, null) } }
                    val picked = sel != null && it.end > it.start && it.start >= sel.first && it.end <= sel.second
                    Box(
                        Modifier.width(widths[i]).fillMaxHeight()
                            .drawBehind {
                                if (picked) drawRoundRect(band, cornerRadius = CornerRadius(14.dp.toPx()))
                                // The recorded sound, faint, so a knock or a cough shows even where no note is.
                                val step = 2.dp.toPx()
                                val span = (it.end - it.start).coerceAtLeast(1)
                                var x = 0f
                                while (x < size.width && it.end > it.start) {
                                    val s0 = it.start + (x / size.width * span).toInt()
                                    val s1 = it.start + ((x + step) / size.width * span).toInt()
                                    var p = 0f
                                    for (k in s0 / 256..min(blocks.size - 1, s1 / 256)) p = max(p, blocks[k])
                                    val h = max(1f, p * (size.height - 8.dp.toPx()))
                                    drawLine(wave, Offset(x, size.height / 2 - h / 2), Offset(x, size.height / 2 + h / 2), step * 0.6f)
                                    x += step
                                }
                            }
                            .drawWithContent {
                                drawContent()
                                // Where playback is, or where it will start.
                                if (head in it.start until it.end) {
                                    val x = (head - it.start).toFloat() / (it.end - it.start) * size.width
                                    drawLine(RecordRed, Offset(x, 0f), Offset(x, size.height), 2.dp.toPx())
                                }
                            }
                            .onGloballyPositioned { c -> onPlaced(key, c.boundsInRoot()) }
                            .clickable { onTap(it) },
                        contentAlignment = Alignment.Center,
                    ) {
                        when (it.span.kind) {
                            Kind.NOTE -> NotePill(it.span, Modifier.fillMaxSize().padding(3.dp), compact = false, fingerSp = fingerSp)
                            Kind.MISSING -> Box(
                                Modifier.fillMaxSize().padding(3.dp).background(cs.errorContainer.copy(alpha = 0.55f), RoundedCornerShape(18.dp))
                                    .semantics { contentDescription = "a note outside first position" },
                                contentAlignment = Alignment.Center,
                            ) {
                                val m = it.heard?.midi
                                Text(m?.let { n -> Pitch.name(n) + Pitch.octave(n) } ?: "?", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = cs.onErrorContainer.copy(alpha = 0.7f))
                            }
                            Kind.REST -> Box(Modifier.width(14.dp).height(5.dp).background(cs.outline.copy(alpha = 0.55f), RoundedCornerShape(50)))
                            else -> {}
                        }
                        // The one selected note's own ends get handles: drag one to make the note shorter or longer.
                        val h = it.heard
                        if (it.span.kind != Kind.REST && h != null && h == stretching) {
                            if (!it.span.contFromPrev) StretchHandle(Alignment.CenterStart, samplesPerPx) { d -> onStretch(h, true, d) }
                            if (!it.span.contToNext) StretchHandle(Alignment.CenterEnd, samplesPerPx) { d -> onStretch(h, false, d) }
                        }
                    }
                }
            }
        }
    }
}

/** A grip on one end of a note. Shows where the end will go while dragged; reports the move in samples. */
@Composable
private fun BoxScope.StretchHandle(side: Alignment, samplesPerPx: Float, onDone: (Int) -> Unit) {
    val cs = MaterialTheme.colorScheme
    var drag by remember { mutableFloatStateOf(0f) }
    val left = side == Alignment.CenterStart
    Box(
        Modifier.align(side).width(26.dp).fillMaxHeight()
            .offset { IntOffset(drag.roundToInt(), 0) }
            .pointerInput(samplesPerPx) {
                detectHorizontalDragGestures(
                    onDragEnd = { val d = (drag * samplesPerPx).roundToInt(); drag = 0f; if (d != 0) onDone(d) },
                    onDragCancel = { drag = 0f },
                ) { change, dx -> change.consume(); drag += dx }
            }
            .semantics { contentDescription = if (left) "drag to move the note's start" else "drag to move the note's end" },
        contentAlignment = if (left) Alignment.CenterStart else Alignment.CenterEnd,
    ) {
        Box(
            Modifier.padding(horizontal = 2.dp).width(7.dp).fillMaxHeight(0.62f)
                .background(cs.primary, RoundedCornerShape(50))
                .border(1.5.dp, cs.surface, RoundedCornerShape(50)),
        )
    }
}

/** Source choice, the record button, and while recording the note you're playing and the live sound. */
@Composable
private fun RecordPanel(
    source: Source, live: Live?,
    onSource: (Source) -> Unit, onRecord: () -> Unit, onStop: () -> Unit, onPause: (Boolean) -> Unit,
    micRefused: Boolean, floatMissing: Boolean, onAllowFloat: () -> Unit, modifier: Modifier,
) {
    val cs = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(20.dp)
    Column(modifier.fillMaxWidth().glassCard(shape).clip(shape).padding(16.dp)) {
        if (live == null) {
            Text("Record from", style = MaterialTheme.typography.labelLarge, color = cs.onSurfaceVariant)
            Row(
                Modifier.padding(top = 8.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(cs.surfaceContainer.copy(alpha = 0.7f)).padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Source.entries.forEach { s ->
                    val on = s == source
                    val seg = RoundedCornerShape(12.dp)
                    Box(
                        Modifier.weight(1f).height(44.dp)
                            .then(if (on) Modifier.glassCard(seg, selected = true) else Modifier)
                            .clip(seg).clickable { onSource(s) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            s.label, style = MaterialTheme.typography.titleSmall,
                            color = if (on) WarmInk else cs.onSurfaceVariant,
                            fontWeight = if (on) FontWeight.SemiBold else null,
                        )
                    }
                }
            }
            Text(source.detail, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp))
            if (source != Source.MIC) Text(
                "Android will ask to share your screen: that's how it lets an app hear the tablet's sound. Nothing on screen is recorded. Some apps block this.",
                style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp),
            )
            if (source != Source.MIC && floatMissing) Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Allow \"display over other apps\" to get a floating record button while you're in YouTube or another app.",
                    style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant, modifier = Modifier.weight(1f),
                )
                TextButton(onAllowFloat) { Text("Allow") }
            }
            if (micRefused) Text(
                "Recording needs the microphone permission. Allow it in the app's settings.",
                style = MaterialTheme.typography.bodySmall, color = cs.error, modifier = Modifier.padding(top = 6.dp),
            )
            Row(Modifier.padding(top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(60.dp).recordGlass().clickable(onClick = onRecord)
                        .semantics { contentDescription = "Start recording" },
                    contentAlignment = Alignment.Center,
                ) { Box(Modifier.size(22.dp).background(Color.White, CircleShape)) }
                Text("Tap to record", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(start = 16.dp))
            }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(10.dp).background(if (live.paused) cs.outline else RecordRed, CircleShape))
                Text("${if (live.paused) "Paused" else "Recording"} · ${live.source.label}", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(start = 8.dp).weight(1f))
                Text(clock(live.seconds), style = MaterialTheme.typography.titleLarge, fontFamily = FontFamily.Monospace)
            }
            LiveNote(live.hz, Modifier.padding(top = 12.dp))
            val ink = cs.primary
            Canvas(Modifier.padding(top = 12.dp).fillMaxWidth().height(56.dp)) {
                val bar = 3.dp.toPx(); val gap = 2.dp.toPx()
                val count = (size.width / (bar + gap)).toInt()
                val p = live.peaks.takeLast(count)
                val mid = size.height / 2
                p.forEachIndexed { i, v ->
                    val x = size.width - (p.size - i) * (bar + gap)
                    val h = max(2.dp.toPx(), min(1f, v * 1.6f) * size.height)
                    drawLine(ink, Offset(x, mid - h / 2), Offset(x, mid + h / 2), bar, StrokeCap.Round)
                }
            }
            Row(Modifier.padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(60.dp).recordGlass().clickable(onClick = onStop)
                        .semantics { contentDescription = "Stop recording" },
                    contentAlignment = Alignment.Center,
                ) { Box(Modifier.size(20.dp).background(Color.White, RoundedCornerShape(4.dp))) }
                Text("Tap to stop", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(start = 16.dp).weight(1f))
                FilledTonalButton({ onPause(!live.paused) }) {
                    if (live.paused) Icon(Icons.Default.PlayArrow, null, Modifier.size(18.dp))
                    else Row(Modifier.size(18.dp), horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
                        repeat(2) { Box(Modifier.width(4.dp).height(13.dp).background(LocalContentColor.current, RoundedCornerShape(1.dp))) }
                    }
                    Text(if (live.paused) "Resume" else "Pause", Modifier.padding(start = 6.dp))
                }
            }
        }
    }
}

/** A recording in the list: a frosted card like a chart in the library, warm orange when open. */
@Composable
private fun RecordingRow(
    f: File, selected: Boolean, onOpen: () -> Unit,
    onRename: (String) -> Unit, onShare: () -> Unit, onDelete: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    var menu by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    val secs = (f.length() - 44).coerceAtLeast(0) / 2.0 / CLIP_RATE
    val shape = RoundedCornerShape(18.dp)
    Row(
        Modifier.fillMaxWidth().glassCard(shape, selected).clip(shape)
            .clickable(onClick = onOpen).padding(start = 16.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(f.nameWithoutExtension, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, color = if (selected) WarmInk else cs.onSurface)
            Text(clock(secs), style = MaterialTheme.typography.bodySmall, color = if (selected) WarmInk.copy(alpha = 0.7f) else cs.onSurfaceVariant)
        }
        Box {
            IconButton({ menu = true }) { Icon(Icons.Default.MoreVert, "More for ${f.nameWithoutExtension}", tint = if (selected) WarmInk else cs.onSurfaceVariant) }
            AppMenu(menu, { menu = false }) {
                AppMenuItem("Rename", { menu = false; renaming = true }, icon = Icons.Default.Edit)
                AppMenuItem("Share", { menu = false; onShare() }, icon = Icons.Default.Share)
                AppMenuItem("Delete", { menu = false; deleting = true }, icon = Icons.Default.Delete, destructive = true)
            }
        }
    }
    if (renaming) {
        var name by remember { mutableStateOf(f.nameWithoutExtension) }
        AlertDialog(
            onDismissRequest = { renaming = false },
            title = { Text("Rename recording") },
            text = { OutlinedTextField(name, { name = it }, singleLine = true) },
            confirmButton = { TextButton({ renaming = false; if (safeName(name).isNotBlank()) onRename(name) }) { Text("Rename") } },
            dismissButton = { TextButton({ renaming = false }) { Text("Cancel") } },
        )
    }
    if (deleting) AlertDialog(
        onDismissRequest = { deleting = false },
        title = { Text("Delete “${f.nameWithoutExtension}”?") },
        text = { Text("This can't be undone.") },
        confirmButton = { TextButton({ deleting = false; onDelete() }) { Text("Delete", color = cs.error) } },
        dismissButton = { TextButton({ deleting = false }) { Text("Cancel") } },
    )
}

/** The note being played right now: its pill as on the chart, its name, and how in tune it is. */
@Composable
private fun LiveNote(hz: Double?, modifier: Modifier) {
    val cs = MaterialTheme.colorScheme
    Row(modifier.height(44.dp), verticalAlignment = Alignment.CenterVertically) {
        if (hz == null) {
            Text("Play a note…", style = MaterialTheme.typography.titleMedium, color = cs.onSurfaceVariant)
            return@Row
        }
        val (m, cents) = Pitch.nearest(hz)
        val pn = Pitch.firstPosition(m)
        if (pn != null) NotePill(Span(Kind.NOTE, 1f, pn), Modifier.size(width = 64.dp, height = 44.dp), compact = false)
        Text(
            Pitch.name(m) + Pitch.octave(m), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(start = if (pn != null) 14.dp else 0.dp),
        )
        Text(
            when {
                abs(cents) <= 8 -> "in tune"
                cents < 0 -> "${-cents} cents low"
                else -> "$cents cents high"
            },
            style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant, modifier = Modifier.padding(start = 10.dp),
        )
    }
}

/** The record button as glossy red glass. */
private fun Modifier.recordGlass(): Modifier =
    shadow(8.dp, CircleShape, ambientColor = RecordRed.copy(alpha = 0.4f), spotColor = RecordRed.copy(alpha = 0.4f))
        .glassSheen(CircleShape, RecordRed).clip(CircleShape)

/** A small microphone, for the button that opens the recorder. */
@Composable
fun RecorderButton(onClick: () -> Unit) {
    IconButton(onClick) {
        val ink = LocalContentColor.current
        Canvas(Modifier.size(22.dp).semantics { contentDescription = "Recorder" }) {
            val w = 2.dp.toPx()
            val cx = size.width / 2
            val capW = size.width * 0.36f
            drawRoundRect(ink, Offset(cx - capW / 2, size.height * 0.06f), Size(capW, size.height * 0.52f), CornerRadius(capW / 2), style = Stroke(w))
            val cup = Path().apply {
                moveTo(cx - size.width * 0.32f, size.height * 0.42f)
                quadraticTo(cx - size.width * 0.32f, size.height * 0.76f, cx, size.height * 0.76f)
                quadraticTo(cx + size.width * 0.32f, size.height * 0.76f, cx + size.width * 0.32f, size.height * 0.42f)
            }
            drawPath(cup, ink, style = Stroke(w, cap = StrokeCap.Round))
            drawLine(ink, Offset(cx, size.height * 0.76f), Offset(cx, size.height * 0.94f), w, StrokeCap.Round)
        }
    }
}

private fun clock(secs: Double): String {
    val t = (secs * 10).toLong()
    return "%d:%02d.%d".format(t / 600, (t / 10) % 60, t % 10)
}

private fun safeName(s: String) = s.trim().replace(Regex("[\\\\/:*?\"<>|]"), "").take(80)

private fun share(context: Context, f: File) {
    val uri = FileProvider.getUriForFile(context, context.packageName + ".files", f)
    val send = Intent(Intent.ACTION_SEND).setType("audio/wav").putExtra(Intent.EXTRA_STREAM, uri)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    context.startActivity(Intent.createChooser(send, f.nameWithoutExtension))
}

/** The app's starting point: Basic Pitch's defaults, but keeping quicker notes, which a violin plays a lot of. */
private val DefaultTuning = NoteEvents.Tuning(minFrames = 7)

private fun loadTuning(p: SharedPreferences) = NoteEvents.Tuning(
    onset = p.getFloat("noteOnset", DefaultTuning.onset),
    frame = p.getFloat("noteFrame", DefaultTuning.frame),
    minFrames = p.getInt("noteMinFrames", DefaultTuning.minFrames),
)

private fun saveTuning(p: SharedPreferences, t: NoteEvents.Tuning) {
    p.edit().putFloat("noteOnset", t.onset).putFloat("noteFrame", t.frame).putInt("noteMinFrames", t.minFrames).apply()
}

/** Three sliders for how the notes are drawn out of what the model heard. The sheet follows as they move. */
@Composable
private fun TuningCard(
    haze: HazeState, t: NoteEvents.Tuning, edited: Boolean,
    violin: Boolean, violinState: String?, onViolin: (Boolean) -> Unit,
    onChange: (NoteEvents.Tuning) -> Unit, onClose: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val card = RoundedCornerShape(24.dp)
    Column(Modifier.width(380.dp).liquidGlass(haze, card, floating = true, sheen = false).padding(horizontal = 20.dp, vertical = 14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Note finding", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            TextButton({ onChange(DefaultTuning) }, enabled = t != DefaultTuning) { Text("Reset") }
            IconButton(onClose) { Icon(Icons.Default.Close, "Close") }
        }
        if (edited) Text(
            "You've stretched notes by hand. Moving these finds the notes afresh; Undo brings your edits back.",
            style = MaterialTheme.typography.bodySmall, color = cs.tertiary,
        )
        // Which model listens.
        Text("Listener", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 6.dp))
        Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GlassChip(haze, !violin, "Basic Pitch", { onViolin(false) })
            GlassChip(haze, violin, "Violin model", { onViolin(true) })
        }
        Text(
            if (violin) (violinState?.let { "$it. " } ?: "") + "Trained on solo violin. Slower: about a minute for a minute of sound."
            else "Quick, for any instrument.",
            style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant,
        )
        @Composable
        fun Setting(label: String, value: String, hint: String, content: @Composable () -> Unit) {
            Row(Modifier.padding(top = 6.dp)) {
                Text(label, style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
                Text(value, style = MaterialTheme.typography.labelLarge, color = cs.primary)
            }
            content()
            Text(hint, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
        }
        Setting("Shortest note", "${(t.minFrames * NoteEvents.FRAME_MS).roundToInt()} ms", "Lower catches quick notes. Higher drops blips and scrapes.") {
            Slider(t.minFrames.toFloat(), { onChange(t.copy(minFrames = it.roundToInt())) }, valueRange = 3f..16f, steps = 12)
        }
        Setting("Confidence", "${(t.frame * 100).roundToInt()}%", "Higher drops faint, doubtful notes. Lower finds more, noise too.") {
            Slider(t.frame, { onChange(t.copy(frame = it)) }, valueRange = 0.15f..0.6f)
        }
        // Shown so that right means more splitting: a lower onset threshold starts notes more readily.
        val split = 1f - t.onset
        Setting("Note splitting", "${(split * 100).roundToInt()}%", "Higher splits a repeated note into its strokes. Lower joins them.") {
            Slider(split, { onChange(t.copy(onset = 1f - it)) }, valueRange = 0.2f..0.8f)
        }
    }
}

/**
 * Hold, then drag: selects across the notes like selecting text. A plain tap or a scroll passes straight
 * through to the notes and the list; once the hold is reached, the drag is ours and nothing under it scrolls
 * or taps. Positions are local to this element.
 */
private fun Modifier.holdAndDrag(onStart: (Offset) -> Unit, onMove: (Offset) -> Unit, onEnd: () -> Unit): Modifier =
    pointerInput(Unit) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            val other = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                while (true) {
                    val c = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id } ?: return@withTimeoutOrNull true
                    // Let go (a tap) or moved off (a scroll): not ours.
                    if (!c.pressed || (c.position - down.position).getDistance() > viewConfiguration.touchSlop) return@withTimeoutOrNull true
                }
                @Suppress("UNREACHABLE_CODE") true
            }
            if (other != null) return@awaitEachGesture
            onStart(down.position)
            while (true) {
                val c = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id } ?: break
                c.consume()
                if (!c.pressed) break
                onMove(c.position)
            }
            onEnd()
        }
    }
