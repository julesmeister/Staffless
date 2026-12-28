package com.julesmeister.staffless.audio

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioPlaybackCaptureConfiguration
import android.media.AudioRecord
import android.media.MediaRecorder
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

/** What to record. */
enum class Source(val label: String, val detail: String) {
    MIC("Microphone", "Your violin and the room around it."),
    DEVICE("This device", "Only sound the tablet plays: a video, a backing track, this app's playback. No room noise."),
    BOTH("Both", "Play along: the microphone and the tablet's sound mixed together."),
}

/** The recording in progress, for the screen to show. [hz] is the note heard now, if any. */
data class Live(val source: Source, val seconds: Double, val peaks: List<Float>, val hz: Double? = null)

/** Shared between the recording service and the screen. */
object RecordingSession {
    /** Longest recording, so editing stays quick and memory stays small. */
    const val MAX_SECONDS = 15 * 60

    internal val liveFlow = MutableStateFlow<Live?>(null)
    val live: StateFlow<Live?> = liveFlow

    /** The file just finished, for the screen to open. Cleared by the screen once taken. */
    val saved = MutableStateFlow<File?>(null)

    /** Why the last recording couldn't start or stopped early. Cleared by the screen. */
    val problem = MutableStateFlow<String?>(null)

    fun dir(context: Context): File = File(context.filesDir, "recordings").apply { mkdirs() }

    /** Device sound needs [projection] (the result of the screen-capture consent); the microphone alone doesn't. */
    fun start(context: Context, source: Source, projection: Pair<Int, Intent>? = null) {
        val i = Intent(context, RecordService::class.java).putExtra("source", source.name)
        if (projection != null) i.putExtra("code", projection.first).putExtra("data", projection.second)
        context.startForegroundService(i)
    }

    fun stop(context: Context) {
        context.startService(Intent(context, RecordService::class.java).setAction(RecordService.STOP))
    }
}

/**
 * Records in the foreground, so it carries on with the screen off. Android only allows capturing other
 * apps' sound from a foreground service holding a media projection, which is why this is a service at all.
 */
class RecordService : Service() {
    @Volatile private var running = false
    private var thread: Thread? = null
    private var projection: MediaProjection? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == STOP) { finish(); return START_NOT_STICKY }
        if (running) return START_NOT_STICKY
        val source = runCatching { Source.valueOf(intent?.getStringExtra("source") ?: "") }.getOrDefault(Source.MIC)

        var type = 0
        if (source != Source.DEVICE && Build.VERSION.SDK_INT >= 30) type = type or ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
        if (source != Source.MIC) type = type or ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
        try {
            startForeground(NOTE_ID, notification(source), type)
        } catch (e: Exception) {
            fail("Android didn't allow recording to start (${e.javaClass.simpleName}).")
            return START_NOT_STICKY
        }

        if (source != Source.MIC) {
            val code = intent?.getIntExtra("code", 0) ?: 0
            @Suppress("DEPRECATION")
            val data: Intent? = intent?.getParcelableExtra("data")
            val mp = data?.let { runCatching { getSystemService(MediaProjectionManager::class.java).getMediaProjection(code, it) }.getOrNull() }
            if (mp == null) { fail("Couldn't get permission to record this device's sound."); return START_NOT_STICKY }
            mp.registerCallback(object : MediaProjection.Callback() {
                override fun onStop() { finish() } // stopped from the system's cast/record tile
            }, Handler(Looper.getMainLooper()))
            projection = mp
        }

        val file = File(RecordingSession.dir(this), "Recording ${SimpleDateFormat("yyyy-MM-dd HH.mm.ss", Locale.US).format(Date())}.wav")
        running = true
        thread = Thread({ record(source, file) }, "staffless-recorder").also { it.start() }
        return START_NOT_STICKY
    }

    @SuppressLint("MissingPermission")
    private fun record(source: Source, file: File) {
        val fmt = AudioFormat.Builder().setSampleRate(CLIP_RATE).setEncoding(AudioFormat.ENCODING_PCM_16BIT)
            .setChannelMask(AudioFormat.CHANNEL_IN_MONO).build()
        val bufBytes = maxOf(AudioRecord.getMinBufferSize(CLIP_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT), CLIP_RATE)
        var mic: AudioRecord? = null
        var dev: AudioRecord? = null
        val out = runCatching { Wav.startStream(file) }.getOrNull()
        try {
            if (out == null) { RecordingSession.problem.value = "Couldn't create the recording file."; return }
            if (source != Source.DEVICE) {
                mic = AudioRecord.Builder().setAudioSource(MediaRecorder.AudioSource.MIC).setAudioFormat(fmt).setBufferSizeInBytes(bufBytes).build()
            }
            val mp = projection
            if (source != Source.MIC && mp != null) {
                val cfg = AudioPlaybackCaptureConfiguration.Builder(mp)
                    .addMatchingUsage(AudioAttributes.USAGE_MEDIA)
                    .addMatchingUsage(AudioAttributes.USAGE_GAME)
                    .addMatchingUsage(AudioAttributes.USAGE_UNKNOWN)
                    .build()
                dev = AudioRecord.Builder().setAudioFormat(fmt).setBufferSizeInBytes(bufBytes).setAudioPlaybackCaptureConfig(cfg).build()
            }
            if (listOfNotNull(mic, dev).any { it.state != AudioRecord.STATE_INITIALIZED } || (mic == null && dev == null)) {
                RecordingSession.problem.value = "The ${source.label.lowercase()} couldn't be opened. Another app may be using it."
                return
            }
            mic?.startRecording(); dev?.startRecording()

            val hop = ShortArray(2048)
            // Device sound arrives on its own clock: keep what's come in and mix it as the mic paces us.
            val pend = ShortArray(CLIP_RATE)
            var pendN = 0
            val bytes = ByteArray(hop.size * 2)
            val peaks = ArrayDeque<Float>()
            // The tuner's pitch detector on the last 4096 samples, smoothed like the tuner.
            val detector = PitchDetector(CLIP_RATE)
            val window = FloatArray(4096)
            val recent = ArrayDeque<Double>()
            var quiet = 0
            var total = 0L
            val max = RecordingSession.MAX_SECONDS.toLong() * CLIP_RATE
            while (running && total < max) {
                val n: Int
                if (mic != null) {
                    n = mic.read(hop, 0, hop.size)
                    if (n <= 0) continue
                    if (dev != null) {
                        val got = dev.read(pend, pendN, pend.size - pendN, AudioRecord.READ_NON_BLOCKING)
                        if (got > 0) pendN += got
                        val m = minOf(n, pendN)
                        for (i in 0 until m) hop[i] = (hop[i] + pend[i]).coerceIn(-32768, 32767).toShort()
                        System.arraycopy(pend, m, pend, 0, pendN - m)
                        pendN -= m
                        // Fell far behind (shouldn't happen): drop the backlog rather than drift.
                        if (pendN > CLIP_RATE / 4) pendN = 0
                    }
                } else {
                    n = dev!!.read(hop, 0, hop.size)
                    if (n <= 0) continue
                }
                var peak = 0
                for (i in 0 until n) {
                    val s = hop[i].toInt()
                    bytes[2 * i] = s.toByte(); bytes[2 * i + 1] = (s shr 8).toByte()
                    peak = maxOf(peak, abs(s))
                }
                out.write(bytes, 0, n * 2)
                total += n
                peaks.addLast(peak / 32768f)
                if (peaks.size > 300) peaks.removeFirst()
                System.arraycopy(window, n, window, 0, window.size - n)
                for (i in 0 until n) window[window.size - n + i] = hop[i] / 32768f
                val heard = detector.detect(window)
                if (heard != null) {
                    quiet = 0
                    recent.addLast(heard); if (recent.size > 3) recent.removeFirst()
                } else if (++quiet > 4) recent.clear()
                val hz = if (recent.isEmpty()) null else recent.sorted()[recent.size / 2]
                RecordingSession.liveFlow.value = Live(source, total.toDouble() / CLIP_RATE, peaks.toList(), hz)
            }
            if (total >= max) RecordingSession.problem.value = "Stopped at ${RecordingSession.MAX_SECONDS / 60} minutes, the longest a recording can be."
        } catch (e: Exception) {
            RecordingSession.problem.value = "Recording stopped: ${e.message ?: e.javaClass.simpleName}"
        } finally {
            listOfNotNull(mic, dev).forEach { runCatching { it.stop() }; it.release() }
            if (out != null) {
                runCatching { Wav.finish(out) }
                if (file.length() > 44 + CLIP_RATE / 5) RecordingSession.saved.value = file else file.delete()
            }
            RecordingSession.liveFlow.value = null
            Handler(Looper.getMainLooper()).post { finish() }
        }
    }

    private fun finish() {
        running = false
        projection?.stop()
        projection = null
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun fail(why: String) {
        RecordingSession.problem.value = why
        finish()
    }

    override fun onDestroy() {
        running = false
        thread?.join(1000)
        super.onDestroy()
    }

    private fun notification(source: Source): Notification {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL, "Recording", NotificationManager.IMPORTANCE_LOW))
        val stop = PendingIntent.getService(
            this, 1, Intent(this, RecordService::class.java).setAction(STOP), PendingIntent.FLAG_IMMUTABLE,
        )
        val open = packageManager.getLaunchIntentForPackage(packageName)?.let {
            PendingIntent.getActivity(this, 0, it, PendingIntent.FLAG_IMMUTABLE)
        }
        return Notification.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle("Recording")
            .setContentText(source.label)
            .setOngoing(true)
            .setContentIntent(open)
            .addAction(Notification.Action.Builder(null, "Stop", stop).build())
            .build()
    }

    companion object {
        const val STOP = "stop"
        private const val CHANNEL = "recording"
        private const val NOTE_ID = 7
    }
}
