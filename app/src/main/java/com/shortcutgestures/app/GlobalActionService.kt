package com.shortcutgestures.app

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.view.accessibility.AccessibilityEvent

/**
 * Optional accessibility service. It reads nothing; it only exists so the app can
 * press "global" buttons for you (screenshot, lock, notifications, recents…).
 */
class GlobalActionService : AccessibilityService() {

    companion object {
        @Volatile
        var instance: GlobalActionService? = null
            private set
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onUnbind(intent: Intent?): Boolean {
        instance = null
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        instance = null
        super.onDestroy()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}
    override fun onInterrupt() {}
}
