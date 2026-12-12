package com.shortcutgestures.app

import android.annotation.SuppressLint
import android.content.Context
import android.gesture.GesturePoint
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.os.Handler
import android.os.Looper
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import kotlin.math.hypot
import kotlin.math.max

/**
 * Full-screen touch surface. Reports taps (1/2/3), long press, two-finger tap,
 * and any other finger movement as a stroke (swipe or drawing).
 */
class TouchCaptureView(context: Context) : View(context) {

    interface Listener {
        fun onTaps(count: Int) {}
        fun onLongPress() {}
        fun onTwoFingerTap() {}
        fun onStroke(points: List<GesturePoint>) {}
    }

    var listener: Listener? = null

    /** False in the gesture recorder: only strokes matter there. */
    var detectTaps = true

    var isTouching = false
        private set

    private val mainHandler = Handler(Looper.getMainLooper())
    private val slop = ViewConfiguration.get(context).scaledTouchSlop * 2f
    private val longPressMs = ViewConfiguration.getLongPressTimeout().toLong()
    private val multiTapMs = 320L

    private val points = ArrayList<GesturePoint>()
    private val path = Path()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(235, 100, 181, 246)
        style = Paint.Style.STROKE
        strokeWidth = 6f * resources.displayMetrics.density
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    private var downX = 0f
    private var downY = 0f
    private var moved = false
    private var maxPointers = 0
    private var longPressFired = false
    private var tapCount = 0

    private val tapRunnable = Runnable {
        val c = tapCount
        tapCount = 0
        if (c > 0) listener?.onTaps(c)
    }

    private val longPressRunnable = Runnable {
        if (isTouching && !moved && maxPointers == 1) {
            longPressFired = true
            tapCount = 0
            mainHandler.removeCallbacks(tapRunnable)
            listener?.onLongPress()
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                isTouching = true
                mainHandler.removeCallbacks(tapRunnable)
                points.clear()
                path.reset()
                downX = e.x
                downY = e.y
                moved = false
                maxPointers = 1
                longPressFired = false
                points.add(GesturePoint(e.x, e.y, e.eventTime))
                path.moveTo(e.x, e.y)
                if (detectTaps) mainHandler.postDelayed(longPressRunnable, longPressMs)
                invalidate()
            }

            MotionEvent.ACTION_POINTER_DOWN -> {
                maxPointers = max(maxPointers, e.pointerCount)
                mainHandler.removeCallbacks(longPressRunnable)
            }

            MotionEvent.ACTION_MOVE -> {
                if (maxPointers > 1) return true
                for (h in 0 until e.historySize) {
                    addMove(e.getHistoricalX(h), e.getHistoricalY(h), e.getHistoricalEventTime(h))
                }
                addMove(e.x, e.y, e.eventTime)
                invalidate()
            }

            MotionEvent.ACTION_UP -> {
                isTouching = false
                mainHandler.removeCallbacks(longPressRunnable)
                when {
                    longPressFired -> Unit
                    maxPointers >= 2 -> if (detectTaps && !moved) {
                        tapCount = 0
                        listener?.onTwoFingerTap()
                    }
                    !moved -> if (detectTaps) {
                        tapCount++
                        if (tapCount >= 3) {
                            tapRunnable.run()
                        } else {
                            mainHandler.postDelayed(tapRunnable, multiTapMs)
                        }
                    }
                    else -> {
                        tapCount = 0
                        listener?.onStroke(ArrayList(points))
                    }
                }
            }

            MotionEvent.ACTION_CANCEL -> {
                isTouching = false
                mainHandler.removeCallbacks(longPressRunnable)
            }
        }
        return true
    }

    private fun addMove(x: Float, y: Float, t: Long) {
        if (!moved && hypot(x - downX, y - downY) > slop) {
            moved = true
            mainHandler.removeCallbacks(longPressRunnable)
        }
        points.add(GesturePoint(x, y, t))
        path.lineTo(x, y)
    }

    fun clearDrawing() {
        path.reset()
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        canvas.drawPath(path, paint)
    }

    override fun onDetachedFromWindow() {
        mainHandler.removeCallbacksAndMessages(null)
        super.onDetachedFromWindow()
    }
}
