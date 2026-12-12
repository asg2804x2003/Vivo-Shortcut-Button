package com.shortcutgestures.app

import android.content.Context
import android.content.SharedPreferences

object Prefs {
    const val TIMEOUT = "timeout"
    const val STAY = "stay_listening"
    const val LAUNCHER_LISTENS = "launcher_listens"
    const val VIBRATE = "vibrate"
    const val HINTS = "show_hints"
    const val STRICTNESS = "draw_strictness"
    private const val SETUP_SEEN = "setup_seen"
    private const val DEFAULTS = "defaults_done"

    private fun sp(c: Context): SharedPreferences =
        c.getSharedPreferences("config", Context.MODE_PRIVATE)

    fun action(c: Context, key: String): ActionSpec? =
        ActionSpec.decode(sp(c).getString("a_$key", null))?.takeIf { it.type != ActionType.NONE }

    fun setAction(c: Context, key: String, spec: ActionSpec?) {
        val e = sp(c).edit()
        if (spec == null || spec.type == ActionType.NONE) e.remove("a_$key") else e.putString("a_$key", spec.encode())
        e.apply()
    }

    /** A sensible starting set; everything can be changed in settings. */
    fun ensureDefaults(c: Context) {
        val p = sp(c)
        if (p.getBoolean(DEFAULTS, false)) return
        val e = p.edit().putBoolean(DEFAULTS, true)
        fun d(t: Trigger, a: ActionType) = e.putString("a_${t.name}", ActionSpec(a).encode())
        d(Trigger.SINGLE_TAP, ActionType.MEDIA_PLAY_PAUSE)
        d(Trigger.DOUBLE_TAP, ActionType.CAMERA)
        d(Trigger.LONG_PRESS, ActionType.ASSISTANT)
        d(Trigger.TWO_FINGER_TAP, ActionType.RINGER_VIBRATE)
        d(Trigger.SWIPE_RIGHT, ActionType.MEDIA_NEXT)
        d(Trigger.SWIPE_LEFT, ActionType.MEDIA_PREVIOUS)
        d(Trigger.SWIPE_UP, ActionType.INTERNET_PANEL)
        d(Trigger.SHAKE, ActionType.FLASHLIGHT)
        e.apply()
    }

    fun bool(c: Context, key: String, def: Boolean) = sp(c).getBoolean(key, def)
    fun setBool(c: Context, key: String, v: Boolean) = sp(c).edit().putBoolean(key, v).apply()
    fun int(c: Context, key: String, def: Int) = sp(c).getInt(key, def)
    fun setInt(c: Context, key: String, v: Int) = sp(c).edit().putInt(key, v).apply()

    fun timeoutSec(c: Context) = int(c, TIMEOUT, 6)
    fun stayListening(c: Context) = bool(c, STAY, false)
    fun launcherListens(c: Context) = bool(c, LAUNCHER_LISTENS, true)
    fun vibrate(c: Context) = bool(c, VIBRATE, true)
    fun showHints(c: Context) = bool(c, HINTS, true)
    fun strictness(c: Context) = int(c, STRICTNESS, 1)
    fun drawThreshold(c: Context) = when (strictness(c)) {
        0 -> 1.5
        2 -> 4.0
        else -> 2.5
    }

    fun setupSeen(c: Context) = bool(c, SETUP_SEEN, false)
    fun markSetupSeen(c: Context) = setBool(c, SETUP_SEEN, true)
}
