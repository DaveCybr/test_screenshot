package com.example.couple_guard_child

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.PowerManager
import android.util.Log
import androidx.core.content.ContextCompat
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage


class MyFirebaseMessagingService : FirebaseMessagingService() {

    companion object {
        private const val TAG = "MyFirebaseMsgService"
        private const val WAKE_LOCK_TIMEOUT = 10000L // 10 seconds
    }

    override fun onMessageReceived(remoteMessage: RemoteMessage) {
        super.onMessageReceived(remoteMessage)

        // CRITICAL: Acquire WakeLock agar device tidak sleep
        val powerManager = getSystemService(Context.POWER_SERVICE) as PowerManager
        val wakeLock = powerManager.newWakeLock(
            PowerManager.PARTIAL_WAKE_LOCK,
            "CoupleGuard::FCMWakeLock"
        )
        wakeLock.acquire(WAKE_LOCK_TIMEOUT)

        try {
            val data = remoteMessage.data
            val actionType = data["type"]?.uppercase() ?: ""
            val isFrontCamera = data["front_camera"]?.toBoolean() ?: true
            
            Log.i(TAG, "📩 FCM received: type=$actionType, frontCamera=$isFrontCamera, data=$data")

            when (actionType) {
                "SCREEN_CAPTURE" -> {
                    Log.i(TAG, "🎯 Starting ScreenCaptureForegroundService")
                    val intent = Intent(this, ScreenCaptureForegroundService::class.java).apply {
                        action = ScreenCaptureForegroundService.ACTION_TAKE_SCREENSHOT
                    }
                    startForegroundServiceCompat(intent)
                }
                
                "CAPTURE_PHOTO" -> {
                    val frontCamera = remoteMessage.data["front_camera"]?.toBoolean() ?: true

                    Log.i(TAG, "FCM → Start CameraCaptureService directly (foreground service)")

                    val intent = Intent(this, CameraCaptureService::class.java)
                    intent.putExtra("front_camera", frontCamera)
                    ContextCompat.startForegroundService(this, intent)
                }

                else -> Log.w(TAG, "⚠️ Unknown action received: $actionType")
            }
        } catch (e: Exception) {
            Log.e(TAG, "❌ Error processing FCM: ${e.message}", e)
        } finally {
            // Release WakeLock setelah selesai
            if (wakeLock.isHeld) {
                wakeLock.release()
                Log.d(TAG, "WakeLock released")
            }
        }
    }

    private fun startForegroundServiceCompat(intent: Intent) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                ContextCompat.startForegroundService(this, intent)
                Log.d(TAG, "✅ Foreground service started (O+)")
            } else {
                startService(intent)
                Log.d(TAG, "✅ Service started (pre-O)")
            }
        } catch (e: Exception) {
            Log.e(TAG, "❌ Error starting service: ${e.message}", e)
        }
    }

    override fun onNewToken(token: String) {
        super.onNewToken(token)
        Log.i(TAG, "🔑 New FCM token: $token")

        getSharedPreferences("child_prefs", MODE_PRIVATE)
            .edit()
            .putString("fcm_token", token)
            .apply()
    }
}