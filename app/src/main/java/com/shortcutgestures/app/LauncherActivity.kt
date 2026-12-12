package com.shortcutgestures.app

import android.app.Activity
import android.content.Intent
import android.os.Bundle

/**
 * Invisible entry point for the app icon (and for Vivo's "open app" button option).
 * Opens the listener straight away once the app has been set up, otherwise settings.
 */
class LauncherActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Prefs.ensureDefaults(this)
        val target = if (Prefs.setupSeen(this) && Prefs.launcherListens(this)) {
            ListenerActivity::class.java
        } else {
            SettingsActivity::class.java
        }
        startActivity(Intent(this, target).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        finish()
    }
}
