package com.shortcutgestures.app

import android.accessibilityservice.AccessibilityService
import android.app.NotificationManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.provider.Settings
import android.view.KeyEvent

object ActionExecutor {

    /** Runs the action. Returns a short message to show the user, or null. */
    fun run(ctx: Context, spec: ActionSpec): String? = try {
        perform(ctx, spec)
    } catch (e: ActivityNotFoundException) {
        "No app on this phone can do that"
    } catch (e: SecurityException) {
        "Not allowed: ${e.message ?: "missing permission"}"
    } catch (e: Exception) {
        "Failed: ${e.message ?: e.javaClass.simpleName}"
    }

    private fun perform(ctx: Context, spec: ActionSpec): String? {
        val am = ctx.getSystemService(AudioManager::class.java)
        return when (spec.type) {
            ActionType.NONE -> null
            ActionType.FLASHLIGHT -> Torch.toggle(ctx)

            ActionType.RINGER_VIBRATE -> ringer(
                ctx, am,
                if (am.ringerMode == AudioManager.RINGER_MODE_NORMAL) AudioManager.RINGER_MODE_VIBRATE
                else AudioManager.RINGER_MODE_NORMAL
            )

            ActionType.RINGER_CYCLE -> ringer(
                ctx, am,
                when (am.ringerMode) {
                    AudioManager.RINGER_MODE_NORMAL -> AudioManager.RINGER_MODE_VIBRATE
                    AudioManager.RINGER_MODE_VIBRATE -> AudioManager.RINGER_MODE_SILENT
                    else -> AudioManager.RINGER_MODE_NORMAL
                }
            )

            ActionType.DND -> {
                val nm = ctx.getSystemService(NotificationManager::class.java)
                if (!nm.isNotificationPolicyAccessGranted) {
                    "Grant Do Not Disturb access in Shortcut Gestures settings"
                } else if (nm.currentInterruptionFilter == NotificationManager.INTERRUPTION_FILTER_ALL) {
                    nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_PRIORITY)
                    "Do Not Disturb on"
                } else {
                    nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_ALL)
                    "Do Not Disturb off"
                }
            }

            ActionType.MEDIA_PLAY_PAUSE -> media(am, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, "Play / pause")
            ActionType.MEDIA_NEXT -> media(am, KeyEvent.KEYCODE_MEDIA_NEXT, "Next track")
            ActionType.MEDIA_PREVIOUS -> media(am, KeyEvent.KEYCODE_MEDIA_PREVIOUS, "Previous track")
            ActionType.VOLUME_UP -> {
                am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_RAISE, AudioManager.FLAG_SHOW_UI); null
            }
            ActionType.VOLUME_DOWN -> {
                am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI); null
            }

            ActionType.OPEN_APP -> {
                val i = ctx.packageManager.getLaunchIntentForPackage(spec.arg)
                    ?: return "App not installed: ${spec.arg}"
                start(ctx, i)
            }
            ActionType.OPEN_LINK -> {
                val link = spec.arg.trim()
                val i = if (link.startsWith("intent:")) Intent.parseUri(link, Intent.URI_INTENT_SCHEME)
                else Intent(Intent.ACTION_VIEW, Uri.parse(link))
                start(ctx, i)
            }
            ActionType.DIAL -> start(ctx, Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + Uri.encode(spec.arg))))
            ActionType.CAMERA -> start(ctx, Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA))
            ActionType.VIDEO_CAMERA -> start(ctx, Intent(MediaStore.INTENT_ACTION_VIDEO_CAMERA))
            ActionType.ASSISTANT -> start(ctx, Intent(Intent.ACTION_VOICE_COMMAND))
            ActionType.INTERNET_PANEL -> start(
                ctx,
                if (Build.VERSION.SDK_INT >= 29) Intent(Settings.Panel.ACTION_INTERNET_CONNECTIVITY)
                else Intent(Settings.ACTION_WIFI_SETTINGS)
            )
            ActionType.BLUETOOTH -> start(ctx, Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
            ActionType.HOME -> start(ctx, Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME))

            ActionType.SCREENSHOT, ActionType.LOCK_SCREEN, ActionType.NOTIFICATIONS,
            ActionType.QUICK_SETTINGS, ActionType.RECENTS, ActionType.POWER_MENU -> global(spec.type)
        }
    }

    private fun start(ctx: Context, intent: Intent): String? {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        ctx.startActivity(intent)
        return null
    }

    @Suppress("UNUSED_PARAMETER")
    private fun media(am: AudioManager, code: Int, msg: String): String? {
        am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
        am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
        return null
    }

    private fun ringer(ctx: Context, am: AudioManager, mode: Int): String {
        try {
            am.ringerMode = mode
        } catch (e: SecurityException) {
            return "Grant Do Not Disturb access in Shortcut Gestures settings to use silent mode"
        }
        return when (am.ringerMode) {
            AudioManager.RINGER_MODE_NORMAL -> "Ring"
            AudioManager.RINGER_MODE_VIBRATE -> "Vibrate"
            else -> "Silent"
        }
    }

    private fun global(type: ActionType): String? {
        val svc = GlobalActionService.instance
            ?: return "Turn on the accessibility service in Shortcut Gestures settings"
        val action = when (type) {
            ActionType.SCREENSHOT -> if (Build.VERSION.SDK_INT >= 28) AccessibilityService.GLOBAL_ACTION_TAKE_SCREENSHOT else null
            ActionType.LOCK_SCREEN -> if (Build.VERSION.SDK_INT >= 28) AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN else null
            ActionType.NOTIFICATIONS -> AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS
            ActionType.QUICK_SETTINGS -> AccessibilityService.GLOBAL_ACTION_QUICK_SETTINGS
            ActionType.RECENTS -> AccessibilityService.GLOBAL_ACTION_RECENTS
            ActionType.POWER_MENU -> AccessibilityService.GLOBAL_ACTION_POWER_DIALOG
            else -> null
        } ?: return "Not supported on this Android version"
        return if (svc.performGlobalAction(action)) null else "The system refused that action"
    }
}
