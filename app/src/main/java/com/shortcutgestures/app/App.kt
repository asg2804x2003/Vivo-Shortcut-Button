package com.shortcutgestures.app

import android.app.Application
import android.content.Context
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.Handler
import android.os.Looper

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        Torch.init(this)
    }
}

/** Keeps track of the flashlight state so it can be toggled. */
object Torch {
    @Volatile
    private var isOn = false
    private var cameraId: String? = null

    fun init(ctx: Context) {
        val cm = ctx.getSystemService(CameraManager::class.java) ?: return
        cameraId = try {
            val ids = cm.cameraIdList
            fun hasFlash(id: String) =
                cm.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            ids.firstOrNull {
                hasFlash(it) && cm.getCameraCharacteristics(it)
                    .get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK
            } ?: ids.firstOrNull { hasFlash(it) }
        } catch (e: Exception) {
            null
        }
        try {
            cm.registerTorchCallback(object : CameraManager.TorchCallback() {
                override fun onTorchModeChanged(id: String, enabled: Boolean) {
                    if (id == cameraId) isOn = enabled
                }
            }, Handler(Looper.getMainLooper()))
        } catch (_: Exception) {
        }
    }

    /** Returns an error message, or null on success. */
    fun toggle(ctx: Context): String? {
        val id = cameraId ?: return "No flashlight found"
        val cm = ctx.getSystemService(CameraManager::class.java)
        val target = !isOn
        cm.setTorchMode(id, target)
        isOn = target
        return null
    }
}
