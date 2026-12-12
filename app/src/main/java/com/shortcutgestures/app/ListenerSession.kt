package com.shortcutgestures.app

import android.app.KeyguardManager
import android.content.Context
import android.gesture.GesturePoint
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.animation.OvershootInterpolator
import android.widget.FrameLayout
import android.widget.Toast
import kotlin.math.abs
import kotlin.math.hypot

/**
 * One listening session: an invisible full-screen touch layer plus a small glowing orb.
 * Hosted either by [ListenerActivity] (normal case) or by [GlobalActionService] as a
 * lock-screen overlay when the shortcut button key is detected directly.
 */
class ListenerSession(
    private val ctx: Context,
    private val host: Host,
    val isOverlay: Boolean,
) : TouchCaptureView.Listener {

    interface Host {
        fun closeSession()
        /** Run [action] (which opens another screen) once the phone is unlocked. */
        fun runUnlocked(action: () -> Unit)
    }

    companion object {
        @Volatile
        var current: ListenerSession? = null
            private set
    }

    val view: View
    val startedAt = SystemClock.uptimeMillis()

    private val handler = Handler(Looper.getMainLooper())
    private val capture = TouchCaptureView(ctx)
    private val orb = OrbView(ctx)
    private val motion = MotionDetector(ctx) { fire(it) }
    private val totalMs = Prefs.timeoutSec(ctx) * 1000L
    private var deadline = 0L
    private var done = false

    private val tick = object : Runnable {
        override fun run() {
            val now = SystemClock.uptimeMillis()
            // Never cut off a gesture that is still being drawn.
            if (capture.isTouching && deadline - now < 1500) deadline = now + 1500
            val left = deadline - now
            if (left <= 0) {
                finishSession()
                return
            }
            orb.level = left.toFloat() / totalMs
            handler.postDelayed(this, 100)
        }
    }

    init {
        val d = ctx.resources.displayMetrics.density
        val size = (130 * d).toInt()
        capture.listener = this
        val root = FrameLayout(ctx)
        root.addView(capture, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        root.addView(orb, FrameLayout.LayoutParams(size, size, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply {
            bottomMargin = (56 * d).toInt()
        })
        orb.scaleX = 0.3f
        orb.scaleY = 0.3f
        orb.alpha = 0f
        orb.animate().scaleX(1f).scaleY(1f).alpha(1f).setDuration(260)
            .setInterpolator(OvershootInterpolator()).start()
        view = root
        current = this
    }

    fun resume() {
        if (done) return
        motion.start()
        restartTimer()
    }

    fun pause() {
        motion.stop()
        handler.removeCallbacks(tick)
    }

    fun destroy() {
        pause()
        done = true
        if (current === this) current = null
    }

    /** The shortcut button was pressed again while already listening. */
    fun buttonAgain() {
        if (SystemClock.uptimeMillis() - startedAt < 700) return // still the press that opened us
        fire(Trigger.BUTTON_AGAIN)
    }

    private fun restartTimer() {
        deadline = SystemClock.uptimeMillis() + totalMs
        handler.removeCallbacks(tick)
        handler.post(tick)
    }

    private fun extend(ms: Long) {
        val now = SystemClock.uptimeMillis()
        if (deadline - now < ms) deadline = now + ms
    }

    private fun finishSession(then: (() -> Unit)? = null) {
        if (current === this) current = null
        done = true
        pause()
        orb.animate().cancel()
        orb.animate().scaleX(0.2f).scaleY(0.2f).alpha(0f).setDuration(180).withEndAction {
            host.closeSession()
            then?.invoke()
        }.start()
    }

    // ---- touch ---------------------------------------------------------------------

    override fun onTaps(count: Int) = when (count) {
        1 -> fire(Trigger.SINGLE_TAP)
        2 -> fire(Trigger.DOUBLE_TAP)
        else -> fire(Trigger.TRIPLE_TAP)
    }

    override fun onLongPress() = fire(Trigger.LONG_PRESS)
    override fun onTwoFingerTap() = fire(Trigger.TWO_FINGER_TAP)

    override fun onStroke(points: List<GesturePoint>) {
        if (points.size < 2) return
        val first = points.first()
        val last = points.last()
        val dx = last.x - first.x
        val dy = last.y - first.y
        val straight = hypot(dx, dy)
        var length = 0f
        for (i in 1 until points.size) {
            length += hypot(points[i].x - points[i - 1].x, points[i].y - points[i - 1].y)
        }
        val minSwipe = 60 * ctx.resources.displayMetrics.density
        if (straight >= minSwipe && length / straight < 1.25f) {
            fire(
                if (abs(dx) > abs(dy)) {
                    if (dx > 0) Trigger.SWIPE_RIGHT else Trigger.SWIPE_LEFT
                } else {
                    if (dy > 0) Trigger.SWIPE_DOWN else Trigger.SWIPE_UP
                }
            )
            return
        }
        val match = DrawnGestures.recognize(ctx, points, Prefs.drawThreshold(ctx))
        if (match != null) onTrigger(TriggerKeys.draw(match.first)) else miss()
    }

    // ---- keys ----------------------------------------------------------------------

    private fun keyTrigger(keyCode: Int): Trigger? = when (keyCode) {
        KeyEvent.KEYCODE_VOLUME_UP -> Trigger.VOLUME_UP
        KeyEvent.KEYCODE_VOLUME_DOWN -> Trigger.VOLUME_DOWN
        else -> null
    }

    /** Returns true if the key was used (so the system volume shouldn't change). */
    fun handleKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        val t = keyTrigger(keyCode) ?: return false
        if (Prefs.action(ctx, t.name) == null) return false
        if (event.repeatCount == 0) fire(t)
        return true
    }

    fun handleKeyUp(keyCode: Int): Boolean {
        val t = keyTrigger(keyCode) ?: return false
        return Prefs.action(ctx, t.name) != null
    }

    // ---- actions -------------------------------------------------------------------

    private fun fire(t: Trigger) = onTrigger(t.name)

    private fun miss() {
        orb.miss()
        buzz(15)
        extend(2500)
    }

    private fun onTrigger(key: String) {
        if (done) return
        val spec = Prefs.action(ctx, key)
        if (spec == null) {
            miss()
            return
        }
        orb.success()
        buzz(40)

        when {
            spec.type.accessibility -> {
                if (GlobalActionService.instance == null) {
                    toast("Turn on the accessibility service in Shortcut Gestures settings")
                    miss()
                    return
                }
                // Close first so the orb isn't in the screenshot, etc.
                val app = ctx.applicationContext
                finishSession {
                    Handler(Looper.getMainLooper()).postDelayed({
                        ActionExecutor.run(app, spec)?.let { msg -> toast(msg) }
                    }, 300)
                }
            }

            spec.type.launches -> {
                done = true
                pause()
                host.runUnlocked {
                    ActionExecutor.run(ctx, spec)?.let { toast(it) }
                    finishSession()
                }
            }

            else -> {
                ActionExecutor.run(ctx, spec)?.let { toast(it) }
                if (Prefs.stayListening(ctx)) restartTimer() else finishSession()
            }
        }
    }

    private fun toast(msg: String) =
        Toast.makeText(ctx.applicationContext, msg, Toast.LENGTH_SHORT).show()

    private fun buzz(ms: Long) {
        if (!Prefs.vibrate(ctx)) return
        val v = ctx.getSystemService(Vibrator::class.java) ?: return
        if (v.hasVibrator()) v.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE))
    }

    fun isLocked() = ctx.getSystemService(KeyguardManager::class.java).isKeyguardLocked
}
