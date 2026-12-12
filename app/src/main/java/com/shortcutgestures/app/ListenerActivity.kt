package com.shortcutgestures.app

import android.app.Activity
import android.app.KeyguardManager
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.view.KeyEvent
import android.view.WindowManager

/**
 * Opened by the vivo shortcut button (via "open app" or the "Gesture listener" shortcut).
 * Shows a transparent window with a small glowing orb while it waits for a gesture.
 */
class ListenerActivity : Activity(), ListenerSession.Host {

    private var session: ListenerSession? = null
    private var waitingForUnlock = false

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

        val existing = ListenerSession.current
        if (existing != null && existing.isOverlay) {
            // The lock-screen listener (started from the detected button key) is already up.
            if (SystemClock.uptimeMillis() - existing.startedAt > 2500) existing.buttonAgain()
            finish()
            return
        }

        Prefs.ensureDefaults(this)
        val s = ListenerSession(this, this, isOverlay = false)
        session = s
        setContentView(s.view)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        // Shortcut button pressed again while listening: that's a gesture of its own.
        session?.buttonAgain()
    }

    override fun onResume() {
        super.onResume()
        session?.resume()
    }

    override fun onPause() {
        super.onPause()
        session?.pause()
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations && !isFinishing && !waitingForUnlock) finish()
    }

    override fun onDestroy() {
        session?.destroy()
        super.onDestroy()
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean =
        session?.handleKeyDown(keyCode, event) == true || super.onKeyDown(keyCode, event)

    override fun onKeyUp(keyCode: Int, event: KeyEvent): Boolean =
        session?.handleKeyUp(keyCode) == true || super.onKeyUp(keyCode, event)

    // ---- ListenerSession.Host ----

    override fun closeSession() {
        finish()
    }

    override fun runUnlocked(action: () -> Unit) {
        val km = getSystemService(KeyguardManager::class.java)
        if (!km.isKeyguardLocked) {
            action()
            return
        }
        waitingForUnlock = true
        km.requestDismissKeyguard(this, object : KeyguardManager.KeyguardDismissCallback() {
            override fun onDismissSucceeded() = action()
            override fun onDismissCancelled() = finish()
            override fun onDismissError() = finish()
        })
    }
}
