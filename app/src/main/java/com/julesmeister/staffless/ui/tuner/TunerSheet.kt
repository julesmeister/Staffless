package com.julesmeister.staffless.ui.tuner

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.julesmeister.staffless.audio.Adjust
import com.julesmeister.staffless.audio.Advice
import com.julesmeister.staffless.audio.Pitch
import com.julesmeister.staffless.audio.PitchDetector
import com.julesmeister.staffless.audio.Player
import com.julesmeister.staffless.audio.Tone
import com.julesmeister.staffless.audio.Tuning
import com.julesmeister.staffless.ui.chart.stringColor
import com.julesmeister.staffless.ui.dialogColor
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import com.julesmeister.staffless.ui.glass.liquidGlass
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.roundToInt

private const val RATE = 44100

private val Good = Color(0xFF2E9D5B)
private val Warn = Color(0xFFE09A1E)
private val Far = Color(0xFFD5533B)
private val Panel = Color(0xFF1F1B16)
private val Cream = Color(0xFFF3EAD8)
private val Amber = Color(0xFFFFB347)

/**
 * The tuner. Where the app has a window-wide overlay (tablet), it opens there as a frosted glass sheet
 * that blurs the chart, like the library panel; elsewhere as a regular bottom sheet.
 */
@Composable
fun TunerSheet(onDismiss: () -> Unit) {
    val host = com.julesmeister.staffless.ui.LocalOverlayHost.current
    if (host == null) {
        TunerPanel(onDismiss, null)
        return
    }
    DisposableEffect(host) {
        val c: @Composable (dev.chrisbanes.haze.HazeState) -> Unit = { h -> TunerPanel(onDismiss, h) }
        host.content = c
        onDispose { if (host.content === c) host.content = null }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TunerPanel(onDismiss: () -> Unit, haze: dev.chrisbanes.haze.HazeState?) {
    val context = LocalContext.current
    var granted by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED)
    }
    var asked by remember { mutableStateOf(false) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it; asked = true }
    LaunchedEffect(Unit) { if (!granted) ask.launch(Manifest.permission.RECORD_AUDIO) }

    val prefs = context.getSharedPreferences("staffless", Context.MODE_PRIVATE)
    // null = Auto: whichever string is nearest.
    var chosen by remember { mutableStateOf(prefs.getString("tunerString", null)?.firstOrNull()) }
    val player = remember { Player() }
    DisposableEffect(Unit) { onDispose { player.stop() } }
    var sounding by remember { mutableStateOf(false) }

    var hz by remember { mutableStateOf<Double?>(null) }
    if (granted) LaunchedEffect(Unit) { listen { hz = it } }
    val advice = hz?.let { Tuning.advise(it, chosen) }
    val target = advice?.string ?: chosen ?: 'A'

    // Frosted like the sidebar. Where the device can blur across windows (Android 12+ with blur on),
    // the chart behind the sheet is blurred and the sheet lets it glow through; otherwise the sheet
    // is a solid frosted white.
    val blurBehind = remember {
        android.os.Build.VERSION.SDK_INT >= 31 &&
            context.getSystemService(android.view.WindowManager::class.java)?.isCrossWindowBlurEnabled == true
    }
    val sheetShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    val dark = MaterialTheme.colorScheme.background.let { (it.red + it.green + it.blue) / 3f < 0.5f }
    val base = dialogColor()
    val frost = if (blurBehind) {
        Brush.verticalGradient(listOf(base.copy(alpha = if (dark) 0.78f else 0.82f), base.copy(alpha = if (dark) 0.68f else 0.7f)))
    } else {
        Brush.verticalGradient(listOf(base, lerp(base, MaterialTheme.colorScheme.surfaceContainer, if (dark) 0.3f else 0.5f)))
    }

    val body: @Composable () -> Unit = {
        Column(
            Modifier.fillMaxWidth().then(if (haze == null) Modifier.navigationBarsPadding() else Modifier).padding(start = 24.dp, end = 24.dp, bottom = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(Modifier.widthIn(max = 560.dp).fillMaxWidth()) {
                Text("Tuner", style = MaterialTheme.typography.titleLarge)
                Text(
                    "Pick the string you're tuning, then bow it open.",
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                StringPicker(chosen, Modifier.padding(top = 16.dp), haze) {
                    chosen = it
                    prefs.edit().putString("tunerString", it?.toString()).apply()
                    player.stop(); sounding = false
                }

                if (!granted) {
                    Column(
                        Modifier.fillMaxWidth().padding(top = 20.dp).clip(RoundedCornerShape(20.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerLow).padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            "The tuner listens through the microphone. Nothing is recorded or saved.",
                            style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center,
                            modifier = Modifier.padding(bottom = 12.dp),
                        )
                        Button({
                            if (asked) {
                                // Already refused once: Android won't ask again, so open the app's settings.
                                context.startActivity(
                                    android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                                        .setData(android.net.Uri.fromParts("package", context.packageName, null)),
                                )
                            } else ask.launch(Manifest.permission.RECORD_AUDIO)
                        }) { Text(if (asked) "Allow in settings" else "Allow microphone") }
                    }
                } else {
                    Heading(target, hz, Modifier.padding(top = 20.dp))
                    RadioDial(target, advice?.cents, Modifier.padding(top = 12.dp))
                    AdviceCard(advice, chosen, haze, Modifier.padding(top = 16.dp))
                }

                // Hear the string's note, to tune by ear or check the tuner.
                if (chosen != null) {
                    val tone = stringColor(target)
                    Row(
                        Modifier.padding(top = 16.dp).then(
                            if (haze != null) Modifier.liquidGlass(haze, RoundedCornerShape(50), carriesText = false, floating = true, sheen = false)
                            else Modifier
                        ).clip(RoundedCornerShape(50))
                            .background(
                                if (sounding) tone.copy(alpha = if (haze != null) 0.85f else 1f)
                                else tone.copy(alpha = if (haze != null) 0.22f else 0.14f)
                            )
                            .clickable {
                                if (sounding) { player.stop(); sounding = false } else {
                                    sounding = true
                                    player.play(listOf(Tone(0.0, 3.0, Pitch.hz(Pitch.openStrings.getValue(target))))) { sounding = false }
                                }
                            }
                            .padding(horizontal = 18.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val ink = if (sounding) Color.White else lerp(tone, Color.Black, 0.4f)
                        if (sounding) Box(Modifier.size(18.dp), contentAlignment = Alignment.Center) {
                            Box(Modifier.size(11.dp).background(ink, RoundedCornerShape(2.dp)))
                        } else Icon(Icons.Default.PlayArrow, null, Modifier.size(18.dp), tint = ink)
                        Text(
                            if (sounding) "Stop" else "Hear the open $target string",
                            style = MaterialTheme.typography.labelLarge, color = ink, modifier = Modifier.padding(start = 8.dp),
                        )
                    }
                }
            }
        }
    }

    if (haze != null) {
        GlassSheet(haze, onDismiss, body)
        return
    }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = sheetShape,
        containerColor = Color.Transparent,
        scrimColor = Color.Black.copy(alpha = if (blurBehind) 0.12f else 0.32f),
        tonalElevation = 0.dp,
        dragHandle = null,
    ) {
        Column(Modifier.fillMaxWidth().background(frost, sheetShape), horizontalAlignment = Alignment.CenterHorizontally) {
            Handle()
            if (blurBehind) {
                val view = androidx.compose.ui.platform.LocalView.current
                DisposableEffect(view) {
                    var v: android.view.ViewParent? = view.parent
                    while (v != null && v !is androidx.compose.ui.window.DialogWindowProvider) v = v.parent
                    (v as? androidx.compose.ui.window.DialogWindowProvider)?.window?.let { w ->
                        w.addFlags(android.view.WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
                        w.attributes = w.attributes.apply { blurBehindRadius = 60 }
                    }
                    onDispose {}
                }
            }
            body()
        }
    }
}

@Composable
private fun Handle() {
    Box(
        Modifier.padding(top = 14.dp, bottom = 10.dp).size(width = 36.dp, height = 4.dp)
            .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f), RoundedCornerShape(50)),
    )
}

/**
 * A frosted glass sheet drawn in the app's own window: it rises from the bottom over a light scrim and
 * blurs the chart behind it. Tap outside, press Back or drag it down to close.
 */
@Composable
private fun GlassSheet(haze: dev.chrisbanes.haze.HazeState, onDismiss: () -> Unit, content: @Composable () -> Unit) {
    val rise = remember { androidx.compose.animation.core.Animatable(1f) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var closing by remember { mutableStateOf(false) }
    val close: () -> Unit = {
        if (!closing) {
            closing = true
            scope.launch { rise.animateTo(1f, androidx.compose.animation.core.tween(180)); onDismiss() }
        }
    }
    LaunchedEffect(Unit) { rise.animateTo(0f, spring(dampingRatio = 0.9f, stiffness = 500f)) }
    androidx.activity.compose.BackHandler(onBack = close)
    val shape = RoundedCornerShape(28.dp)
    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier.fillMaxSize().graphicsLayer { alpha = 1f - rise.value }.background(Color.Black.copy(alpha = 0.22f))
                .clickable(interactionSource = null, indication = null, onClick = close),
        )
        Column(
            Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(12.dp)
                .widthIn(max = 640.dp).fillMaxWidth()
                .graphicsLayer { translationY = rise.value * (size.height + 40.dp.toPx()) }
                .liquidGlass(haze, shape, floating = true, sheen = false).clip(shape)
                .clickable(interactionSource = null, indication = null) {}
                .pointerInput(Unit) {
                    detectVerticalDragGestures(
                        onDragEnd = { if (rise.value > 0.25f) close() else scope.launch { rise.animateTo(0f) } },
                    ) { _, dy -> scope.launch { rise.snapTo((rise.value + dy / size.height).coerceIn(0f, 1f)) } }
                },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Handle()
            content()
        }
    }
}

/**
 * Auto, G, D, A, E as one segmented row. On glass ([haze] set) the track is a faint frosted strip and
 * the chosen string sits on a clear glass pill tinted with its chart colour; otherwise it fills solid.
 */
@Composable
private fun StringPicker(chosen: Char?, modifier: Modifier, haze: dev.chrisbanes.haze.HazeState? = null, onPick: (Char?) -> Unit) {
    val glass = haze != null
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
            .background(if (glass) Color.White.copy(alpha = 0.32f) else MaterialTheme.colorScheme.surfaceContainer)
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        (listOf<Char?>(null) + Pitch.openStrings.keys).forEach { s ->
            val on = s == chosen
            val tone = s?.let(::stringColor) ?: MaterialTheme.colorScheme.secondary
            val seg = RoundedCornerShape(12.dp)
            val fill = when {
                !on -> Modifier
                haze != null -> Modifier
                    .liquidGlass(haze, seg, carriesText = false, floating = true).clip(seg)
                    .background(Brush.verticalGradient(listOf(tone.copy(alpha = 0.30f), tone.copy(alpha = 0.42f))))
                else -> Modifier.clip(seg).background(Brush.verticalGradient(listOf(lerp(tone, Color.White, 0.12f), lerp(tone, Color.Black, 0.08f))))
            }
            // On glass the chosen label stays dark, in the string's colour, so it reads on the clear pill.
            val onInk = if (glass) lerp(tone, Color.Black, 0.45f) else Color.White
            Box(
                Modifier.weight(if (s == null) 1.3f else 1f).height(52.dp).then(fill).clip(seg)
                    .clickable { onPick(s) }
                    .semantics { contentDescription = if (s == null) "Auto: nearest string" else "Tune the $s string" },
                contentAlignment = Alignment.Center,
            ) {
                if (s == null) Text(
                    "Auto", style = MaterialTheme.typography.titleSmall,
                    color = if (on) onInk else MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = if (on && glass) FontWeight.Bold else null,
                ) else Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        s.toString(), fontSize = 22.sp, fontWeight = FontWeight.Bold,
                        color = if (on) onInk else lerp(tone, Color.Black, 0.3f),
                    )
                    Text(
                        Pitch.octave(Pitch.openStrings.getValue(s)).toString(), fontSize = 12.sp, fontWeight = FontWeight.Medium,
                        color = if (on) onInk.copy(alpha = 0.8f) else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 3.dp, start = 1.dp),
                    )
                }
            }
        }
    }
}

/** "A string · 440.0 Hz" on the left, what the mic hears on the right. */
@Composable
private fun Heading(target: Char, hz: Double?, modifier: Modifier) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
        Column(Modifier.weight(1f)) {
            Text("Target", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                "$target string · ${"%.1f".format(Pitch.hz(Pitch.openStrings.getValue(target)))} Hz",
                style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
            )
        }
        Column(horizontalAlignment = Alignment.End) {
            Text("Hearing", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                hz?.let { "%.1f Hz".format(it) } ?: "—",
                style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
                color = if (hz == null) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

/**
 * An old radio's tuning dial: a scale that slides past a fixed needle. The scale is marked in cents
 * around the target string (note names at each semitone), with the in-tune window lit green.
 * When the string comes up to pitch, the green window slides under the needle.
 */
@Composable
private fun RadioDial(target: Char, cents: Double?, modifier: Modifier) {
    val shown = (cents ?: 0.0).coerceIn(-400.0, 400.0).toFloat()
    val offset by animateFloatAsState(shown, spring(dampingRatio = 0.85f, stiffness = 120f), label = "dial")
    val inTune = cents != null && abs(cents) <= Tuning.IN_TUNE
    val needle by animateColorAsState(
        when {
            cents == null -> Cream.copy(alpha = 0.35f)
            inTune -> Good
            abs(cents) <= Tuning.FINE_RANGE -> Amber
            else -> Far
        },
        label = "needle",
    )
    val measurer = rememberTextMeasurer()
    val label = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.SemiBold, fontFamily = FontFamily.SansSerif, color = Cream)
    val small = TextStyle(fontSize = 10.sp, fontWeight = FontWeight.Medium, fontFamily = FontFamily.SansSerif, color = Cream.copy(alpha = 0.55f))
    val base = Pitch.openStrings.getValue(target)

    Canvas(
        modifier.fillMaxWidth().height(132.dp).clip(RoundedCornerShape(20.dp))
            .background(Brush.verticalGradient(listOf(Color(0xFF2E2822), Panel)))
            .semantics {
                contentDescription = when {
                    cents == null -> "Tuning dial, waiting for a note"
                    else -> "Tuning dial, ${abs(cents).roundToInt()} cents ${if (cents < 0) "low" else "high"}"
                }
            },
    ) {
        val cx = size.width / 2
        val perCent = size.width / 300f // ±150 cents visible
        val top = 18.dp.toPx()
        val baseY = size.height - 34.dp.toPx()
        fun x(c: Float) = cx + (c - offset) * perCent

        // In-tune window, lit like the station band on a radio.
        val wl = x(-Tuning.IN_TUNE.toFloat()); val wr = x(Tuning.IN_TUNE.toFloat())
        drawRoundRect(
            Brush.verticalGradient(listOf(Good.copy(alpha = 0.0f), Good.copy(alpha = if (inTune) 0.55f else 0.32f))),
            Offset(wl, top), Size(wr - wl, baseY - top), CornerRadius(4.dp.toPx()),
        )
        // Ticks every 5 cents, taller every 25, tallest with a note name at each semitone.
        val first = ((offset - 160) / 5).toInt() * 5
        var c = first
        while (c <= offset + 160) {
            val px = x(c.toFloat())
            val h = when {
                c % 100 == 0 -> 34.dp.toPx()
                c % 25 == 0 -> 20.dp.toPx()
                else -> 10.dp.toPx()
            }
            val a = if (c % 100 == 0) 0.95f else if (c % 25 == 0) 0.6f else 0.35f
            drawLine(Cream.copy(alpha = a), Offset(px, baseY - h), Offset(px, baseY), if (c % 100 == 0) 2.dp.toPx() else 1.dp.toPx())
            if (c % 100 == 0) {
                val m = base + c / 100
                val t = measurer.measure(Pitch.name(m) + Pitch.octave(m), if (c == 0) label.copy(color = Good, fontSize = 15.sp) else label)
                drawText(t, topLeft = Offset(px - t.size.width / 2f, baseY + 6.dp.toPx()))
            } else if (c % 50 == 0 && abs(c) <= 100) {
                // Half-semitone marks either side of the target: how far is far.
                val t = measurer.measure(if (c > 0) "+$c" else "$c", small)
                drawText(t, topLeft = Offset(px - t.size.width / 2f, baseY - h - t.size.height - 2.dp.toPx()))
            }
            c += 5
        }
        // Fade the ends into the panel, like the curved glass of a dial.
        drawRect(Brush.horizontalGradient(listOf(Panel, Panel.copy(alpha = 0f)), 0f, size.width * 0.16f), size = Size(size.width * 0.16f, size.height))
        drawRect(
            Brush.horizontalGradient(listOf(Panel.copy(alpha = 0f), Panel), size.width * 0.84f, size.width),
            topLeft = Offset(size.width * 0.84f, 0f), size = Size(size.width * 0.16f, size.height),
        )
        // The fixed needle: what you're playing right now.
        val nw = 3.dp.toPx()
        drawLine(needle.copy(alpha = 0.25f), Offset(cx, 8.dp.toPx()), Offset(cx, baseY + 2.dp.toPx()), nw * 3.5f, StrokeCap.Round)
        drawLine(needle, Offset(cx, 8.dp.toPx()), Offset(cx, baseY + 2.dp.toPx()), nw, StrokeCap.Round)
        val tri = Path().apply {
            moveTo(cx - 7.dp.toPx(), 4.dp.toPx()); lineTo(cx + 7.dp.toPx(), 4.dp.toPx()); lineTo(cx, 13.dp.toPx()); close()
        }
        drawPath(tri, needle)
        // Off the scale: an arrow showing which way the target is.
        if (cents != null && abs(cents) > 150) {
            val left = cents > 0 // target is to the left when you're sharp
            val ax = if (left) 14.dp.toPx() else size.width - 14.dp.toPx()
            val d = if (left) 1 else -1
            val ay = baseY - 50.dp.toPx()
            val arrow = Path().apply {
                moveTo(ax, ay); lineTo(ax + d * 10.dp.toPx(), ay - 8.dp.toPx()); lineTo(ax + d * 10.dp.toPx(), ay + 8.dp.toPx()); close()
            }
            drawPath(arrow, Good)
        }
    }
    Row(Modifier.fillMaxWidth().padding(top = 6.dp, start = 4.dp, end = 4.dp)) {
        Text("♭ Too low", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.weight(1f))
        Text(
            cents?.let { if (abs(it) <= Tuning.IN_TUNE) "In tune" else "${abs(it).roundToInt()} cents ${if (it < 0) "low" else "high"}" } ?: "",
            style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold,
            color = when {
                cents == null -> MaterialTheme.colorScheme.onSurfaceVariant
                abs(cents) <= Tuning.IN_TUNE -> Good
                abs(cents) <= Tuning.FINE_RANGE -> Color(0xFFB0700A)
                else -> Far
            },
        )
        Spacer(Modifier.weight(1f))
        Text("Too high ♯", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** What to turn, which way, and why: peg for big moves, the fine tuner at the tailpiece for small ones. */
@Composable
private fun AdviceCard(a: Advice?, chosen: Char?, haze: dev.chrisbanes.haze.HazeState?, modifier: Modifier) {
    val (title, body, note) = when {
        a == null -> Triple(
            if (chosen != null) "Bow the open $chosen string" else "Bow any open string",
            "Play it long and steady, close to the tablet. Let the string ring without fingers.",
            null,
        )
        a.adjust == Adjust.IN_TUNE -> Triple("In tune", "Leave the ${a.string} string as it is and move on to the next one.", null)
        a.adjust == Adjust.FINE_TUNER -> Triple(
            "Use the fine tuner",
            if (a.low) "A little low. Turn the small screw on the tailpiece clockwise to tighten it."
            else "A little high. Turn the small screw on the tailpiece anticlockwise to loosen it.",
            "No fine tuner on this string? Use the peg in very small turns.",
        )
        a.adjust == Adjust.PEG -> Triple(
            "Use the peg",
            if (a.low) "Too low for the fine tuner. Turn the peg to tighten, pushing it into the pegbox as you turn so it holds."
            else "Too high for the fine tuner. Loosen with the peg to just below the note, then bring it back up.",
            "Then finish with the fine tuner once the dial is close.",
        )
        else -> Triple(
            "That doesn't sound like the ${a.string} string",
            "Check you're bowing ${a.string}. If it is, the string is very slack: tighten slowly with the peg, a little at a time.",
            null,
        )
    }
    val accent = when (a?.adjust) {
        null -> MaterialTheme.colorScheme.onSurfaceVariant
        Adjust.IN_TUNE -> Good
        Adjust.FINE_TUNER -> Color(0xFFB0700A)
        else -> Far
    }
    Row(
        modifier.fillMaxWidth().then(
            if (haze != null) Modifier.liquidGlass(haze, RoundedCornerShape(20.dp), carriesText = true, floating = true, sheen = false)
                .clip(RoundedCornerShape(20.dp)).background(accent.copy(alpha = 0.06f))
            else Modifier.clip(RoundedCornerShape(20.dp)).background(MaterialTheme.colorScheme.surfaceContainerLow)
        ).padding(16.dp),
        verticalAlignment = Alignment.Top,
    ) {
        AdviceIcon(a, accent)
        Column(Modifier.weight(1f).padding(start = 14.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = accent)
            Text(body, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 2.dp))
            if (note != null) Text(
                note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 6.dp),
            )
        }
    }
}

/** A tick when in tune; otherwise a turning arrow: clockwise to tighten, anticlockwise to loosen. */
@Composable
private fun AdviceIcon(a: Advice?, accent: Color) {
    Canvas(Modifier.size(44.dp).clip(RoundedCornerShape(50)).background(accent.copy(alpha = 0.14f))) {
        val w = 3.dp.toPx()
        val c = Offset(size.width / 2, size.height / 2)
        when {
            a == null -> {
                // A simple bow: one long stroke.
                drawLine(accent, Offset(size.width * 0.25f, size.height * 0.7f), Offset(size.width * 0.75f, size.height * 0.3f), w, StrokeCap.Round)
            }
            a.adjust == Adjust.IN_TUNE -> {
                val p = Path().apply {
                    moveTo(size.width * 0.3f, size.height * 0.52f); lineTo(size.width * 0.45f, size.height * 0.66f); lineTo(size.width * 0.72f, size.height * 0.36f)
                }
                drawPath(p, accent, style = Stroke(w, cap = StrokeCap.Round))
            }
            else -> {
                val r = size.width * 0.26f
                val clockwise = a.low
                // A 280° arc with an arrowhead at its end.
                val start = -90f + 40f
                drawArc(accent, start, 280f, false, Offset(c.x - r, c.y - r), Size(2 * r, 2 * r), style = Stroke(w, cap = StrokeCap.Round))
                val endDeg = if (clockwise) start + 280f else start
                val rad = Math.toRadians(endDeg.toDouble())
                val tip = Offset(c.x + r * kotlin.math.cos(rad).toFloat(), c.y + r * kotlin.math.sin(rad).toFloat())
                // Tangent direction of travel.
                val dir = if (clockwise) rad + Math.PI / 2 else rad - Math.PI / 2
                val back1 = dir + Math.PI * 0.8
                val back2 = dir - Math.PI * 0.8
                val len = 7.dp.toPx()
                val head = Path().apply {
                    moveTo(tip.x + len * 0.5f * kotlin.math.cos(dir).toFloat(), tip.y + len * 0.5f * kotlin.math.sin(dir).toFloat())
                    lineTo(tip.x + len * kotlin.math.cos(back1).toFloat(), tip.y + len * kotlin.math.sin(back1).toFloat())
                    lineTo(tip.x + len * kotlin.math.cos(back2).toFloat(), tip.y + len * kotlin.math.sin(back2).toFloat())
                    close()
                }
                drawPath(head, accent)
            }
        }
    }
}

/** A tuning-fork button that opens the tuner, for top bars. */
@Composable
fun TunerButton() {
    var open by remember { mutableStateOf(false) }
    androidx.compose.material3.IconButton({ open = true }) {
        val ink = androidx.compose.material3.LocalContentColor.current
        Canvas(Modifier.size(22.dp).semantics { contentDescription = "Tuner" }) {
            val w = 2.2.dp.toPx()
            val cx = size.width / 2
            val l = cx - size.width * 0.2f
            val r = cx + size.width * 0.2f
            val top = size.height * 0.08f
            val bend = size.height * 0.5f
            val path = Path().apply {
                moveTo(l, top); lineTo(l, bend)
                quadraticTo(l, bend + (r - l) / 2 + w, cx, bend + (r - l) / 2 + w)
                quadraticTo(r, bend + (r - l) / 2 + w, r, bend)
                lineTo(r, top)
            }
            drawPath(path, ink, style = Stroke(w, cap = StrokeCap.Round))
            drawLine(ink, Offset(cx, bend + (r - l) / 2 + w), Offset(cx, size.height * 0.94f), w, StrokeCap.Round)
        }
    }
    if (open) TunerSheet { open = false }
}

/** Reads the mic until cancelled, reporting a smoothed frequency about 20 times a second (null after ~1 s of quiet). */
@SuppressLint("MissingPermission")
private suspend fun listen(onHeard: (Double?) -> Unit) = withContext(Dispatchers.Default) {
    val size = 4096
    val minBuf = AudioRecord.getMinBufferSize(RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
    val rec = runCatching {
        AudioRecord(MediaRecorder.AudioSource.MIC, RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, maxOf(minBuf, size * 2))
    }.getOrNull() ?: return@withContext
    if (rec.state != AudioRecord.STATE_INITIALIZED) { rec.release(); return@withContext }
    val detector = PitchDetector(RATE, size)
    val window = FloatArray(size)
    val hop = ShortArray(2048)
    val recent = ArrayDeque<Double>()
    var silentFor = 0
    try {
        rec.startRecording()
        while (isActive) {
            val n = rec.read(hop, 0, hop.size)
            if (n <= 0) continue
            System.arraycopy(window, n, window, 0, size - n)
            for (i in 0 until n) window[size - n + i] = hop[i] / 32768f
            val hz = detector.detect(window)
            if (hz == null) {
                if (++silentFor > 20) { recent.clear(); withContext(Dispatchers.Main) { onHeard(null) } }
                continue
            }
            silentFor = 0
            recent.addLast(hz)
            if (recent.size > 5) recent.removeFirst()
            val smooth = recent.sorted()[recent.size / 2]
            withContext(Dispatchers.Main) { onHeard(smooth) }
        }
    } finally {
        runCatching { rec.stop() }
        rec.release()
    }
}
