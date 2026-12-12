package com.shortcutgestures.app

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.SystemClock
import kotlin.math.abs
import kotlin.math.sqrt

/** Shake, flip face-down and hand-wave detection, active only while listening. */
class MotionDetector(context: Context, private val onTrigger: (Trigger) -> Unit) : SensorEventListener {

    private val sm = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val accel: Sensor? = sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    private val prox: Sensor? = sm.getDefaultSensor(Sensor.TYPE_PROXIMITY)

    private var shakeCount = 0
    private var firstShakeAt = 0L
    private var lastPeakAt = 0L
    private var faceDownSince = 0L
    private var seenFaceUp = false
    private var flipFired = false
    private var proxKnown = false
    private var proxNear = false
    private var nearAt = 0L
    private var cooldownUntil = 0L

    fun start() {
        shakeCount = 0; faceDownSince = 0; seenFaceUp = false; flipFired = false
        proxKnown = false; proxNear = false; nearAt = 0
        cooldownUntil = SystemClock.elapsedRealtime() + 300
        accel?.let { sm.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME) }
        prox?.let { sm.registerListener(this, it, SensorManager.SENSOR_DELAY_NORMAL) }
    }

    fun stop() = sm.unregisterListener(this)

    override fun onSensorChanged(e: SensorEvent) {
        val now = SystemClock.elapsedRealtime()
        when (e.sensor.type) {
            Sensor.TYPE_ACCELEROMETER -> {
                val x = e.values[0]
                val y = e.values[1]
                val z = e.values[2]

                // Shake: three strong jolts within a second.
                val g = sqrt(x * x + y * y + z * z) / SensorManager.GRAVITY_EARTH
                if (g > 2.3f && now - lastPeakAt > 120) {
                    if (now - firstShakeAt > 1000) {
                        firstShakeAt = now
                        shakeCount = 0
                    }
                    shakeCount++
                    lastPeakAt = now
                    if (shakeCount >= 3 && now > cooldownUntil) {
                        shakeCount = 0
                        cooldownUntil = now + 1200
                        onTrigger(Trigger.SHAKE)
                    }
                }

                // Flip: screen was facing up, then lies face down for ~0.35s.
                if (z > 6f) {
                    seenFaceUp = true
                    faceDownSince = 0
                    flipFired = false
                } else if (z < -8f && abs(x) < 3f && abs(y) < 3f && seenFaceUp && !flipFired) {
                    if (faceDownSince == 0L) {
                        faceDownSince = now
                    } else if (now - faceDownSince > 350) {
                        flipFired = true
                        onTrigger(Trigger.FLIP_DOWN)
                    }
                } else {
                    faceDownSince = 0
                }
            }

            Sensor.TYPE_PROXIMITY -> {
                val near = e.values[0] < e.sensor.maximumRange / 2f
                if (!proxKnown) {
                    // Ignore whatever state we start in (e.g. still in a pocket).
                    proxKnown = true
                    proxNear = near
                    return
                }
                if (near && !proxNear) nearAt = now
                if (!near && proxNear && nearAt > 0 && now - nearAt < 1500 && now > cooldownUntil) {
                    cooldownUntil = now + 800
                    onTrigger(Trigger.WAVE)
                }
                proxNear = near
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
}
