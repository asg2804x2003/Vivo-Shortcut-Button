package com.shortcutgestures.app

import android.accessibilityservice.AccessibilityService
import android.annotation.SuppressLint
import android.app.KeyguardManager
import android.content.Intent
import android.graphics.PixelFormat
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.view.KeyEvent
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent

/**
 * Optional accessibility service. It reads nothing on screen. It is used to:
 *  - press "global" buttons (screenshot, lock, notifications, recents…);
 *  - notice the shortcut button key, if the phone shares it with apps, and then show
 *    the listening orb on top of the lock screen.
 */
class GlobalActionService : AccessibilityService() {

    companion object {
        @Volatile
        var instance: GlobalActionService? = null
            private set

        private val IGNORED_KEYS = setOf(
            KeyEvent.KEYCODE_VOLUME_UP, KeyEvent.KEYCODE_VOLUME_DOWN, KeyEvent.KEYCODE_VOLUME_MUTE,
        )
    }

    private val mainHandler = Handler(Looper.getMainLooper())
    private var overlay: ListenerSession? = null
    private var lastButtonDown = 0L
    private var learner: ((Int, Int) -> Unit)? = null

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onUnbind(intent: Intent?): Boolean {
        removeOverlay()
        instance = null
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        removeOverlay()
        instance = null
        super.onDestroy()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}
    override fun onInterrupt() {}

    /** Settings uses this to find out which key the shortcut button sends. */
    fun learnKey(callback: ((keyCode: Int, scanCode: Int) -> Unit)?) {
        learner = callback
    }

    override fun onKeyEvent(e: KeyEvent): Boolean {
        learner?.let { cb ->
            if (e.action == KeyEvent.ACTION_DOWN && e.keyCode !in IGNORED_KEYS) {
                learner = null
                mainHandler.post { cb(e.keyCode, e.scanCode) }
            }
            return false
        }

        val cur = ListenerSession.current
        if (cur != null && cur.isOverlay &&
            (e.keyCode == KeyEvent.KEYCODE_VOLUME_UP || e.keyCode == KeyEvent.KEYCODE_VOLUME_DOWN)
        ) {
            return if (e.action == KeyEvent.ACTION_DOWN) cur.handleKeyDown(e.keyCode, e) else cur.handleKeyUp(e.keyCode)
        }

        if (e.action == KeyEvent.ACTION_DOWN && e.repeatCount == 0 && Prefs.isButtonKey(this, e.keyCode, e.scanCode)) {
            onShortcutButton()
        }
        return false // never swallow the button: the phone's own action still runs
    }

    private fun onShortcutButton() {
        val cur = ListenerSession.current
        if (cur != null) {
            // The listening screen opened by the phone gets the repeat press itself.
            if (cur.isOverlay) cur.buttonAgain()
            return
        }
        if (!Prefs.keyListens(this)) return
        if (!getSystemService(KeyguardManager::class.java).isKeyguardLocked) return
        val now = SystemClock.uptimeMillis()
        if (Prefs.keyPresses(this) == 2 && now - lastButtonDown > 450) {
            lastButtonDown = now
            return
        }
        lastButtonDown = 0
        showOverlay()
    }

    @SuppressLint("WakelockTimeout")
    private fun showOverlay() {
        if (overlay != null) return
        val pm = getSystemService(PowerManager::class.java)
        if (!pm.isInteractive) {
            @Suppress("DEPRECATION")
            pm.newWakeLock(
                PowerManager.SCREEN_BRIGHT_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP,
                "ShortcutGestures:wake"
            ).acquire(3000)
        }
        val wm = getSystemService(WindowManager::class.java)
        val session = ListenerSession(this, object : ListenerSession.Host {
            override fun closeSession() = removeOverlay()
            override fun runUnlocked(action: () -> Unit) = action()
        }, isOverlay = true)
        val lp = WindowManager.LayoutParams(
            MATCH_PARENT, MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON,
            PixelFormat.TRANSLUCENT
        )
        try {
            wm.addView(session.view, lp)
            overlay = session
            session.resume()
        } catch (e: Exception) {
            session.destroy()
        }
    }

    private fun removeOverlay() {
        val s = overlay ?: return
        overlay = null
        s.destroy()
        try {
            getSystemService(WindowManager::class.java).removeView(s.view)
        } catch (_: Exception) {
        }
    }
}
