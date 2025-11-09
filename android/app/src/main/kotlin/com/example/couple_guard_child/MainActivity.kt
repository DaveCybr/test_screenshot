package com.example.couple_guard_child

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import io.flutter.embedding.android.FlutterActivity
import io.flutter.plugin.common.MethodChannel
import android.util.Log

class MainActivity: FlutterActivity() {
    private val CHANNEL = "com.example.couple_guard_child/native"
    private val REQUEST_CODE_SCREEN_CAPTURE = 1001

    override fun configureFlutterEngine(flutterEngine: io.flutter.embedding.engine.FlutterEngine) {
        super.configureFlutterEngine(flutterEngine)

        MethodChannel(flutterEngine.dartExecutor.binaryMessenger, CHANNEL).setMethodCallHandler { call, result ->
            when (call.method) {
                "requestProjection" -> {
                    requestProjectionPermission()
                    result.success(true) // we will start activity; actual start result handled in onActivityResult
                }
                "setDeviceId" -> {
                    val deviceId = (call.argument<String>("deviceId") ?: "")
                    NativeBridge.setDeviceId(this, deviceId)
                    result.success(true)
                }
                "takeScreenshotNow" -> {
                    ScreenCaptureForegroundService.enqueueAction(this, ScreenCaptureForegroundService.ACTION_TAKE_SCREENSHOT)
                    result.success(true)
                }
                "isProjectionActive" -> {
                    result.success(ScreenCaptureForegroundService.isActive())
                }
                else -> result.notImplemented()
            }
        }
    }

    private fun requestProjectionPermission() {
        val mgr = getSystemService(MEDIA_PROJECTION_SERVICE) as android.media.projection.MediaProjectionManager
        val intent = mgr.createScreenCaptureIntent()
        startActivityForResult(intent, REQUEST_CODE_SCREEN_CAPTURE)
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQUEST_CODE_SCREEN_CAPTURE) {
            if (resultCode == Activity.RESULT_OK && data != null) {
                // Start foreground service and pass the intent
                val svcIntent = Intent(this, ScreenCaptureForegroundService::class.java).apply {
                    action = ScreenCaptureForegroundService.ACTION_START
                    putExtra(ScreenCaptureForegroundService.EXTRA_RESULT_CODE, resultCode)
                    putExtra(ScreenCaptureForegroundService.EXTRA_RESULT_INTENT, data)
                }
                startForegroundService(svcIntent)
            } else {
                Log.w("MainActivity", "User denied screen capture permission")
            }
        }
    }
}
