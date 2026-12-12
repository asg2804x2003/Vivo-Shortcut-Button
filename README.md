# Shortcut Gestures

An Android app that turns the vivo X300 Pro **shortcut button** into a gesture launcher.

Press the button → a small glowing orb appears for a few seconds → do a gesture anywhere on the screen → its action runs.
Press the shortcut button again while the orb glows for a separate action (flashlight by default).

## Gestures

| Touch | Motion / keys | Your own |
|---|---|---|
| Single, double, triple tap | Shake the phone | Draw any one-stroke shape (letters, circle, zig-zag…) |
| Long press | Flip face down | |
| Two-finger tap | Wave a hand over the top sensor | |
| Swipe up / down / left / right | Volume up / down key | |

## Actions

Flashlight, ring/vibrate/silent, Do Not Disturb, media play/pause/next/previous, media volume,
open any app, open a link or deep link (e.g. a `upi://` link or an `intent:` URI), dial a number,
camera (photo / video), voice assistant, Wi-Fi/internet panel, Bluetooth, home screen.
With the optional accessibility service: screenshot, lock screen, notifications,
quick settings, recent apps, power menu.

## Getting the APK (phone only, no PC)

GitHub builds the app for you every time code is pushed.

1. On your phone, open this repository on github.com (logged in).
2. Go to **Releases** and open the newest **Shortcut Gestures build N**.
3. Download `ShortcutGestures-N.apk` and open it. Allow "Install unknown apps" for your browser if asked.

To rebuild by hand: **Actions → Build APK → Run workflow**.

**Signing / updates:** the workflow creates a signing key once and keeps it in the Actions cache,
so newer APKs install as updates. GitHub drops the cache after 7 days without builds; if an update
then refuses to install, uninstall the old version first. For a permanent key, add repository
secrets `SIGNING_KEYSTORE_BASE64` (a base64 PKCS12 keystore with alias `sideload`) and
`SIGNING_PASSWORD`.

## Set up the shortcut button

1. Open the app once (it shows settings the first time).
2. Phone **Settings** → search **"Shortcut button"** → choose a press type (e.g. press and hold)
   → **Open app** → **Shortcut Gestures**
   (or, if offered, the app function **Gesture listener**).
3. Press the button and do a gesture. Change what each gesture does in the app's settings
   (long-press the app icon → Settings).

### Optional permissions

- **Accessibility service**: only for the ★ actions. On Android 13+ the switch can be greyed out
  for sideloaded apps: open *App info → ⋮ → Allow restricted settings*, then try again.
- **Do Not Disturb access**: for the DND toggle and silent mode.
- **Lock screen (experimental)**: vivo asks you to unlock before it opens any app. In settings,
  "Detect the shortcut button" checks whether the phone lets apps see the button. If it does,
  the orb can appear on top of the lock screen without unlocking.
- If vivo closes the app in the background, set its battery usage to *Unrestricted*.

## Project layout

- `app/src/main/java/com/shortcutgestures/app/`
  - `ListenerSession.kt`, `OrbView.kt`, `ListenerActivity.kt`: the listening orb
  - `TouchCaptureView.kt`, `MotionDetector.kt`, `DrawnGestures.kt`: gesture detection
  - `ActionExecutor.kt`: performs actions
  - `SettingsActivity.kt`, `RecordGestureActivity.kt`: configuration UI
- `.github/workflows/build.yml`: builds the APK and publishes a release
