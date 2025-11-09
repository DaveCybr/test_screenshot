package com.example.couple_guard_child

import android.app.Activity
import android.os.Bundle
import android.util.Log

class TransparentCaptureActivity : Activity() {

    private val TAG = "TransparentCapture"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val frontCamera = intent.getBooleanExtra("front_camera", true)

        CameraUtils.capturePhoto(
            frontCamera = frontCamera,
            context = this,
            callback = { file ->
                if (file != null && file.exists()) {
                    Log.i(TAG, "✅ Photo captured: ${file.absolutePath}")

                    // Upload photo via UploadHelper
                    UploadHelper.uploadCapturedPhoto(
                        deviceId = DeviceUtils.getDeviceId(this),
                        frontCamera = frontCamera,
                        filePath = file.absolutePath
                    )
                } else {
                    Log.e(TAG, "❌ Failed to capture photo")
                }

                finish() // selalu finish activity setelah capture/upload
            }
        )
    }
}
