package com.example.couple_guard_child

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.ImageFormat
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.util.Log
import android.util.Size
import androidx.annotation.RequiresApi
import androidx.camera.camera2.Camera2Config
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import java.io.File
import java.text.SimpleDateFormat
import java.util.*
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

class CameraCaptureService : Service() {

    companion object {
        private const val TAG = "CameraCaptureService"
        private const val NOTIF_CHANNEL_ID = "camera_service_channel"
        private const val NOTIF_ID = 1
    }

    private lateinit var cameraExecutor: ExecutorService

    override fun onCreate() {
        super.onCreate()
        cameraExecutor = Executors.newSingleThreadExecutor()
        startForegroundServiceNotification()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val frontCamera = intent?.getBooleanExtra("front_camera", true) ?: true
        Log.i(TAG, "📷 Start camera capture. FrontCamera=$frontCamera")

        takePicture(frontCamera)

        // Stop service after capture
        Handler().postDelayed({ stopSelf() }, 5000)
        return START_STICKY
    }

    private fun startForegroundServiceNotification() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                NOTIF_CHANNEL_ID,
                "Camera Capture Service",
                NotificationManager.IMPORTANCE_LOW
            )
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(channel)
        }

        val notification: Notification = NotificationCompat.Builder(this, NOTIF_CHANNEL_ID)
            .setContentTitle("Couple Guard")
            .setContentText("Capturing photo...")
            .setSmallIcon(android.R.drawable.ic_menu_camera)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()

        startForeground(NOTIF_ID, notification)
    }

    private fun takePicture(frontCamera: Boolean) {
        val cameraProviderFuture = ProcessCameraProvider.getInstance(this)
        cameraProviderFuture.addListener({
            val cameraProvider = cameraProviderFuture.get()

            val cameraSelector = if (frontCamera) CameraSelector.DEFAULT_FRONT_CAMERA
                                 else CameraSelector.DEFAULT_BACK_CAMERA

            val imageCapture = ImageCapture.Builder()
                .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                .setTargetResolution(Size(1280, 720))
                .setBufferFormat(ImageFormat.JPEG)
                .build()

            try {
                cameraProvider.unbindAll()
                cameraProvider.bindToLifecycle(
                    DummyLifecycleOwner(),
                    cameraSelector,
                    imageCapture
                )

                // File for captured image
                val fileName = "IMG_${SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())}.jpg"
                val file = File(cacheDir, fileName)

                imageCapture.takePicture(
                    ContextCompat.getMainExecutor(this),
                    object : ImageCapture.OnImageCapturedCallback() {
                        override fun onCaptureSuccess(image: ImageProxy) {
                            try {
                                val buffer = image.planes[0].buffer
                                val bytes = ByteArray(buffer.remaining())
                                buffer.get(bytes)
                                file.writeBytes(bytes)

                                Log.i(TAG, "✅ Photo captured: ${file.absolutePath}")

                                // Upload using UploadHelper
                                UploadHelper.uploadCapturedPhoto(
                                    deviceId = DeviceUtils.getDeviceId(this@CameraCaptureService),
                                    frontCamera = frontCamera,
                                    filePath = file.absolutePath
                                )
                            } catch (e: Exception) {
                                Log.e(TAG, "❌ Capture failed: ${e.message}", e)
                            } finally {
                                image.close()
                            }
                        }

                        override fun onError(exception: ImageCaptureException) {
                            Log.e(TAG, "❌ ImageCaptureException: ${exception.message}", exception)
                        }
                    }
                )

            } catch (e: Exception) {
                Log.e(TAG, "❌ Camera bind failed: ${e.message}", e)
            }

        }, ContextCompat.getMainExecutor(this))
    }

    override fun onBind(intent: Intent?) = null

    override fun onDestroy() {
        super.onDestroy()
        cameraExecutor.shutdown()
    }
}
