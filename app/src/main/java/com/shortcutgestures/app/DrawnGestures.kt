package com.shortcutgestures.app

import android.content.Context
import android.gesture.Gesture
import android.gesture.GestureLibraries
import android.gesture.GestureLibrary
import android.gesture.GesturePoint
import android.gesture.GestureStore
import android.gesture.GestureStroke
import java.io.File

/** User-drawn shapes, stored with Android's built-in gesture recogniser. */
object DrawnGestures {

    private var lib: GestureLibrary? = null

    private fun library(ctx: Context): GestureLibrary {
        lib?.let { return it }
        val l = GestureLibraries.fromFile(File(ctx.filesDir, "drawn_gestures"))
        l.orientationStyle = GestureStore.ORIENTATION_SENSITIVE
        l.sequenceType = GestureStore.SEQUENCE_SENSITIVE
        l.load()
        lib = l
        return l
    }

    fun names(ctx: Context): List<String> = library(ctx).gestureEntries.sorted()

    fun sampleCount(ctx: Context, name: String): Int = library(ctx).getGestures(name)?.size ?: 0

    fun add(ctx: Context, name: String, samples: List<List<GesturePoint>>) {
        val l = library(ctx)
        samples.forEach { l.addGesture(name, toGesture(it)) }
        l.save()
    }

    fun remove(ctx: Context, name: String) {
        val l = library(ctx)
        l.removeEntry(name)
        l.save()
    }

    /** Best match as (name, score) if it is confident enough. */
    fun recognize(ctx: Context, points: List<GesturePoint>, minScore: Double): Pair<String, Double>? {
        val l = library(ctx)
        if (l.gestureEntries.isEmpty() || points.size < 2) return null
        val best = l.recognize(toGesture(points)).firstOrNull() ?: return null
        return if (best.score >= minScore) best.name to best.score else null
    }

    private fun toGesture(points: List<GesturePoint>) = Gesture().apply {
        addStroke(GestureStroke(ArrayList(points)))
    }
}
