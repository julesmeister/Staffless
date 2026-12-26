package com.julesmeister.staffless.ui.tuner

import android.Manifest
import android.annotation.SuppressLint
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.julesmeister.staffless.audio.Pitch
import com.julesmeister.staffless.audio.PitchDetector
import com.julesmeister.staffless.audio.Player
import com.julesmeister.staffless.audio.Tone
import com.julesmeister.staffless.ui.chart.stringColor
import com.julesmeister.staffless.ui.dialogColor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import kotlin.math.abs

private const val RATE = 44100

/** What the mic hears: the nearest note and how far off it is. */
private data class Heard(val midi: Int, val cents: Int, val hz: Double)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TunerSheet(onDismiss: () -> Unit) {
    val context = LocalContext.current
    var granted by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED)
    }
    var asked by remember { mutableStateOf(false) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it; asked = true }
    LaunchedEffect(Unit) { if (!granted) ask.launch(Manifest.permission.RECORD_AUDIO) }

    val player = remember { Player() }
    DisposableEffect(Unit) { onDispose { player.stop() } }
    var reference by remember { mutableStateOf<Char?>(null) }

    var heard by remember { mutableStateOf<Heard?>(null) }
    if (granted) LaunchedEffect(Unit) { listen { heard = it } }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = dialogColor(),
        tonalElevation = 0.dp,
    ) {
        Column(
            Modifier.fillMaxWidth().navigationBarsPadding().padding(start = 24.dp, end = 24.dp, bottom = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(Modifier.widthIn(max = 520.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Tuner", style = MaterialTheme.typography.titleLarge)
                if (!granted) {
                    Text(
                        "The tuner listens through the microphone. Nothing is recorded or saved.",
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center, modifier = Modifier.padding(top = 16.dp, bottom = 12.dp),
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
                } else {
                    Readout(heard)
                }
                Text(
                    "Reference tones",
                    style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 28.dp, bottom = 10.dp),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    listOf('G', 'D', 'A', 'E').forEach { s ->
                        val on = reference == s
                        val tone = stringColor(s)
                        Box(
                            Modifier.size(width = 64.dp, height = 48.dp).clip(RoundedCornerShape(24.dp))
                                .background(Brush.verticalGradient(listOf(lerp(tone, Color.White, if (on) 0.05f else 0.75f), lerp(tone, Color.White, if (on) 0f else 0.62f))))
                                .clickable {
                                    if (on) { player.stop(); reference = null } else {
                                        reference = s
                                        player.play(listOf(Tone(0.0, 3.0, Pitch.hz(Pitch.openStrings.getValue(s))))) { reference = null }
                                    }
                                }
                                .semantics { contentDescription = "Play open $s string" },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                s.toString(), fontSize = 20.sp, fontWeight = FontWeight.Bold,
                                color = if (on) Color.White else lerp(tone, Color.Black, 0.35f),
                            )
                        }
                    }
                }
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
            val stroke = androidx.compose.ui.graphics.drawscope.Stroke(w, cap = androidx.compose.ui.graphics.StrokeCap.Round)
            val path = androidx.compose.ui.graphics.Path().apply {
                moveTo(l, top); lineTo(l, bend)
                quadraticTo(l, bend + (r - l) / 2 + w, cx, bend + (r - l) / 2 + w)
                quadraticTo(r, bend + (r - l) / 2 + w, r, bend)
                lineTo(r, top)
            }
            drawPath(path, ink, style = stroke)
            drawLine(ink, Offset(cx, bend + (r - l) / 2 + w), Offset(cx, size.height * 0.94f), w, androidx.compose.ui.graphics.StrokeCap.Round)
        }
    }
    if (open) TunerSheet { open = false }
}

@Composable
private fun Readout(h: Heard?) {
    val cents = h?.cents ?: 0
    val good = Color(0xFF2E9D5B)
    val warn = Color(0xFFE09A1E)
    val bad = Color(0xFFD5533B)
    val colour by animateColorAsState(
        when {
            h == null -> MaterialTheme.colorScheme.outlineVariant
            abs(cents) <= 5 -> good
            abs(cents) <= 15 -> warn
            else -> bad
        },
        label = "tune",
    )
    val needle by animateFloatAsState(cents / 50f, spring(dampingRatio = 0.8f, stiffness = 300f), label = "needle")
    val openString = h?.midi?.let { m -> Pitch.openStrings.entries.firstOrNull { it.value == m }?.key }

    Row(Modifier.padding(top = 20.dp), verticalAlignment = Alignment.Bottom) {
        Text(
            h?.let { Pitch.name(it.midi) } ?: "–",
            fontSize = 72.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface, lineHeight = 72.sp,
        )
        if (h != null) Text(
            Pitch.octave(h.midi).toString(), style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(bottom = 12.dp, start = 2.dp),
        )
    }
    Text(
        when {
            h == null -> "Play a note"
            abs(cents) <= 5 -> if (openString != null) "$openString string in tune" else "In tune"
            cents < 0 -> "A bit low · ${-cents} cents"
            else -> "A bit high · $cents cents"
        },
        style = MaterialTheme.typography.titleMedium, color = if (h == null) MaterialTheme.colorScheme.onSurfaceVariant else colour,
    )

    // Cents meter: -50 to +50, the middle band is in tune.
    val track = MaterialTheme.colorScheme.surfaceContainerHigh
    val mid = MaterialTheme.colorScheme.onSurfaceVariant
    Canvas(Modifier.fillMaxWidth().height(44.dp).padding(top = 16.dp).semantics { contentDescription = "Tuning meter" }) {
        val y = size.height / 2
        val r = 8.dp.toPx()
        drawRoundRect(track, Offset(0f, y - r), Size(size.width, 2 * r), CornerRadius(r))
        val band = size.width * 0.05f // ±5 cents
        drawRoundRect(good.copy(alpha = 0.22f), Offset(size.width / 2 - band, y - r), Size(2 * band, 2 * r), CornerRadius(r))
        drawLine(mid.copy(alpha = 0.5f), Offset(size.width / 2, y - r - 4.dp.toPx()), Offset(size.width / 2, y + r + 4.dp.toPx()), 2.dp.toPx())
        if (h != null) {
            val x = size.width / 2 + needle.coerceIn(-1f, 1f) * (size.width / 2 - r)
            drawCircle(colour, r + 3.dp.toPx(), Offset(x, y))
            drawCircle(Color.White, 3.dp.toPx(), Offset(x, y))
        }
    }
    Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Text("Low", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(h?.let { "%.1f Hz".format(it.hz) } ?: "", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text("High", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Reads the mic until cancelled, reporting a smoothed note about 20 times a second. */
@SuppressLint("MissingPermission")
private suspend fun listen(onHeard: (Heard?) -> Unit) = withContext(Dispatchers.Default) {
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
                if (++silentFor > 20) { recent.clear(); withContext(Dispatchers.Main) { onHeard(null) } } // ~1 s of quiet
                continue
            }
            silentFor = 0
            recent.addLast(hz)
            if (recent.size > 5) recent.removeFirst()
            val smooth = recent.sorted()[recent.size / 2]
            val (midi, cents) = Pitch.nearest(smooth)
            withContext(Dispatchers.Main) { onHeard(Heard(midi, cents, smooth)) }
        }
    } finally {
        runCatching { rec.stop() }
        rec.release()
    }
}
