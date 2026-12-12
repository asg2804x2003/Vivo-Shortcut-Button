package com.shortcutgestures.app

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.SweepGradient
import android.os.SystemClock
import android.view.View
import androidx.core.graphics.ColorUtils
import kotlin.math.PI
import kotlin.math.min
import kotlin.math.sin

/** A small, softly pulsing, colour-shifting orb that means "listening". */
class OrbView(context: Context) : View(context) {

    private val palette = intArrayOf(
        Color.rgb(79, 195, 247), Color.rgb(124, 77, 255),
        Color.rgb(255, 64, 129), Color.rgb(100, 255, 218),
    )
    private val sweepColors = palette + palette[0]
    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val corePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val shinePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val matrix = Matrix()
    private val startedAt = SystemClock.uptimeMillis()

    private var flashColor = 0
    private var flashAt = 0L

    /** 1 = just started, 0 = about to time out. The orb dims slightly as time runs out. */
    var level = 1f

    fun success() = flash(Color.rgb(105, 240, 174))
    fun miss() = flash(Color.rgb(255, 82, 82))

    private fun flash(color: Int) {
        flashColor = color
        flashAt = SystemClock.uptimeMillis()
    }

    private fun cycleColor(t: Float): Int {
        val pos = (t * 0.35f) % palette.size
        val i = pos.toInt()
        return ColorUtils.blendARGB(palette[i], palette[(i + 1) % palette.size], pos - i)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val now = SystemClock.uptimeMillis()
        val t = (now - startedAt) / 1000f
        val cx = width / 2f
        val cy = height / 2f
        val base = min(width, height) / 2f
        if (base <= 0f) return

        val flashP = if (flashAt == 0L) 1f else ((now - flashAt) / 500f).coerceAtMost(1f)
        val flashing = flashP < 1f
        val flashAmt = if (flashing) sin(PI.toFloat() * flashP) else 0f

        val pulse = 1f + 0.07f * sin(t * 2f * PI.toFloat() * 0.8f)
        val coreR = base * 0.36f * pulse * (0.85f + 0.15f * level) * (1f + 0.3f * flashAmt)
        var glow = cycleColor(t)
        if (flashing) glow = ColorUtils.blendARGB(glow, flashColor, flashAmt)
        val glowAlpha = (0.55f + 0.25f * level + 0.2f * flashAmt).coerceAtMost(1f)

        glowPaint.shader = RadialGradient(
            cx, cy, base,
            intArrayOf(
                ColorUtils.setAlphaComponent(glow, (200 * glowAlpha).toInt()),
                ColorUtils.setAlphaComponent(glow, (70 * glowAlpha).toInt()),
                Color.TRANSPARENT,
            ),
            floatArrayOf(0.25f, 0.55f, 1f), Shader.TileMode.CLAMP,
        )
        canvas.drawCircle(cx, cy, base, glowPaint)

        val sweep = SweepGradient(cx, cy, sweepColors, null)
        matrix.setRotate(t * 120f, cx, cy)
        sweep.setLocalMatrix(matrix)
        corePaint.shader = sweep
        canvas.drawCircle(cx, cy, coreR, corePaint)
        if (flashing) {
            corePaint.shader = null
            corePaint.color = ColorUtils.setAlphaComponent(flashColor, (220 * flashAmt).toInt())
            canvas.drawCircle(cx, cy, coreR, corePaint)
        }

        shinePaint.shader = RadialGradient(
            cx - coreR * 0.25f, cy - coreR * 0.3f, coreR,
            intArrayOf(Color.argb(170, 255, 255, 255), Color.TRANSPARENT),
            null, Shader.TileMode.CLAMP,
        )
        canvas.drawCircle(cx, cy, coreR, shinePaint)

        postInvalidateOnAnimation()
    }
}
