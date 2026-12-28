package com.julesmeister.staffless.audio

import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.abs

/**
 * A small pill floating over other apps while device sound records: a blinking dot, the time, Pause/Resume
 * and Stop. Drag it anywhere; tap the time to come back to the app. Needs "display over other apps".
 */
@SuppressLint("ClickableViewAccessibility")
class RecordBubble(private val context: Context, onPause: () -> Unit, onStop: () -> Unit) {
    private val wm = context.getSystemService(WindowManager::class.java)
    private fun dp(v: Float) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, context.resources.displayMetrics)

    private val dot = View(context).apply {
        background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(RED) }
    }
    private val blink = ObjectAnimator.ofFloat(dot, View.ALPHA, 1f, 0.25f).apply {
        duration = 700; repeatMode = ValueAnimator.REVERSE; repeatCount = ValueAnimator.INFINITE; start()
    }
    private val time = TextView(context).apply {
        text = "0:00"
        setTextColor(INK)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
    }
    private val pauseIcon = Glyph(Glyph.PAUSE, INK)
    private val pause = button(pauseIcon, SUNK, "Pause recording", onPause)
    private val stop = button(Glyph(Glyph.STOP, 0xFFFFFFFF.toInt()), RED, "Stop recording", onStop)

    private val root = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        val padV = dp(8f).toInt(); val padH = dp(14f).toInt()
        setPadding(padH, padV, dp(8f).toInt(), padV)
        background = GradientDrawable().apply {
            cornerRadius = dp(40f); setColor(PAPER); setStroke(dp(1f).toInt(), LINE)
        }
        elevation = dp(10f)
        addView(dot, LinearLayout.LayoutParams(dp(12f).toInt(), dp(12f).toInt()))
        addView(time, LinearLayout.LayoutParams(-2, -2).apply { marginStart = dp(10f).toInt(); marginEnd = dp(12f).toInt() })
        addView(pause, LinearLayout.LayoutParams(dp(44f).toInt(), dp(44f).toInt()))
        addView(stop, LinearLayout.LayoutParams(dp(44f).toInt(), dp(44f).toInt()).apply { marginStart = dp(6f).toInt() })
    }
    // A margin around the pill so its shadow isn't clipped.
    private val frame = FrameLayout(context).apply {
        val m = dp(12f).toInt()
        addView(root, FrameLayout.LayoutParams(-2, -2).apply { setMargins(m, m, m, m) })
    }

    private val params = WindowManager.LayoutParams(
        WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
        PixelFormat.TRANSLUCENT,
    ).apply {
        gravity = Gravity.TOP or Gravity.START
        x = dp(24f).toInt(); y = dp(120f).toInt()
    }
    private var shown = false

    init {
        // Drag by the dot and time; a tap there opens the app.
        var downX = 0f; var downY = 0f; var startX = 0; var startY = 0; var moved = false
        root.setOnTouchListener { _, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> { downX = e.rawX; downY = e.rawY; startX = params.x; startY = params.y; moved = false }
                MotionEvent.ACTION_MOVE -> {
                    val dx = e.rawX - downX; val dy = e.rawY - downY
                    if (moved || abs(dx) > dp(6f) || abs(dy) > dp(6f)) {
                        moved = true
                        params.x = startX + dx.toInt(); params.y = startY + dy.toInt()
                        if (shown) runCatching { wm.updateViewLayout(frame, params) }
                    }
                }
                MotionEvent.ACTION_UP -> if (!moved) openApp()
            }
            true
        }
    }

    private fun button(icon: Drawable, color: Int, label: String, onTap: () -> Unit) = ImageView(context).apply {
        background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(color) }
        setImageDrawable(icon)
        val p = dp(13f).toInt(); setPadding(p, p, p, p)
        contentDescription = label
        setOnClickListener { onTap() }
    }

    private fun openApp() {
        context.packageManager.getLaunchIntentForPackage(context.packageName)?.let {
            context.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT))
        }
    }

    fun show() {
        if (shown || !Settings.canDrawOverlays(context)) return
        shown = runCatching { wm.addView(frame, params) }.isSuccess
    }

    /** Called on the main thread when the time or the pause state changes. */
    fun update(seconds: Int, paused: Boolean) {
        time.text = "%d:%02d".format(seconds / 60, seconds % 60)
        if (paused != (pauseIcon.kind == Glyph.PLAY)) {
            pauseIcon.kind = if (paused) Glyph.PLAY else Glyph.PAUSE
            pause.contentDescription = if (paused) "Resume recording" else "Pause recording"
            pauseIcon.invalidateSelf()
            if (paused) { blink.pause(); dot.alpha = 1f; (dot.background as GradientDrawable).setColor(GREY) }
            else { (dot.background as GradientDrawable).setColor(RED); blink.resume() }
        }
    }

    fun hide() {
        blink.cancel()
        if (shown) runCatching { wm.removeView(frame) }
        shown = false
    }

    /** Pause bars, a play triangle, or a stop square, drawn so they look the same on every phone. */
    private class Glyph(var kind: Int, color: Int) : Drawable() {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }
        override fun draw(c: Canvas) {
            val b = bounds; val w = b.width().toFloat(); val h = b.height().toFloat()
            val r = w * 0.12f
            when (kind) {
                PAUSE -> {
                    c.drawRoundRect(RectF(b.left + w * 0.18f, b.top + h * 0.1f, b.left + w * 0.42f, b.bottom - h * 0.1f), r, r, paint)
                    c.drawRoundRect(RectF(b.left + w * 0.58f, b.top + h * 0.1f, b.left + w * 0.82f, b.bottom - h * 0.1f), r, r, paint)
                }
                PLAY -> c.drawPath(Path().apply {
                    moveTo(b.left + w * 0.22f, b.top + h * 0.08f); lineTo(b.right - w * 0.08f, b.top + h * 0.5f)
                    lineTo(b.left + w * 0.22f, b.bottom - h * 0.08f); close()
                }, paint)
                else -> c.drawRoundRect(RectF(b.left + w * 0.15f, b.top + h * 0.15f, b.right - w * 0.15f, b.bottom - h * 0.15f), r, r, paint)
            }
        }
        override fun setAlpha(alpha: Int) { paint.alpha = alpha }
        override fun setColorFilter(cf: ColorFilter?) { paint.colorFilter = cf }
        @Deprecated("Deprecated in Java") override fun getOpacity() = PixelFormat.TRANSLUCENT
        override fun getIntrinsicWidth() = -1
        override fun getIntrinsicHeight() = -1

        companion object { const val PAUSE = 0; const val PLAY = 1; const val STOP = 2 }
    }

    private companion object {
        const val PAPER = 0xF7FFFDF8.toInt()
        const val LINE = 0xFFE2D8C3.toInt()
        const val SUNK = 0xFFF3ECDD.toInt()
        const val INK = 0xFF1F1B16.toInt()
        const val RED = 0xFFC8431F.toInt()
        const val GREY = 0xFFB5AB99.toInt()
    }
}
