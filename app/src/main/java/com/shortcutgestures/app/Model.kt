package com.shortcutgestures.app

import android.content.Context
import android.content.pm.PackageManager

/** Gestures the listening screen understands out of the box. */
enum class Trigger(val label: String) {
    BUTTON_AGAIN("Press the shortcut button again"),
    SINGLE_TAP("Single tap"),
    DOUBLE_TAP("Double tap"),
    TRIPLE_TAP("Triple tap"),
    LONG_PRESS("Long press"),
    TWO_FINGER_TAP("Two-finger tap"),
    SWIPE_UP("Swipe up"),
    SWIPE_DOWN("Swipe down"),
    SWIPE_LEFT("Swipe left"),
    SWIPE_RIGHT("Swipe right"),
    SHAKE("Shake phone"),
    FLIP_DOWN("Flip phone face down"),
    WAVE("Wave hand over top of screen"),
    VOLUME_UP("Volume up key"),
    VOLUME_DOWN("Volume down key"),
}

object TriggerKeys {
    private const val DRAW_PREFIX = "draw:"
    fun draw(name: String) = DRAW_PREFIX + name
}

enum class ArgKind { NONE, APP, URI, PHONE }

enum class ActionType(
    val label: String,
    val arg: ArgKind = ArgKind.NONE,
    /** Needs the optional accessibility service. */
    val accessibility: Boolean = false,
    /** Opens another screen, so the listener closes afterwards. */
    val launches: Boolean = false,
) {
    NONE("Do nothing"),
    FLASHLIGHT("Toggle flashlight"),
    RINGER_VIBRATE("Toggle ring / vibrate"),
    RINGER_CYCLE("Cycle ring → vibrate → silent"),
    DND("Toggle Do Not Disturb"),
    MEDIA_PLAY_PAUSE("Media: play / pause"),
    MEDIA_NEXT("Media: next track"),
    MEDIA_PREVIOUS("Media: previous track"),
    VOLUME_UP("Media volume up"),
    VOLUME_DOWN("Media volume down"),
    OPEN_APP("Open an app…", ArgKind.APP, launches = true),
    OPEN_LINK("Open link / deep link…", ArgKind.URI, launches = true),
    DIAL("Dial a number…", ArgKind.PHONE, launches = true),
    CAMERA("Open camera (photo)", launches = true),
    VIDEO_CAMERA("Open camera (video)", launches = true),
    ASSISTANT("Voice assistant", launches = true),
    INTERNET_PANEL("Wi-Fi / internet panel", launches = true),
    BLUETOOTH("Bluetooth settings", launches = true),
    HOME("Go to home screen", launches = true),
    SCREENSHOT("Take screenshot ★", accessibility = true),
    LOCK_SCREEN("Lock screen ★", accessibility = true),
    NOTIFICATIONS("Pull down notifications ★", accessibility = true),
    QUICK_SETTINGS("Open quick settings ★", accessibility = true),
    RECENTS("Recent apps ★", accessibility = true),
    POWER_MENU("Power menu ★", accessibility = true),
}

data class ActionSpec(val type: ActionType, val arg: String = "") {

    fun encode(): String = type.name + SEP + arg

    fun describe(ctx: Context): String = when (type.arg) {
        ArgKind.APP -> "Open " + appLabel(ctx, arg)
        ArgKind.URI -> "Open $arg"
        ArgKind.PHONE -> "Dial $arg"
        ArgKind.NONE -> type.label
    }

    companion object {
        private const val SEP = '\u001F'

        fun decode(s: String?): ActionSpec? {
            if (s.isNullOrEmpty()) return null
            val i = s.indexOf(SEP)
            val name = if (i < 0) s else s.substring(0, i)
            val type = ActionType.entries.firstOrNull { it.name == name } ?: return null
            return ActionSpec(type, if (i < 0) "" else s.substring(i + 1))
        }
    }
}

fun appLabel(ctx: Context, pkg: String): String = try {
    val pm = ctx.packageManager
    pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
} catch (e: PackageManager.NameNotFoundException) {
    pkg
}
