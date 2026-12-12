package com.shortcutgestures.app

import android.content.Intent
import android.gesture.GesturePoint
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.button.MaterialButton

/** Records a few samples of a user-drawn gesture. */
class RecordGestureActivity : AppCompatActivity(), TouchCaptureView.Listener {

    companion object {
        const val EXTRA_NAME = "name"
    }

    private val samples = ArrayList<List<GesturePoint>>()
    private lateinit var counter: TextView
    private lateinit var capture: TouchCaptureView
    private lateinit var name: String

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        name = intent.getStringExtra(EXTRA_NAME) ?: run { finish(); return }
        title = "Draw “$name”"
        val density = resources.displayMetrics.density
        fun dp(v: Int) = (v * density).toInt()

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(16))
        }
        root.addView(TextView(this).apply {
            text = "Draw the shape in the box with one finger, in one stroke, the same way you will " +
                "draw it later. Draw it 3 or more times for best recognition."
            textSize = 15f
        })
        counter = TextView(this).apply {
            text = "Samples: 0"
            textSize = 15f
            setPadding(0, dp(8), 0, dp(8))
        }
        root.addView(counter)

        capture = TouchCaptureView(this).apply {
            detectTaps = false
            listener = this@RecordGestureActivity
            background = GradientDrawable().apply {
                cornerRadius = dp(16).toFloat()
                setStroke(dp(2), Color.rgb(100, 181, 246))
                setColor(Color.argb(30, 100, 181, 246))
            }
        }
        root.addView(capture, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))

        val buttons = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        buttons.addView(MaterialButton(this).apply {
            text = "Undo last"
            setOnClickListener {
                if (samples.isNotEmpty()) samples.removeAt(samples.size - 1)
                capture.clearDrawing()
                updateCounter()
            }
        }, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply { marginEnd = dp(8) })
        buttons.addView(MaterialButton(this).apply {
            text = "Save"
            setOnClickListener { save() }
        }, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        root.addView(buttons, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(12) })

        setContentView(root)
    }

    override fun onStroke(points: List<GesturePoint>) {
        if (points.size < 6) {
            Toast.makeText(this, "Too short – draw a bigger shape", Toast.LENGTH_SHORT).show()
            return
        }
        samples.add(points)
        updateCounter()
    }

    private fun updateCounter() {
        val n = samples.size
        counter.text = "Samples: $n" + when {
            n == 0 -> ""
            n < 3 -> "  – draw it ${3 - n} more time(s) for best accuracy"
            else -> "  – ready to save"
        }
    }

    private fun save() {
        if (samples.isEmpty()) {
            Toast.makeText(this, "Draw the gesture at least once", Toast.LENGTH_SHORT).show()
            return
        }
        DrawnGestures.add(this, name, samples)
        setResult(RESULT_OK, Intent().putExtra(EXTRA_NAME, name))
        finish()
    }
}
