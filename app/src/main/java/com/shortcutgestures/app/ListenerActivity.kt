package com.shortcutgestures.app

import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.gesture.GesturePoint
import android.graphics.Color
import android.graphics.Typeface
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import kotlin.math.abs
import kotlin.math.hypot

/**
 * The "listening" screen: opened by the Vivo shortcut button (via "open app" or the
 * app shortcut), it waits a few seconds for a gesture and runs the matching action.
 */
class ListenerActivity : Activity(), TouchCaptureView.Listener {

    private val handler = Handler(Looper.getMainLooper())
    private lateinit var capture: TouchCaptureView
    private lateinit var statusView: TextView
    private lateinit var hintsView: TextView
    private lateinit var progress: ProgressBar
    private lateinit var motion: MotionDetector

    private var totalMs = 6000L
    private var deadline = 0L
    private var done = false
    private var waitingForUnlock = false

    private val tick = object : Runnable {
        override fun run() {
            val now = SystemClock.uptimeMillis()
            // Never cut off a gesture that is still being drawn.
            if (capture.isTouching && deadline - now < 1500) deadline = now + 1500
            val left = deadline - now
            if (left <= 0) {
                close()
                return
            }
            progress.progress = (left * 1000 / totalMs).toInt().coerceIn(0, 1000)
            handler.postDelayed(this, 50)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
            )
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        Prefs.ensureDefaults(this)
        totalMs = Prefs.timeoutSec(this) * 1000L
        motion = MotionDetector(this) { onTrigger(it.name, it.label) }
        setContentView(buildUi())
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        // Button pressed again while already listening: start the countdown over.
        statusView.text = "Tap, swipe, draw or shake…"
        restartTimer()
    }

    override fun onResume() {
        super.onResume()
        hintsView.text = buildHints()
        motion.start()
        restartTimer()
    }

    override fun onPause() {
        super.onPause()
        motion.stop()
        handler.removeCallbacks(tick)
    }

    override fun onStop() {
        super.onStop()
        // Left the screen (home, screen off…): stop listening.
        if (!isChangingConfigurations && !isFinishing && !waitingForUnlock) finish()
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

    private fun close() {
        handler.removeCallbacks(tick)
        finish()
    }

    // ---- touch gestures -------------------------------------------------------------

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
        val minSwipe = 60 * resources.displayMetrics.density

        // A roughly straight line is a swipe.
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

        // Anything else: compare with the user's own drawn gestures.
        val match = DrawnGestures.recognize(this, points, Prefs.drawThreshold(this))
        if (match != null) {
            onTrigger(TriggerKeys.draw(match.first), "Drawing “${match.first}”")
        } else {
            statusView.text = "Drawing not recognised – try again"
            buzz(15)
            extend(2500)
        }
    }

    // ---- hardware keys ---------------------------------------------------------------

    private fun keyTrigger(keyCode: Int): Trigger? = when (keyCode) {
        KeyEvent.KEYCODE_VOLUME_UP -> Trigger.VOLUME_UP
        KeyEvent.KEYCODE_VOLUME_DOWN -> Trigger.VOLUME_DOWN
        else -> null
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        val t = keyTrigger(keyCode)
        if (t != null && Prefs.action(this, t.name) != null) {
            if (event.repeatCount == 0) fire(t)
            return true
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent): Boolean {
        val t = keyTrigger(keyCode)
        if (t != null && Prefs.action(this, t.name) != null) return true
        return super.onKeyUp(keyCode, event)
    }

    // ---- running actions ---------------------------------------------------------------

    private fun fire(t: Trigger) = onTrigger(t.name, t.label)

    private fun onTrigger(key: String, label: String) {
        if (done || isFinishing) return
        val spec = Prefs.action(this, key)
        if (spec == null) {
            statusView.text = "$label – nothing assigned"
            buzz(15)
            extend(2500)
            return
        }
        buzz(40)
        statusView.text = "$label → ${spec.describe(this)}"

        when {
            spec.type.accessibility -> {
                if (GlobalActionService.instance == null) {
                    statusView.text = "$label → needs the accessibility service (turn it on in settings)"
                    extend(3000)
                    return
                }
                // Close first so the listening screen isn't in the screenshot etc.
                done = true
                val app = applicationContext
                close()
                Handler(Looper.getMainLooper()).postDelayed({
                    ActionExecutor.run(app, spec)?.let { toast(app, it) }
                }, 450)
            }

            spec.type.launches && isLocked() -> {
                // Ask to unlock first, then open the app / camera / page.
                done = true
                waitingForUnlock = true
                getSystemService(KeyguardManager::class.java).requestDismissKeyguard(
                    this,
                    object : KeyguardManager.KeyguardDismissCallback() {
                        override fun onDismissSucceeded() = runAndClose(spec)
                        override fun onDismissCancelled() = close()
                        override fun onDismissError() = close()
                    }
                )
            }

            else -> {
                val stay = !spec.type.launches && Prefs.stayListening(this)
                if (!stay) done = true
                ActionExecutor.run(this, spec)?.let { toast(applicationContext, it) }
                if (stay) restartTimer() else close()
            }
        }
    }

    private fun runAndClose(spec: ActionSpec) {
        ActionExecutor.run(this, spec)?.let { toast(applicationContext, it) }
        close()
    }

    private fun isLocked() = getSystemService(KeyguardManager::class.java).isKeyguardLocked

    private fun toast(c: Context, msg: String) = Toast.makeText(c, msg, Toast.LENGTH_SHORT).show()

    private fun buzz(ms: Long) {
        if (!Prefs.vibrate(this)) return
        val v = getSystemService(Vibrator::class.java) ?: return
        if (v.hasVibrator()) v.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE))
    }

    // ---- UI ----------------------------------------------------------------------------

    private fun buildHints(): String {
        if (!Prefs.showHints(this)) return ""
        val lines = Trigger.entries.mapNotNull { t ->
            Prefs.action(this, t.name)?.let { "${t.label}  →  ${it.describe(this)}" }
        } + DrawnGestures.names(this).mapNotNull { n ->
            Prefs.action(this, TriggerKeys.draw(n))?.let { "Draw “$n”  →  ${it.describe(this)}" }
        }
        return lines.joinToString("\n")
    }

    private fun buildUi(): View {
        val density = resources.displayMetrics.density
        fun dp(v: Int) = (v * density).toInt()

        val root = FrameLayout(this).apply { setBackgroundColor(Color.argb(225, 12, 16, 24)) }

        capture = TouchCaptureView(this).also { it.listener = this }
        root.addView(capture, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))

        // Text in the middle is not clickable, so touches fall through to the capture view.
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(32), 0, dp(32), 0)
        }
        column.addView(TextView(this).apply {
            text = "Listening…"
            textSize = 30f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
        })
        statusView = TextView(this).apply {
            text = "Tap, swipe, draw or shake…"
            textSize = 16f
            setTextColor(Color.rgb(176, 190, 197))
            gravity = Gravity.CENTER
            setPadding(0, dp(8), 0, 0)
        }
        column.addView(statusView)
        progress = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 1000
            progress = 1000
            progressTintList = ColorStateList.valueOf(Color.rgb(100, 181, 246))
        }
        column.addView(progress, LinearLayout.LayoutParams(dp(220), dp(12)).apply {
            topMargin = dp(20)
            bottomMargin = dp(24)
        })
        hintsView = TextView(this).apply {
            textSize = 13f
            setTextColor(Color.rgb(144, 164, 174))
            gravity = Gravity.CENTER
            setLineSpacing(0f, 1.25f)
        }
        column.addView(hintsView)
        root.addView(column, FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT, Gravity.CENTER))

        val closeBtn = TextView(this).apply {
            text = "✕"
            textSize = 22f
            setTextColor(Color.WHITE)
            setPadding(dp(20), dp(12), dp(20), dp(12))
            setOnClickListener { close() }
        }
        root.addView(closeBtn, FrameLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT, Gravity.TOP or Gravity.START).apply {
            topMargin = dp(36)
        })
        val settingsBtn = TextView(this).apply {
            text = "⚙  Settings"
            textSize = 16f
            setTextColor(Color.WHITE)
            setPadding(dp(20), dp(14), dp(20), dp(14))
            setOnClickListener {
                done = true
                startActivity(
                    Intent(this@ListenerActivity, SettingsActivity::class.java)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
                close()
            }
        }
        root.addView(settingsBtn, FrameLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT, Gravity.TOP or Gravity.END).apply {
            topMargin = dp(36)
        })
        return root
    }
}
