package com.shortcutgestures.app

import android.app.NotificationManager
import android.content.ComponentName
import android.content.Intent
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.ArrayAdapter
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.button.MaterialButton
import com.google.android.material.color.MaterialColors
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.materialswitch.MaterialSwitch

class SettingsActivity : AppCompatActivity() {

    private lateinit var content: LinearLayout

    private val recordLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
            val name = r.data?.getStringExtra(RecordGestureActivity.EXTRA_NAME)
            if (r.resultCode == RESULT_OK && name != null) {
                rebuild()
                val key = TriggerKeys.draw(name)
                if (Prefs.action(this, key) == null) pickAction(key, "Draw “$name”")
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Prefs.ensureDefaults(this)
        Prefs.markSetupSeen(this)
        content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(8), dp(16), dp(48))
        }
        setContentView(ScrollView(this).apply { addView(content) })
    }

    override fun onResume() {
        super.onResume()
        rebuild()
    }

    private fun rebuild() {
        content.removeAllViews()

        header("Connect the Vivo shortcut button")
        paragraph(
            "1. Open phone Settings and search for “Shortcut button” (or “Quick button”).\n" +
                "2. Pick the press you want (e.g. Press and hold or Double press) → Open app → " +
                "“Shortcut Gestures”. If it offers app functions/shortcuts, choose “Gesture listener”.\n" +
                "3. Press the button: a small glowing orb appears for a few seconds. " +
                "Do a gesture anywhere on the screen and its action runs. Press the button " +
                "again while the orb glows for the “Press the shortcut button again” action.\n\n" +
                "Also available: a “Gesture listener” Quick Settings tile, and long-pressing the app icon."
        )
        button("Try the listener now") {
            startActivity(Intent(this, ListenerActivity::class.java))
        }

        header("Permissions (optional)")
        row(
            "Accessibility service: " + if (isA11yOn()) "ON" else "OFF",
            "Only needed for actions marked ★ (screenshot, lock screen, notifications…). " +
                "If the switch is greyed out: App info → ⋮ → Allow restricted settings."
        ) { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
        val dnd = getSystemService(NotificationManager::class.java).isNotificationPolicyAccessGranted
        row(
            "Do Not Disturb access: " + if (dnd) "granted" else "not granted",
            "Needed for “Toggle Do Not Disturb” and switching to silent mode."
        ) { startActivity(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)) }

        header("Lock screen (experimental)")
        paragraph(
            "On the lock screen vivo asks you to unlock before it opens any app. If your phone " +
                "lets apps see the shortcut button, Shortcut Gestures can notice the press itself " +
                "and show the orb on top of the lock screen. Needs the accessibility service."
        )
        val key = Prefs.buttonKey(this)
        row(
            "Detect the shortcut button",
            if (key == null) "Not detected yet – tap, then press the shortcut button once"
            else "Detected (key ${key.first}, scan ${key.second}). Tap to detect again."
        ) { learnButton() }
        if (key != null) {
            switchRow("Listen when the button is pressed on the lock screen", Prefs.KEY_LISTENS, Prefs.keyListens(this))
            row(
                "Lock-screen start",
                if (Prefs.keyPresses(this) == 2) "Double press (match your vivo setting)" else "Single press"
            ) {
                MaterialAlertDialogBuilder(this)
                    .setTitle("Start listening on")
                    .setItems(arrayOf("Single press", "Double press")) { _, i ->
                        Prefs.setInt(this, Prefs.KEY_PRESSES, i + 1); rebuild()
                    }.show()
            }
            row("Forget detected button", "Stop using it") {
                Prefs.clearButtonKey(this); rebuild()
            }
        }

        header("Gestures while listening")
        for (t in Trigger.entries) {
            row(t.label, Prefs.action(this, t.name)?.describe(this) ?: "Not assigned") {
                pickAction(t.name, t.label)
            }
        }

        header("Drawn gestures")
        paragraph(
            "Draw your own shapes – letters, a circle, a zig-zag, a tick… – and give each an action. " +
                "One stroke only. Plain straight lines are treated as swipes."
        )
        for (n in DrawnGestures.names(this)) {
            val key = TriggerKeys.draw(n)
            row(
                "Draw “$n”   (${DrawnGestures.sampleCount(this, n)} samples)",
                Prefs.action(this, key)?.describe(this) ?: "Not assigned"
            ) { drawnGestureMenu(n) }
        }
        button("Draw a new gesture") { askNewGestureName() }

        header("Options")
        row("Listening time", "${Prefs.timeoutSec(this)} seconds") {
            val options = intArrayOf(3, 4, 5, 6, 8, 10, 15, 20)
            MaterialAlertDialogBuilder(this)
                .setTitle("Listening time")
                .setItems(options.map { "$it seconds" }.toTypedArray()) { _, i ->
                    Prefs.setInt(this, Prefs.TIMEOUT, options[i]); rebuild()
                }.show()
        }
        val strictLabels = arrayOf("Loose (more matches, more mistakes)", "Normal", "Strict (fewer mistakes)")
        row("Drawing match", strictLabels[Prefs.strictness(this)]) {
            MaterialAlertDialogBuilder(this)
                .setTitle("Drawing match")
                .setItems(strictLabels) { _, i -> Prefs.setInt(this, Prefs.STRICTNESS, i); rebuild() }
                .show()
        }
        switchRow("App icon / shortcut button opens the listener", Prefs.LAUNCHER_LISTENS, Prefs.launcherListens(this))
        switchRow("Keep listening after an action", Prefs.STAY, Prefs.stayListening(this))
        switchRow("Vibrate when a gesture is detected", Prefs.VIBRATE, Prefs.vibrate(this))
    }

    // ---- action picking ---------------------------------------------------------------

    private fun pickAction(key: String, label: String) {
        val types = ActionType.entries
        MaterialAlertDialogBuilder(this)
            .setTitle(label)
            .setItems(types.map { it.label }.toTypedArray()) { _, i ->
                val t = types[i]
                when (t.arg) {
                    ArgKind.NONE -> save(key, ActionSpec(t))
                    ArgKind.APP -> pickApp { pkg -> save(key, ActionSpec(t, pkg)) }
                    ArgKind.URI -> askText(
                        "Link or deep link",
                        "https://…  or  upi://…  or  intent:#Intent;…",
                        InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI,
                        Prefs.action(this, key)?.takeIf { it.type == t }?.arg ?: ""
                    ) { save(key, ActionSpec(t, it)) }
                    ArgKind.PHONE -> askText(
                        "Phone number", "+91…", InputType.TYPE_CLASS_PHONE,
                        Prefs.action(this, key)?.takeIf { it.type == t }?.arg ?: ""
                    ) { save(key, ActionSpec(t, it)) }
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun save(key: String, spec: ActionSpec) {
        Prefs.setAction(this, key, spec)
        rebuild()
        if (spec.type.accessibility && !isA11yOn()) {
            MaterialAlertDialogBuilder(this)
                .setTitle("Accessibility service needed")
                .setMessage(
                    "“${spec.type.label}” needs the Shortcut Gestures accessibility service. " +
                        "Turn it on in the next screen (Installed apps / Downloaded apps → Shortcut Gestures)."
                )
                .setPositiveButton("Open settings") { _, _ ->
                    startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                }
                .setNegativeButton("Later", null)
                .show()
        }
    }

    private class AppEntry(val label: String, val pkg: String, val icon: Drawable)

    private fun pickApp(onPicked: (String) -> Unit) {
        Toast.makeText(this, "Loading apps…", Toast.LENGTH_SHORT).show()
        Thread {
            val pm = packageManager
            val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            @Suppress("DEPRECATION")
            val apps = pm.queryIntentActivities(launcher, 0)
                .map { AppEntry(it.loadLabel(pm).toString(), it.activityInfo.packageName, it.loadIcon(pm)) }
                .filter { it.pkg != packageName }
                .distinctBy { it.pkg }
                .sortedBy { it.label.lowercase() }
            runOnUiThread {
                if (isFinishing) return@runOnUiThread
                val adapter = object : ArrayAdapter<AppEntry>(this, 0, apps) {
                    override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
                        val row = convertView as? LinearLayout ?: LinearLayout(context).apply {
                            orientation = LinearLayout.HORIZONTAL
                            gravity = Gravity.CENTER_VERTICAL
                            setPadding(dp(24), dp(10), dp(24), dp(10))
                            addView(ImageView(context), LinearLayout.LayoutParams(dp(36), dp(36)))
                            addView(TextView(context).apply {
                                textSize = 16f
                                setPadding(dp(16), 0, 0, 0)
                            })
                        }
                        val e = apps[position]
                        (row.getChildAt(0) as ImageView).setImageDrawable(e.icon)
                        (row.getChildAt(1) as TextView).text = e.label
                        return row
                    }
                }
                MaterialAlertDialogBuilder(this)
                    .setTitle("Choose an app")
                    .setAdapter(adapter) { _, i -> onPicked(apps[i].pkg) }
                    .setNegativeButton("Cancel", null)
                    .show()
            }
        }.start()
    }

    private fun askText(title: String, hint: String, inputType: Int, initial: String, onOk: (String) -> Unit) {
        val input = EditText(this).apply {
            this.hint = hint
            this.inputType = inputType
            setText(initial)
            isSingleLine = true
        }
        val box = FrameLayout(this).apply {
            setPadding(dp(24), dp(8), dp(24), 0)
            addView(input)
        }
        MaterialAlertDialogBuilder(this)
            .setTitle(title)
            .setView(box)
            .setPositiveButton("OK") { _, _ ->
                val v = input.text.toString().trim()
                if (v.isNotEmpty()) onOk(v)
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    // ---- drawn gestures -----------------------------------------------------------------

    private fun askNewGestureName() {
        askText("Name your gesture", "e.g. M, circle, Z, tick", InputType.TYPE_CLASS_TEXT, "") { name ->
            recordLauncher.launch(
                Intent(this, RecordGestureActivity::class.java).putExtra(RecordGestureActivity.EXTRA_NAME, name)
            )
        }
    }

    private fun drawnGestureMenu(name: String) {
        val key = TriggerKeys.draw(name)
        MaterialAlertDialogBuilder(this)
            .setTitle("Draw “$name”")
            .setItems(arrayOf("Change action", "Add more samples (better accuracy)", "Delete gesture")) { _, i ->
                when (i) {
                    0 -> pickAction(key, "Draw “$name”")
                    1 -> recordLauncher.launch(
                        Intent(this, RecordGestureActivity::class.java)
                            .putExtra(RecordGestureActivity.EXTRA_NAME, name)
                    )
                    2 -> {
                        DrawnGestures.remove(this, name)
                        Prefs.setAction(this, key, null)
                        rebuild()
                    }
                }
            }
            .show()
    }

    // ---- shortcut button detection ----------------------------------------------------

    private fun learnButton() {
        val svc = GlobalActionService.instance
        if (svc == null || !isA11yOn()) {
            MaterialAlertDialogBuilder(this)
                .setTitle("Accessibility service needed")
                .setMessage(
                    "Turn on the Shortcut Gestures accessibility service first, then come back " +
                        "and tap “Detect the shortcut button” again. If the service was already on, " +
                        "turn it off and on once so it can see hardware buttons."
                )
                .setPositiveButton("Open settings") { _, _ ->
                    startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                }
                .setNegativeButton("Cancel", null)
                .show()
            return
        }
        val handler = android.os.Handler(mainLooper)
        val waiting = MaterialAlertDialogBuilder(this)
            .setTitle("Press the shortcut button once")
            .setMessage("Waiting for the button… (10 seconds)\n\nIf vivo opens something, just come back here.")
            .setNegativeButton("Cancel") { _, _ -> svc.learnKey(null) }
            .setCancelable(false)
            .show()
        val timeout = Runnable {
            svc.learnKey(null)
            if (waiting.isShowing) waiting.dismiss()
            if (!isFinishing) {
                MaterialAlertDialogBuilder(this)
                    .setTitle("Button not seen")
                    .setMessage(
                        "The app couldn't see the shortcut button. vivo probably keeps it to itself, " +
                            "so the lock-screen listener can't work on this phone. Everything else " +
                            "still works after unlocking."
                    )
                    .setPositiveButton("OK", null)
                    .show()
            }
        }
        handler.postDelayed(timeout, 10_000)
        svc.learnKey { code, scan ->
            handler.removeCallbacks(timeout)
            if (waiting.isShowing) waiting.dismiss()
            Prefs.setButtonKey(this, code, scan)
            rebuild()
            Toast.makeText(
                this, "Found it (key $code, scan $scan). Try it on the lock screen.", Toast.LENGTH_LONG
            ).show()
        }
    }

    // ---- helpers -----------------------------------------------------------------------

    private fun isA11yOn(): Boolean {
        if (GlobalActionService.instance != null) return true
        val enabled = Settings.Secure.getString(contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
            ?: return false
        val mine = ComponentName(this, GlobalActionService::class.java)
        return enabled.split(':').any { ComponentName.unflattenFromString(it) == mine }
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun header(text: String) {
        content.addView(TextView(this).apply {
            this.text = text
            textSize = 14f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(MaterialColors.getColor(this, androidx.appcompat.R.attr.colorPrimary))
            setPadding(dp(8), dp(24), dp(8), dp(4))
        })
    }

    private fun paragraph(text: String) {
        content.addView(TextView(this).apply {
            this.text = text
            textSize = 14f
            alpha = 0.85f
            setLineSpacing(0f, 1.15f)
            setPadding(dp(8), dp(4), dp(8), dp(8))
        })
    }

    private fun button(text: String, onClick: () -> Unit) {
        content.addView(MaterialButton(this).apply {
            this.text = text
            setOnClickListener { onClick() }
        }, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(8) })
    }

    private fun row(title: String, subtitle: String, onClick: () -> Unit) {
        val tv = TypedValue()
        theme.resolveAttribute(android.R.attr.selectableItemBackground, tv, true)
        val ll = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(8), dp(12), dp(8), dp(12))
            setBackgroundResource(tv.resourceId)
            isClickable = true
            setOnClickListener { onClick() }
        }
        ll.addView(TextView(this).apply {
            text = title
            textSize = 16f
        })
        ll.addView(TextView(this).apply {
            text = subtitle
            textSize = 13f
            alpha = 0.7f
        })
        content.addView(ll, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
    }

    private fun switchRow(title: String, key: String, value: Boolean) {
        content.addView(MaterialSwitch(this).apply {
            text = title
            textSize = 16f
            isChecked = value
            setPadding(dp(8), dp(8), dp(8), dp(8))
            setOnCheckedChangeListener { _, v -> Prefs.setBool(this@SettingsActivity, key, v) }
        }, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
    }
}
